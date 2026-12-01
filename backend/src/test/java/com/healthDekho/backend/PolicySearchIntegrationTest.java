package com.healthDekho.backend;

import com.healthDekho.backend.support.MutableClock;
import com.healthDekho.backend.support.SharedSeed;
import com.healthDekho.backend.support.TestClockConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-5 on the shared seed with the business date pinned to 2026-12-01. Installments due before 2026-11-01
 * are past grace and add a 10% penalty to the remaining premium. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
@Import(TestClockConfig.class)
class PolicySearchIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void login() throws Exception {
        clock.reset();
        token = SharedSeed.tokenFor(mvc, NEHA);
        clock.setDate(TODAY);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ResultActions search(String... params) throws Exception {
        var request = get("/api/policy-search").header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    @Test
    void byPolicyIdentifier() throws Exception {
        search("policyNumber", " hdk-2026-1002 ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].policyNumber").value(PRIYA_POLICY))
                .andExpect(jsonPath("$.content[0].customerName").value("Priya Verma"))
                .andExpect(jsonPath("$.content[0].dateOfBirth").value("1985-08-20"))
                .andExpect(jsonPath("$.content[0].policyName").value("Secure Life Plan"))
                .andExpect(jsonPath("$.content[0].policyType").value("LIFE"))
                .andExpect(jsonPath("$.content[0].totalPremium").value(102000.00))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.message").doesNotExist());
    }

    @Test
    void remainingPremiumIsOutstandingAsOfToday() throws Exception {
        // Priya: 119 x 850 unpaid, #2..#8 past grace (7 x 85 penalty)
        search("policyNumber", PRIYA_POLICY).andExpect(jsonPath("$.content[0].remainingPremium").value(101745.00));
        // Rahul: 58 x 1200 unpaid, #3..#10 past grace (8 x 120 penalty)
        search("policyNumber", RAHUL_POLICY).andExpect(jsonPath("$.content[0].remainingPremium").value(70560.00));
        // Amit: 12 x 1500 unpaid, #1..#5 past grace (5 x 150 penalty)
        search("policyNumber", AMIT_POLICY).andExpect(jsonPath("$.content[0].remainingPremium").value(18750.00));
    }

    @Test
    void byPolicyIdentifierAndDateOfBirth() throws Exception {
        search("policyNumber", RAHUL_POLICY, "dateOfBirth", "1990-05-15")
                .andExpect(jsonPath("$.content[0].customerName").value("Rahul Sharma"));
        search("policyNumber", RAHUL_POLICY, "dateOfBirth", "1990-05-16")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", empty()))
                .andExpect(jsonPath("$.message").value("No policies match the search criteria."));
    }

    @Test
    void byCustomerNameIsPartialAndCaseInsensitive() throws Exception {
        search("customerName", "VERMA")
                .andExpect(jsonPath("$.content[*].policyNumber", contains(PRIYA_POLICY)));
        search("customerName", "ku")
                .andExpect(jsonPath("$.content[*].customerName", contains("Amit Kumar")));
        search("customerName", "neha")   // a customer without policies
                .andExpect(jsonPath("$.content", empty()));
    }

    @Test
    void likeWildcardsInNamesAreLiteral() throws Exception {
        search("customerName", "%a").andExpect(jsonPath("$.totalElements").value(0));
        search("customerName", "a_i").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void nameSearchIsPaginatedAndSortedByName() throws Exception {
        // "ma" is in Amit Kumar, Priya Verma and Rahul Sharma
        search("customerName", "ma", "size", "2")
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[*].customerName", contains("Amit Kumar", "Priya Verma")));
        search("customerName", "ma", "size", "2", "page", "1")
                .andExpect(jsonPath("$.content[*].customerName", contains("Rahul Sharma")));
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        search("customerName", "ma", "size", "100").andExpect(jsonPath("$.size").value(50));
        search("customerName", "ma", "size", "101").andExpect(status().isBadRequest());
    }

    @Test
    void statusComesFromTheSharedStatusValues() throws Exception {
        jdbc.update("update customer_policies set policy_status = 'MATURED' where policy_number = ?", AMIT_POLICY);
        search("policyNumber", AMIT_POLICY).andExpect(jsonPath("$.content[0].status").value("MATURED"));
    }

    @Test
    void criteriaAreValidated() throws Exception {
        search().andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("Search by policy identifier")));
        search("dateOfBirth", "1990-05-15").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", startsWith("Date of birth must be combined with a policy identifier")));
        search("policyNumber", RAHUL_POLICY, "customerName", "Rahul").andExpect(status().isBadRequest());
        search("customerName", "R").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.customerName").value("Enter at least 2 characters of the customer name"));
    }

    @Test
    void searchRequiresLogin() throws Exception {
        mvc.perform(get("/api/policy-search").param("customerName", "rahul"))
                .andExpect(status().isUnauthorized());
    }
}
