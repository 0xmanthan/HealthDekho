package com.healthDekho.backend;

import com.healthDekho.backend.entity.CustomerPolicy;
import com.healthDekho.backend.entity.PremiumInstallment;
import com.healthDekho.backend.repository.CustomerPolicyRepository;
import com.healthDekho.backend.repository.CustomerRepository;
import com.healthDekho.backend.repository.InsuranceProductRepository;
import com.healthDekho.backend.repository.PolicyRecommendationRepository;
import com.healthDekho.backend.support.MutableClock;
import com.healthDekho.backend.support.SharedSeed;
import com.healthDekho.backend.support.TestClockConfig;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-3 on the shared seed. Rahul (36 on 2026-12-01) holds HEALTH001; Family Health Plan (HEALTH002) is
 * 5 years of 2000 monthly. Each test rolls back, so seed data is never changed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
@Import(TestClockConfig.class)
class PolicyRegistrationIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired InsuranceProductRepository products;
    @Autowired CustomerRepository customers;
    @Autowired CustomerPolicyRepository policies;
    @Autowired PolicyRecommendationRepository recommendations;

    private String rahul;

    @BeforeEach
    void login() throws Exception {
        clock.reset(); // tokens are issued at real time so they stay valid
        rahul = SharedSeed.tokenFor(mvc, RAHUL);
        clock.setDate(TODAY);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private long productId(String code) {
        return products.findByProductCode(code).orElseThrow().getProductId();
    }

    private ResultActions register(String token, String json) throws Exception {
        return mvc.perform(post("/api/policies")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void previewPrePopulatesTheForm() throws Exception {
        mvc.perform(get("/api/policies/registration-preview")
                        .param("productId", String.valueOf(productId("HEALTH002")))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productCode").value("HEALTH002"))
                .andExpect(jsonPath("$.customerName").value("Rahul Sharma"))
                .andExpect(jsonPath("$.dateOfBirth").value("1990-05-15"))
                .andExpect(jsonPath("$.phone").value("9876543210"))
                .andExpect(jsonPath("$.ageAtStart").value(36))
                .andExpect(jsonPath("$.policyType").value("HEALTH"))
                .andExpect(jsonPath("$.termMonths").value(60))
                .andExpect(jsonPath("$.startDate").value("2026-12-01"))
                .andExpect(jsonPath("$.maturityDate").value("2031-11-30"))
                .andExpect(jsonPath("$.numberOfInstallments").value(60))
                .andExpect(jsonPath("$.totalPremiumPayable").value(120000.00))
                .andExpect(jsonPath("$.eligible").value(true));
    }

    @Test
    void registrationCreatesPolicyAndFullSchedule() throws Exception {
        String body = register(rahul, "{\"productId\": %d}".formatted(productId("HEALTH002")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.policyNumber", matchesPattern("HDP-2026-\\d{4}")))
                .andExpect(jsonPath("$.policyName").value("Family Health Plan"))
                .andExpect(jsonPath("$.totalPremium").value(120000.00))
                .andExpect(jsonPath("$.numberOfInstallments").value(60))
                .andExpect(jsonPath("$.firstDueDate").value("2026-12-01"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();

        CustomerPolicy policy = policies.findByPolicyNumberWithDetails(JsonPath.read(body, "$.policyNumber")).orElseThrow();
        assertThat(policy.getTermYears()).isEqualTo(5);
        assertThat(policy.getTotalPremium()).isEqualByComparingTo("120000.00");
        List<PremiumInstallment> schedule = policy.getInstallments();
        assertThat(schedule).hasSize(60);
        assertThat(schedule.getFirst().getGraceEndDate()).isEqualTo("2027-01-01");
        assertThat(schedule.getLast().getDueDate()).isEqualTo("2031-11-01");
        assertThat(schedule.stream().map(PremiumInstallment::getScheduledAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("120000.00");

        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(jsonPath("$[*].policyNumber", hasItem(policy.getPolicyNumber())));
    }

    @Test
    void policyNumbersAreSequential() throws Exception {
        String first = register(rahul, "{\"productId\": %d}".formatted(productId("HEALTH002")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String second = register(rahul, "{\"productId\": %d}".formatted(productId("LIFE001")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int a = Integer.parseInt(JsonPath.<String>read(first, "$.policyNumber").substring("HDP-2026-".length()));
        int b = Integer.parseInt(JsonPath.<String>read(second, "$.policyNumber").substring("HDP-2026-".length()));
        assertThat(b).isEqualTo(a + 1);
    }

    @Test
    void duplicateRegistrationIsRefused() throws Exception {
        register(rahul, "{\"productId\": %d}".formatted(productId("HEALTH001")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("You already have a policy for Health Plus Plan."));
    }

    @Test
    void entryAgeIsEnforced() throws Exception {
        // Vikas made 70 for this test only: too old for Secure Life Plan (18-60), fine for Motor Shield (18-80)
        jdbc.update("update customers set date_of_birth = date '1956-03-12' where email = ?", VIKAS);
        clock.reset();
        String vikas = SharedSeed.tokenFor(mvc, VIKAS);
        clock.setDate(TODAY);

        mvc.perform(get("/api/policies/registration-preview")
                        .param("productId", String.valueOf(productId("LIFE001")))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + vikas))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ageAtStart").value(70))
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.ineligibilityReason", startsWith("Secure Life Plan is available for ages 18 to 60")));
        register(vikas, "{\"productId\": %d}".formatted(productId("LIFE001")))
                .andExpect(status().isUnprocessableEntity());
        register(vikas, "{\"productId\": %d}".formatted(productId("MOTOR001")))
                .andExpect(status().isCreated());
    }

    @Test
    void startDateCannotBeInThePast() throws Exception {
        register(rahul, "{\"productId\": %d, \"startDate\": \"2026-11-30\"}".formatted(productId("HEALTH002")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Policy start date cannot be in the past."));
    }

    @Test
    void futureStartDateDrivesMaturityAndSchedule() throws Exception {
        register(rahul, "{\"productId\": %d, \"startDate\": \"2027-01-15\"}".formatted(productId("MOTOR001")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startDate").value("2027-01-15"))
                .andExpect(jsonPath("$.maturityDate").value("2028-01-14"))
                .andExpect(jsonPath("$.numberOfInstallments").value(12))
                .andExpect(jsonPath("$.firstDueDate").value("2027-01-15"));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        register(rahul, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.productId").value("Select an insurance product"));
        register(rahul, "{\"productId\": 999999}")
                .andExpect(status().isNotFound());
        jdbc.update("update insurance_products set active = false where product_code = 'HEALTH002'");
        register(rahul, "{\"productId\": %d}".formatted(productId("HEALTH002")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Insurance product not found or no longer available."));
    }

    @Test
    void registeringFromASeededRecommendationShowsItAsSelected() throws Exception {
        long rahulId = customers.findByEmailIgnoreCase(RAHUL).orElseThrow().getCustomerId();
        long recommendationId = recommendations.findByCustomerNewestFirst(rahulId).getFirst().getRecommendationId();

        register(rahul, "{\"productId\": %d, \"recommendationItemId\": %d}".formatted(productId("HEALTH002"), recommendationId))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/recommendations").header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(jsonPath("$[0].recommendations[0].recommendationItemId").value(recommendationId))
                .andExpect(jsonPath("$[0].recommendations[0].selectedForRegistration").value(true));
    }

    @Test
    void recommendationMustBelongToCustomerAndMatchProduct() throws Exception {
        long nehaId = customers.findByEmailIgnoreCase(NEHA).orElseThrow().getCustomerId();
        long nehas = recommendations.findByCustomerNewestFirst(nehaId).getFirst().getRecommendationId();
        register(rahul, "{\"productId\": %d, \"recommendationItemId\": %d}".formatted(productId("LIFE001"), nehas))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Recommendation not found."));

        long rahulId = customers.findByEmailIgnoreCase(RAHUL).orElseThrow().getCustomerId();
        long rahuls = recommendations.findByCustomerNewestFirst(rahulId).getFirst().getRecommendationId(); // HEALTH002
        register(rahul, "{\"productId\": %d, \"recommendationItemId\": %d}".formatted(productId("MOTOR001"), rahuls))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("The recommendation does not match the selected product."));
    }
}
