package com.moneytracker.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Phase 6: personal data export, account deletion, request ids. */
class PrivacyAndHardeningTests extends IntegrationTest {

    @Value("${app.storage.local-dir}")
    String storageDir;

    @Test
    void exportHoldsTheUsersDataButNoSecrets() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "250", "sourceAccountId", bank,
                "payee", "Grocer", "tags", java.util.List.of("food")), 201);
        UserSession other = newUser();
        createAccount(other, "Someone else's", "CASH", "5");

        String body = mvc.perform(get("/api/v1/me/export").header("Authorization", s.token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        JsonNode export = json.readTree(body);
        assertThat(export.get("profile").get("id").asString()).isEqualTo(s.userId().toString());
        assertThat(export.get("accounts").size()).isEqualTo(1);
        assertThat(export.get("transactions").get(0).get("tags").asString()).isEqualTo("food");
        assertThat(export.get("devices").get(0).get("device_name").asString()).isEqualTo("test");
        assertThat(body).doesNotContain("password_hash").doesNotContain("token_hash").doesNotContain("Someone else");
    }

    @Test
    void deletingTheAccountNeedsThePasswordAndRemovesEverything() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        String tx = apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "10", "sourceAccountId", bank),
                201).get("id").asString();
        mvc.perform(multipart("/api/v1/transactions/" + tx + "/attachments")
                        .file(new MockMultipartFile("file", "r.png", "image/png", new byte[] {1, 2, 3}))
                        .header("Authorization", s.token()))
                .andExpect(status().isCreated());
        String key = jdbc.queryForObject("SELECT file_key FROM attachments WHERE transaction_id = ?::uuid", String.class, tx);
        assertThat(Files.exists(Path.of(storageDir, key))).isTrue();

        call(s, HttpMethod.DELETE, "/api/v1/me", Map.of("password", "wrong-password"), 403);
        call(s, HttpMethod.DELETE, "/api/v1/me", null, 403);
        call(s, HttpMethod.DELETE, "/api/v1/me", Map.of("password", "password123"), 204);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, s.userId())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class, s.userId()))
                .isZero();
        assertThat(Files.exists(Path.of(storageDir, key))).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'ACCOUNT_DELETED' AND entity_id = ?",
                Integer.class, s.userId().toString())).isEqualTo(1);
        call(s, HttpMethod.GET, "/api/v1/me", null, 401); // the old token no longer works
    }

    @Test
    void googleOnlyAccountsConfirmWithTheWordDelete() throws Exception {
        UserSession s = newUser();
        jdbc.update("UPDATE users SET password_hash = NULL WHERE id = ?", s.userId());
        call(s, HttpMethod.DELETE, "/api/v1/me", Map.of("confirm", "yes"), 400);
        call(s, HttpMethod.DELETE, "/api/v1/me", Map.of("confirm", "DELETE"), 204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, s.userId())).isZero();
    }

    @Test
    void everyResponseCarriesARequestId() throws Exception {
        String generated = mvc.perform(get("/api/v1/ping")).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(UUID.fromString(generated)).isNotNull();
        mvc.perform(get("/api/v1/ping").header("X-Request-Id", "app-1234abcd"))
                .andExpect(header().string("X-Request-Id", "app-1234abcd"));
        String unsafe = mvc.perform(get("/api/v1/ping").header("X-Request-Id", "bad id\nwith newline"))
                .andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(unsafe).doesNotContain("bad");
        assertThat(mvc.perform(get("/api/v1/ping")).andReturn().getResponse().getHeader("X-RateLimit-Remaining"))
                .isNotNull();
        // Deployed as a war the app lives under a context path; the limiter must still apply.
        assertThat(mvc.perform(get("/money-tracker/api/v1/ping").contextPath("/money-tracker"))
                .andReturn().getResponse().getHeader("X-RateLimit-Remaining")).isNotNull();
    }
}
