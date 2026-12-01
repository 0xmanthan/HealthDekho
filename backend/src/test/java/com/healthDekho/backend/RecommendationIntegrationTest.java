package com.healthDekho.backend;

import com.healthDekho.backend.ai.AiUnavailableException;
import com.healthDekho.backend.ai.RecommendationModel;
import com.healthDekho.backend.ai.RecommendationModel.Candidate;
import com.healthDekho.backend.ai.RecommendationModel.Input;
import com.healthDekho.backend.ai.RecommendationModel.ModelResult;
import com.healthDekho.backend.ai.RecommendationModel.Pick;
import com.healthDekho.backend.entity.PolicyRecommendation;
import com.healthDekho.backend.entity.enums.PolicyType;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-2 on the shared seed with the AI model mocked (no API key needed). Rahul (36 on 2026-12-01) holds
 * HEALTH001, so his candidates are LIFE001 (ages 18-60), MOTOR001 (18-80) and HEALTH002 (18-65).
 * The seed already has one recommendation for him (HEALTH002, written by another app).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
@Import(TestClockConfig.class)
class RecommendationIntegrationTest {

    @MockitoBean RecommendationModel model;
    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired CustomerRepository customers;
    @Autowired InsuranceProductRepository products;
    @Autowired PolicyRecommendationRepository recommendations;
    @Autowired JdbcTemplate jdbc;

    private String rahul;
    private long rahulId;

