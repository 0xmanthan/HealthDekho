package com.healthDekho.backend;

import com.healthDekho.backend.support.SharedSeed;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static com.healthDekho.backend.support.SharedSeed.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** FR-1 end to end on the shared seed: shared-password login, staff login and the dashboard. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class AuthAndDashboardIntegrationTest {

    @Autowired MockMvc mvc;

    private String loginBody(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}""".formatted(email, password);
    }

    private String bearer(String email) throws Exception {
        return "Bearer " + SharedSeed.tokenFor(mvc, email);
    }

    @Test
    void loginReturnsTokenAndProfile() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("Rahul@Gmail.com", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.customer.customerId", notNullValue()))
                .andExpect(jsonPath("$.customer.fullName").value("Rahul Sharma"))
                .andExpect(jsonPath("$.customer.email").value(RAHUL))
                .andExpect(jsonPath("$.customer.phone").value("9876543210"))
                .andExpect(jsonPath("$.customer.role").value("CUSTOMER"));
    }

    @Test
    void everySeededCustomerUsesTheSharedPassword() throws Exception {
        for (String email : new String[]{RAHUL, PRIYA, AMIT, NEHA, VIKAS}) {
            mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(email, PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.customer.email").value(email));
        }
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() throws Exception {
        String[][] attempts = {{RAHUL, "wrong-password"}, {"nobody@example.com", PASSWORD}, {STAFF, "wrong-password"}};
        for (String[] attempt : attempts) {
            mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(attempt[0], attempt[1])))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));
        }
    }

    @Test
    void loginValidatesInput() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("not-an-email", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("Enter a valid email address"))
                .andExpect(jsonPath("$.fieldErrors.password").value("Password is required"));
    }

    @Test
    void signupIsGone() throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "New Person", "email": "new@example.com", "password": "Secret123",
                                 "dateOfBirth": "1990-01-01"}"""))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dashboardRequiresAValidToken() throws Exception {
        mvc.perform(get("/api/dashboard/policies"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.message").value("Please log in to continue."));

        String token = bearer(RAHUL);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dashboardShowsOnlyTheLoggedInCustomersPolicies() throws Exception {
        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, bearer(RAHUL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].policyNumber").value(RAHUL_POLICY))
                .andExpect(jsonPath("$[0].policyName").value("Health Plus Plan"))
                .andExpect(jsonPath("$[0].policyType").value("HEALTH"))
                .andExpect(jsonPath("$[0].termMonths").value(60))
                .andExpect(jsonPath("$[0].startDate").value("2026-01-01"))
                .andExpect(jsonPath("$[0].maturityDate").value("2031-01-01"))
                .andExpect(jsonPath("$[0].premiumFrequency").value("MONTHLY"))
                .andExpect(jsonPath("$[0].premiumAmount").value(1200.00))
                .andExpect(jsonPath("$[0].sumInsured").value(500000.00))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, bearer(AMIT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].policyNumber", contains(AMIT_POLICY)))
                .andExpect(jsonPath("$[0].policyType").value("MOTOR"))
                .andExpect(jsonPath("$[0].termMonths").value(12));

        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, bearer(NEHA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void availableProductsExcludeRegisteredOnes() throws Exception {
        mvc.perform(get("/api/dashboard/available-products").header(HttpHeaders.AUTHORIZATION, bearer(RAHUL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].productCode", containsInAnyOrder("LIFE001", "MOTOR001", "HEALTH002")))
                .andExpect(jsonPath("$[0].productId", notNullValue()));

        mvc.perform(get("/api/dashboard/available-products").header(HttpHeaders.AUTHORIZATION, bearer(NEHA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[?(@.productCode == 'MOTOR001')].termMonths", contains(12)))
                .andExpect(jsonPath("$[?(@.productCode == 'MOTOR001')].maxEntryAge", contains(80)));
    }

    @Test
    void meReturnsProfileFromToken() throws Exception {
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(PRIYA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Priya Verma"))
                .andExpect(jsonPath("$.dateOfBirth").value("1985-08-20"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void staffLoginCanSearchButNotOpenCustomerPages() throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("Staff.Desk@example.com", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.role").value("STAFF"))
                .andExpect(jsonPath("$.customer.email").value(STAFF))
                .andExpect(jsonPath("$.customer.customerId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String staff = "Bearer " + JsonPath.read(body, "$.accessToken");

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STAFF"));
        mvc.perform(get("/api/policy-search").param("customerName", "sharma").header(HttpHeaders.AUTHORIZATION, staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].policyNumber").value(RAHUL_POLICY));
        mvc.perform(get("/api/dashboard/policies").header(HttpHeaders.AUTHORIZATION, staff))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This page is only available to customers."));
        mvc.perform(get("/api/policies/" + RAHUL_POLICY).header(HttpHeaders.AUTHORIZATION, staff))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/recommendations").header(HttpHeaders.AUTHORIZATION, staff)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"insuranceGoals\": \"cover\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void corsPreflightAllowsTheDevFrontend() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .options("/api/dashboard/policies")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }
}
