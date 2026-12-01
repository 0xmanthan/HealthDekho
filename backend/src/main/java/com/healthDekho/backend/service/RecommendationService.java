package com.healthDekho.backend.service;

import com.healthDekho.backend.ai.RecommendationModel;
import com.healthDekho.backend.ai.RecommendationModel.Candidate;
import com.healthDekho.backend.ai.RecommendationModel.ModelResult;
import com.healthDekho.backend.ai.RecommendationModel.Pick;
import com.healthDekho.backend.config.AiProperties;
import com.healthDekho.backend.dto.recommendation.RecommendationRequest;
import com.healthDekho.backend.dto.recommendation.RecommendationResponse;
import com.healthDekho.backend.entity.Customer;
import com.healthDekho.backend.entity.InsuranceProduct;
import com.healthDekho.backend.entity.PolicyRecommendation;
import com.healthDekho.backend.entity.enums.Suitability;
import com.healthDekho.backend.exception.InvalidRequestException;
import com.healthDekho.backend.exception.ResourceNotFoundException;
import com.healthDekho.backend.repository.CustomerPolicyRepository;
import com.healthDekho.backend.repository.CustomerRepository;
import com.healthDekho.backend.repository.InsuranceProductRepository;
import com.healthDekho.backend.repository.PolicyRecommendationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * FR-2: AI-ranked recommendations restricted to products in the database.
 * <p>
 * Deterministic rules run before and after the model: candidates are active products the customer
 * does not hold and is old enough for; whatever the model returns is checked against that list,
 * de-duplicated, capped and re-ranked. Product figures always come from the database.
 */
@Slf4j
@Service
public class RecommendationService {

    static final int MAX_REASON_LENGTH = 1000;
    static final int MAX_GOAL_LENGTH = 500;      // policy_recommendations.customer_goal
    static final int MAX_MODEL_LENGTH = 100;     // policy_recommendations.ai_model
    static final int HISTORY_SIZE = 10;

    private final CustomerRepository customerRepository;
    private final InsuranceProductRepository productRepository;
    private final PolicyRecommendationRepository recommendationRepository;
    private final CustomerPolicyRepository policyRepository;
    private final RecommendationModel model;
    private final AiProperties aiProperties;
    private final Clock clock;
    private final TransactionTemplate readOnlyTx;
    private final TransactionTemplate writeTx;

