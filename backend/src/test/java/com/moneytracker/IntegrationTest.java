package com.moneytracker;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import com.moneytracker.auth.GoogleIdTokenVerifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Base for tests that run the whole app against a real Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected JsonMapper json;

    @MockitoBean
    protected JavaMailSender mailSender;

    @MockitoBean
    protected GoogleIdTokenVerifier googleVerifier;

    @Autowired
    protected com.moneytracker.notification.EmailOutboxSender emailOutbox;

    /**
     * Sends every pending email through the mocked mail sender. The database is shared by all test classes, so
     * emails left by other tests may be queued ahead of this test's ones; one batch is not enough.
     * Returns how many were sent.
     */
    protected int drainOutbox() {
        org.mockito.Mockito.when(mailSender.createMimeMessage())
                .thenAnswer(i -> new jakarta.mail.internet.MimeMessage((jakarta.mail.Session) null));
        int total = 0;
        for (int i = 0; i < 1000; i++) {
            int sent = emailOutbox.sendPending();
            if (sent == 0) {
                break;
            }
            total += sent;
        }
        return total;
    }

    protected JsonNode postJson(String url, Object body, int expectedStatus) throws Exception {
        String response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isBlank() ? null : json.readTree(response);
    }

    /** Signs up a fresh user and returns the auth response. */
    protected JsonNode signup(String email, String password) throws Exception {
        return postJson("/api/v1/auth/signup",
                Map.of("email", email, "password", password, "fullName", "Test User", "deviceName", "test"), 201);
    }

    /** A signed-up user with a bearer token, for the money tests. */
    protected record UserSession(String token, java.util.UUID userId) {
    }

    protected UserSession newUser() throws Exception {
        JsonNode auth = signup("u" + java.util.UUID.randomUUID().toString().substring(0, 12) + "@example.com",
                "password123");
        return new UserSession(bearer(auth), java.util.UUID.fromString(auth.get("user").get("id").asString()));
    }

    protected JsonNode call(UserSession s, org.springframework.http.HttpMethod method, String url, Object body,
            int expectedStatus) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(method, url)
                .header("Authorization", s.token());
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        String response = mvc.perform(req).andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isBlank() ? null : json.readTree(response);
    }

    protected JsonNode apiGet(UserSession s, String url) throws Exception {
        return call(s, org.springframework.http.HttpMethod.GET, url, null, 200);
    }

    protected JsonNode apiPost(UserSession s, String url, Object body, int expectedStatus) throws Exception {
        return call(s, org.springframework.http.HttpMethod.POST, url, body, expectedStatus);
    }

    protected JsonNode apiPut(UserSession s, String url, Object body, int expectedStatus) throws Exception {
        return call(s, org.springframework.http.HttpMethod.PUT, url, body, expectedStatus);
    }

    protected JsonNode apiDelete(UserSession s, String url, int expectedStatus) throws Exception {
        return call(s, org.springframework.http.HttpMethod.DELETE, url, null, expectedStatus);
    }

    protected String createAccount(UserSession s, String name, String type, String opening) throws Exception {
        return apiPost(s, "/api/v1/accounts", java.util.Map.of("name", name, "type", type, "openingBalance", opening), 201)
                .get("id").asString();
    }

    protected java.math.BigDecimal balance(UserSession s, String accountId) throws Exception {
        return new java.math.BigDecimal(apiGet(s, "/api/v1/accounts/" + accountId).get("currentBalance").asString());
    }

    protected String systemCategory(String name) {
        return jdbc.queryForObject("SELECT id::text FROM categories WHERE user_id IS NULL AND name = ?",
                String.class, name);
    }

    protected static String bearer(JsonNode auth) {
        return "Bearer " + auth.get("accessToken").asString();
    }
}
