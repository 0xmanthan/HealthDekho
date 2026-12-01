package com.healthDekho.backend;

import com.healthDekho.backend.support.SharedSeed;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static com.healthDekho.backend.support.SharedSeed.RAHUL;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The bundled React app (here a stand-in src/test/resources/static/index.html) is served without a token,
 * page routes fall back to index.html, and API or file paths never do.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class WebAppRoutingIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void rootServesTheAppWithoutLogin() throws Exception {
        // Spring Boot's welcome page forwards "/" to index.html (MockMvc records the forward, a server follows it)
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void pageRoutesFallBackToIndexHtml() throws Exception {
        for (String page : new String[]{"/dashboard", "/register/3", "/login"}) {
            mvc.perform(get(page))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("HealthDekho test page")));
        }
    }

    @Test
    void missingFilesAreNotFound() throws Exception {
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
    }

    @Test
    void apiPathsNeverReturnThePage() throws Exception {
        mvc.perform(get("/api/dashboard/policies")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/no-such-endpoint")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + SharedSeed.tokenFor(mvc, RAHUL)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("HealthDekho test page"))));
    }

    @Test
    void worksUnderTheCloudFrontSubPath() throws Exception {
        mvc.perform(get("/c4/payments").contextPath("/c4"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("HealthDekho test page")));
        mvc.perform(get("/c4/api/dashboard/policies").contextPath("/c4"))
                .andExpect(status().isUnauthorized());
    }
}