    public RecommendationService(CustomerRepository customerRepository, InsuranceProductRepository productRepository,
                                 PolicyRecommendationRepository recommendationRepository,
                                 CustomerPolicyRepository policyRepository, RecommendationModel model,
                                 AiProperties aiProperties, Clock clock, PlatformTransactionManager txManager) {
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.recommendationRepository = recommendationRepository;
        this.policyRepository = policyRepository;
        this.model = model;
        this.aiProperties = aiProperties;
        this.clock = clock;
        this.readOnlyTx = new TransactionTemplate(txManager);
        this.readOnlyTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    private record Context(Customer customer, int age, List<InsuranceProduct> candidates) {
    }

    /** Not @Transactional on purpose: no database transaction is held open while the model is called. */
    public RecommendationResponse recommend(long customerId, RecommendationRequest request) {
        if (!request.hasAnyInput()) {
            throw new InvalidRequestException(
                    "Provide at least one of: date of birth, insurance goals, preferred term or insurance type.");
        }

        // 1. Deterministic candidate list (short read-only transaction).
        Context ctx = readOnlyTx.execute(status -> {
            Customer customer = customerRepository.findById(customerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
            LocalDate dob = request.dateOfBirth() != null ? request.dateOfBirth() : customer.getDateOfBirth();
            int age = PremiumCalculator.ageOn(dob, LocalDate.now(clock));
            List<InsuranceProduct> candidates = productRepository.findAvailableForCustomer(customerId).stream()
                    .filter(p -> p.acceptsEntryAge(age))
                    .toList();
            return new Context(customer, age, candidates);
        });

        if (ctx.candidates().isEmpty()) {
            return new RecommendationResponse(null, ctx.age(), null, List.of(),
                    "There are no further products you are eligible for right now.");
        }

        // 2. AI ranking (no transaction). AiUnavailableException propagates as 503; nothing is saved.
        ModelResult result = model.recommend(new RecommendationModel.Input(
                ctx.age(), blankToNull(request.insuranceGoals()), request.preferredTermMonths(),
                request.preferredPolicyType(), aiProperties.maxRecommendations(),
                ctx.candidates().stream().map(RecommendationService::toCandidate).toList()));

        List<ValidPick> picks = validate(result.picks(), ctx.candidates());
        if (picks.size() < result.picks().size()) {
            log.warn("Discarded {} of {} AI picks that failed validation", result.picks().size() - picks.size(),
                    result.picks().size());
        }

        // 3. Persist one row per recommended product (short write transaction).
        return writeTx.execute(status -> persist(customerId, request, ctx.age(), result.modelName(), picks));
    }

    /** The customer's 10 most recent requests, newest first: rows sharing a created_at form one request. */
    @Transactional(readOnly = true)
    public List<RecommendationResponse> history(long customerId) {
        List<List<PolicyRecommendation>> requests = new ArrayList<>();
        for (PolicyRecommendation row : recommendationRepository.findByCustomerNewestFirst(customerId)) {
            List<PolicyRecommendation> last = requests.isEmpty() ? null : requests.getLast();
            if (last != null && row.getCreatedAt() != null && row.getCreatedAt().equals(last.getFirst().getCreatedAt())) {
                last.add(row);
            } else if (requests.size() < HISTORY_SIZE) {
                requests.add(new ArrayList<>(List.of(row)));
            } else {
                break;
            }
        }
        Set<Long> held = heldProductIds(customerId);
        return requests.stream()
                .map(rows -> toResponse(rows.getFirst().getCustomerAge(), rows.getFirst().getCreatedAt(), rows, held))
                .toList();
    }

    // ---------------------------------------------------------------- validation of model output

    record ValidPick(InsuranceProduct product, int rank, Suitability suitability, String reason) {
    }

    /**
     * Keeps only picks that name a candidate product, have a known suitability and a reason;
     * first occurrence wins; ordered by the model's rank; capped; then re-ranked 1..n.
     */
    List<ValidPick> validate(List<Pick> picks, List<InsuranceProduct> candidates) {
        Map<String, InsuranceProduct> byCode = candidates.stream()
                .collect(Collectors.toMap(p -> p.getProductCode().toUpperCase(Locale.ROOT), Function.identity()));
        Set<String> seen = new HashSet<>();

        List<ValidPick> valid = picks.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(Pick::rank, Comparator.nullsLast(Comparator.naturalOrder())))
                .flatMap(p -> {
                    String code = p.productCode() == null ? "" : p.productCode().strip().toUpperCase(Locale.ROOT);
                    InsuranceProduct product = byCode.get(code);
                    Optional<Suitability> suitability = parseSuitability(p.suitability());
                    String reason = p.reason() == null ? "" : p.reason().strip();
                    if (product == null || suitability.isEmpty() || reason.isEmpty() || !seen.add(code)) {
                        return java.util.stream.Stream.empty();
                    }
                    return java.util.stream.Stream.of(new ValidPick(product, 0, suitability.get(), truncate(reason)));
                })
                .limit(aiProperties.maxRecommendations())
                .toList();

        List<ValidPick> ranked = new ArrayList<>();
        for (int i = 0; i < valid.size(); i++) {
            ValidPick v = valid.get(i);
            ranked.add(new ValidPick(v.product(), i + 1, v.suitability(), v.reason()));
        }
        return ranked;
    }

    private static Optional<Suitability> parseSuitability(String value) {
        if (value == null) return Optional.empty();
        return switch (value.strip().toUpperCase(Locale.ROOT)) {
            case "HIGH" -> Optional.of(Suitability.HIGH);
            case "MEDIUM" -> Optional.of(Suitability.MEDIUM);
            case "LOW" -> Optional.of(Suitability.LOW);
            default -> Optional.empty();
        };
    }

    // ---------------------------------------------------------------- persistence & mapping

    private RecommendationResponse persist(long customerId, RecommendationRequest request, int age, String modelName,
                                           List<ValidPick> picks) {
        Customer customer = customerRepository.getReferenceById(customerId);
        // One timestamp for all rows of this request, so history can group them again.
        LocalDateTime requestedAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        String goal = goalText(request);

        List<PolicyRecommendation> rows = new ArrayList<>();
        for (ValidPick pick : picks) {
            // Product must still exist and be active at the moment the recommendation is stored.
            productRepository.findActiveById(pick.product().getProductId()).ifPresent(product -> {
                PolicyRecommendation row = new PolicyRecommendation();
                row.setCustomer(customer);
                row.setProduct(product);
                row.setCustomerGoal(goal);
                row.setCustomerAge(age);
                row.setRecommendationReason(pick.reason());
                row.setSuitabilityDescription(pick.suitability().name());
                row.setAiModel(cut(modelName, MAX_MODEL_LENGTH));
                row.setCreatedAt(requestedAt);
                rows.add(row);
            });
        }
        // Saved in rank order: the generated ids keep that order.
        recommendationRepository.saveAllAndFlush(rows);
        return toResponse(age, requestedAt, rows, heldProductIds(customerId));
    }

    private RecommendationResponse toResponse(int age, LocalDateTime requestedAt, List<PolicyRecommendation> rows,
                                              Set<Long> heldProductIds) {
        List<RecommendationResponse.Item> items = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            PolicyRecommendation r = rows.get(i);
            InsuranceProduct p = r.getProduct();
            items.add(new RecommendationResponse.Item(
                    r.getRecommendationId(), i + 1, p.getProductId(), p.getProductCode(),
                    p.getPolicyName(), p.getPolicyType(), p.getTermMonths(), p.getSumInsured(),
                    p.getPremiumFrequency(), p.getPremiumAmount(), r.getRecommendationReason(),
                    parseSuitability(r.getSuitabilityDescription()).orElse(null),
                    heldProductIds.contains(p.getProductId())));
        }
        return new RecommendationResponse(
                rows.isEmpty() ? null : rows.getFirst().getRecommendationId(), age,
                requestedAt == null ? null : requestedAt.atZone(clock.getZone()).toOffsetDateTime(),
                items, items.isEmpty() ? "No product in our catalogue is a good fit for the details you gave." : null);
    }