    @BeforeEach
    void login() throws Exception {
        clock.reset();
        rahul = SharedSeed.tokenFor(mvc, RAHUL);
        rahulId = customers.findByEmailIgnoreCase(RAHUL).orElseThrow().getCustomerId();
        // Seed rows are stamped when the test database was seeded; make them older than anything a test writes.
        jdbc.update("update policy_recommendations set created_at = timestamp '2026-01-01 10:00' where customer_id = ?",
                rahulId);
        clock.setDate(TODAY);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ResultActions recommend(String token, String json) throws Exception {
        return mvc.perform(post("/api/recommendations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private Input capturedInput() {
        var captor = ArgumentCaptor.forClass(Input.class);
        verify(model).recommend(captor.capture());
        return captor.getValue();
    }

    @Test
    void recommendationsAreRestrictedValidatedAndSaved() throws Exception {
        when(model.recommend(any())).thenReturn(new ModelResult("qwen2.5-1.5b", List.of(
                new Pick("FAKE999", 1, "HIGH", "Invented product"),                 // not in DB
                new Pick("HEALTH001", 2, "HIGH", "Already owned"),                  // not a candidate
                new Pick("health002", 3, "high", "Family cover on top of your plan."),
                new Pick("HEALTH002", 4, "LOW", "Duplicate"),                       // duplicate
                new Pick("MOTOR001", 5, "MAYBE", "Bad suitability"),                // invalid suitability
                new Pick("MOTOR001", 6, "MEDIUM", "Covers your vehicle."))));
        long before = recommendations.count();

        String body = recommend(rahul, """
                {"insuranceGoals": "Cover for my family", "preferredTermMonths": 60, "preferredPolicyType": "HEALTH"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestId", notNullValue()))
                .andExpect(jsonPath("$.calculatedAge").value(36))
                .andExpect(jsonPath("$.requestedAt", notNullValue()))
                .andExpect(jsonPath("$.recommendations", hasSize(2)))
                .andExpect(jsonPath("$.recommendations[0].rank").value(1))
                .andExpect(jsonPath("$.recommendations[0].productCode").value("HEALTH002"))
                .andExpect(jsonPath("$.recommendations[0].suitability").value("HIGH"))
                .andExpect(jsonPath("$.recommendations[0].recommendationReason").value("Family cover on top of your plan."))
                // product figures come from the database
                .andExpect(jsonPath("$.recommendations[0].premiumAmount").value(2000.00))
                .andExpect(jsonPath("$.recommendations[0].termMonths").value(60))
                .andExpect(jsonPath("$.recommendations[0].selectedForRegistration").value(false))
                .andExpect(jsonPath("$.recommendations[1].rank").value(2))
                .andExpect(jsonPath("$.recommendations[1].productCode").value("MOTOR001"))
                .andExpect(jsonPath("$.recommendations[1].suitability").value("MEDIUM"))
                .andExpect(jsonPath("$.message").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        // the model only saw eligible, not-yet-owned products and no identifying data
        Input input = capturedInput();
        assertThat(input.candidates()).extracting(Candidate::productCode)
                .containsExactlyInAnyOrder("LIFE001", "MOTOR001", "HEALTH002");
        assertThat(input.age()).isEqualTo(36);
        assertThat(input.preferredPolicyType()).isEqualTo(PolicyType.HEALTH);
        assertThat(input.maxRecommendations()).isEqualTo(3);

        // saved as one row per product, sharing one timestamp, in rank order
        assertThat(recommendations.count()).isEqualTo(before + 2);
        long requestId = JsonPath.<Number>read(body, "$.requestId").longValue();
        List<PolicyRecommendation> rows = recommendations.findByCustomerNewestFirst(rahulId).subList(0, 2);
        assertThat(rows).extracting(PolicyRecommendation::getRecommendationId)
                .containsExactly(requestId, JsonPath.<Number>read(body, "$.recommendations[1].recommendationItemId").longValue());
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.getCreatedAt()).isEqualTo(rows.getFirst().getCreatedAt());
            assertThat(r.getCustomerAge()).isEqualTo(36);
            assertThat(r.getAiModel()).isEqualTo("qwen2.5-1.5b");
            assertThat(r.getCustomerGoal()).isEqualTo("Cover for my family; Preferred type: HEALTH; Preferred term: 60 months");
        });
        assertThat(rows).extracting(PolicyRecommendation::getSuitabilityDescription).containsExactly("HIGH", "MEDIUM");
    }

    @Test
    void providedDateOfBirthDrivesAgeAndEligibility() throws Exception {
        when(model.recommend(any())).thenReturn(new ModelResult("m", List.of()));
        long before = recommendations.count();

        // 64 on 2026-12-01: too old for Secure Life Plan (18-60)
        recommend(rahul, "{\"dateOfBirth\": \"1962-06-01\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.calculatedAge").value(64))
                .andExpect(jsonPath("$.requestId").doesNotExist())
                .andExpect(jsonPath("$.recommendations", empty()))
                .andExpect(jsonPath("$.message", containsString("No product")));

        assertThat(capturedInput().candidates()).extracting(Candidate::productCode)
                .containsExactlyInAnyOrder("MOTOR001", "HEALTH002");
        assertThat(recommendations.count()).isEqualTo(before);
    }

    @Test
    void aiFailureReturns503AndSavesNothing() throws Exception {
        when(model.recommend(any())).thenThrow(new AiUnavailableException("down", null));
        long before = recommendations.count();

        recommend(rahul, "{\"insuranceGoals\": \"anything\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", startsWith("AI recommendations are not available right now")));

        assertThat(recommendations.count()).isEqualTo(before);
    }

    @Test
    void modelIsNotCalledWhenNothingIsLeftToRecommend() throws Exception {
        for (String code : new String[]{"LIFE001", "MOTOR001", "HEALTH002"}) {
            mvc.perform(post("/api/policies").header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"productId\": %d}".formatted(products.findByProductCode(code).orElseThrow().getProductId())))
                    .andExpect(status().isCreated());
        }

        recommend(rahul, "{\"insuranceGoals\": \"more cover\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestId").doesNotExist())
                .andExpect(jsonPath("$.recommendations", empty()))
                .andExpect(jsonPath("$.message").value("There are no further products you are eligible for right now."));
        verifyNoInteractions(model);
    }

    @Test
    void inputsAreValidated() throws Exception {
        recommend(rahul, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("Provide at least one of")));
        recommend(rahul, "{\"insuranceGoals\": \"   \"}").andExpect(status().isBadRequest());
        recommend(rahul, "{\"dateOfBirth\": \"2999-01-01\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.dateOfBirth").value("Date of birth must be in the past"));
        recommend(rahul, "{\"insuranceGoals\": \"%s\"}".formatted("x".repeat(501)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.insuranceGoals").value("Keep insurance goals under 500 characters"));
        recommend(rahul, "{\"preferredTermMonths\": 0}").andExpect(status().isBadRequest());
        recommend(rahul, "{\"preferredPolicyType\": \"PET\"}").andExpect(status().isBadRequest());
        verifyNoInteractions(model);
    }

    @Test
    void historyGroupsRowsIntoRequestsNewestFirst() throws Exception {
        when(model.recommend(any()))
                .thenReturn(new ModelResult("m", List.of(
                        new Pick("LIFE001", 1, "HIGH", "Long-term protection."),
                        new Pick("MOTOR001", 2, "LOW", "Vehicle cover."))))
                .thenReturn(new ModelResult("m", List.of(
                        new Pick("HEALTH002", 1, "MEDIUM", "Family health cover."))));
        String older = recommend(rahul, "{\"preferredPolicyType\": \"LIFE\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        clock.setDate(TODAY.plusDays(1));
        String newer = recommend(rahul, "{\"insuranceGoals\": \"health\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/recommendations").header(HttpHeaders.AUTHORIZATION, "Bearer " + rahul))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].requestId").value(JsonPath.<Number>read(newer, "$.requestId").longValue()))
                .andExpect(jsonPath("$[0].requestedAt").value(JsonPath.<String>read(newer, "$.requestedAt")))
                .andExpect(jsonPath("$[0].recommendations[*].productCode", contains("HEALTH002")))
                .andExpect(jsonPath("$[1].requestId").value(JsonPath.<Number>read(older, "$.requestId").longValue()))
                .andExpect(jsonPath("$[1].requestedAt").value(JsonPath.<String>read(older, "$.requestedAt")))
                .andExpect(jsonPath("$[1].recommendations[*].productCode", contains("LIFE001", "MOTOR001")))
                .andExpect(jsonPath("$[1].recommendations[*].rank", contains(1, 2)))
                .andExpect(jsonPath("$[1].recommendations[*].suitability", contains("HIGH", "LOW")))
                // the seeded row: written by another app, its suitability is free text
                .andExpect(jsonPath("$[2].calculatedAge").value(36))
                .andExpect(jsonPath("$[2].recommendations[0].productCode").value("HEALTH002"))
                .andExpect(jsonPath("$[2].recommendations[0].suitability", nullValue()))
                .andExpect(jsonPath("$[2].recommendations[0].recommendationReason")
                        .value("Family health coverage is suitable based on the stated goal."));

        mvc.perform(get("/api/recommendations"))
                .andExpect(status().isUnauthorized());
    }
}
