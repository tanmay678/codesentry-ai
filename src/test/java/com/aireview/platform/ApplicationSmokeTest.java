package com.aireview.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Starts the whole application against a throwaway SQLite file and checks the
 * things Kubernetes and the UI depend on. No LLM is needed for these tests.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-codereview.db",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "security.jwt.secret=test-secret-that-is-long-enough-for-hmac-sha256"
})
@AutoConfigureMockMvc
// Spring Boot turns metrics export off in tests by default; this turns it back on
// so the /actuator/prometheus endpoint exists, as it does in the real app.
@AutoConfigureObservability
class ApplicationSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void livenessAndReadinessProbesAreUp() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void prometheusMetricsAreExposed() throws Exception {
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
    }

    @Test
    void protectedApiRejectsAnonymousRequests() throws Exception {
        mockMvc.perform(get("/api/reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void userCanRegisterAndThenLogIn() throws Exception {
        String register = """
                {"username":"smoketest","email":"smoke@test.local","password":"S3cure-pass!"}
                """;
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(register))
                .andExpect(status().is2xxSuccessful());

        String login = """
                {"username":"smoketest","password":"S3cure-pass!"}
                """;
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").exists());
    }
}