    /** Products the customer already holds: a recommendation for one of them shows as selected. */
    private Set<Long> heldProductIds(long customerId) {
        return policyRepository.findByCustomerIdWithProduct(customerId).stream()
                .map(cp -> cp.getProduct().getProductId())
                .collect(Collectors.toSet());
    }

    /**
     * customer_goal holds the customer's words plus their stated preferences, since the shared table
     * has no columns for preferred type or term.
     */
    static String goalText(RecommendationRequest request) {
        List<String> parts = new ArrayList<>();
        Optional.ofNullable(blankToNull(request.insuranceGoals())).ifPresent(parts::add);
        Optional.ofNullable(request.preferredPolicyType()).ifPresent(t -> parts.add("Preferred type: " + t));
        Optional.ofNullable(request.preferredTermMonths()).ifPresent(m -> parts.add("Preferred term: " + m + " months"));
        return parts.isEmpty() ? null : cut(String.join("; ", parts), MAX_GOAL_LENGTH);
    }

    private static Candidate toCandidate(InsuranceProduct p) {
        return new Candidate(p.getProductCode(), p.getPolicyName(), p.getPolicyType(), p.getTermMonths(),
                p.getPremiumFrequency(), p.getPremiumAmount(), p.getSumInsured());
    }

    private static String cut(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    private static String truncate(String reason) {
        return reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH - 1) + "…";
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
