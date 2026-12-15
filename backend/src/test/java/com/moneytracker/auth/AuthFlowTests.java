package com.moneytracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.notification.EmailOutboxSender;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

class AuthFlowTests extends IntegrationTest {

    @Autowired
    EmailOutboxSender outbox;

    @Autowired
    AuthService authService;

    @BeforeEach
    void mail() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
    }

    private static String email() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    @Test
    void signupReturnsTokensAndMeWorks() throws Exception {
        String email = email();
        JsonNode auth = signup(email, "password123");
        assertThat(auth.get("refreshToken").asString()).isNotBlank();
        assertThat(auth.get("user").get("emailVerified").asBoolean()).isFalse();

        mvc.perform(get("/api/v1/me").header("Authorization", bearer(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.permissions.length()").value(9))
                .andExpect(jsonPath("$.hasPassword").value(true));
    }

    @Test
    void duplicateSignupIsRejected() throws Exception {
        String email = email();
        signup(email, "password123");
        JsonNode err = postJson("/api/v1/auth/signup",
                Map.of("email", email.toUpperCase(), "password", "password123", "fullName", "X"), 409);
        assertThat(err.get("code").asString()).isEqualTo("email-taken");
    }

    @Test
    void validationErrorsListFields() throws Exception {
        JsonNode err = postJson("/api/v1/auth/signup", Map.of("email", "bad", "password", "short", "fullName", ""), 400);
        assertThat(err.get("errors").propertyNames()).contains("email", "password", "fullName");
    }

    @Test
    void protectedRoutesNeedAValidToken() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithWrongPasswordLocksAfterFiveTries() throws Exception {
        String email = email();
        signup(email, "password123");
        for (int i = 0; i < 5; i++) {
            postJson("/api/v1/auth/login", Map.of("email", email, "password", "wrong-pass"), 401);
        }
        JsonNode locked = postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123"), 423);
        assertThat(locked.get("code").asString()).isEqualTo("account-locked");
    }

    @Test
    void loginSucceedsWithRightPassword() throws Exception {
        String email = email();
        signup(email, "password123");
        JsonNode auth = postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123"), 200);
        assertThat(auth.get("accessToken").asString()).isNotBlank();
    }

    @Test
    void refreshRotatesAndReuseRevokesTheFamily() throws Exception {
        JsonNode auth = signup(email(), "password123");
        String first = auth.get("refreshToken").asString();

        JsonNode second = postJson("/api/v1/auth/refresh", Map.of("refreshToken", first), 200);
        String secondToken = second.get("refreshToken").asString();
        assertThat(secondToken).isNotEqualTo(first);

        // Reusing the first token looks like theft: it fails and kills the newer token too.
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", first), 401);
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", secondToken), 401);
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        JsonNode auth = signup(email(), "password123");
        String refresh = auth.get("refreshToken").asString();
        postJson("/api/v1/auth/logout", Map.of("refreshToken", refresh), 204);
        postJson("/api/v1/auth/refresh", Map.of("refreshToken", refresh), 401);
    }

    @Test
    void logoutEverywhereKillsAccessTokens() throws Exception {
        JsonNode auth = signup(email(), "password123");
        mvc.perform(post("/api/v1/auth/logout-all").header("Authorization", bearer(auth)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(auth)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void verificationEmailIsSentAndTokenVerifies() throws Exception {
        String email = email();
        JsonNode auth = signup(email, "password123");
        UUID userId = UUID.fromString(auth.get("user").get("id").asString());

        String raw = rawTokenFromOutbox(userId, "VERIFY_EMAIL");
        assertThat(outbox.sendPending()).isGreaterThanOrEqualTo(1);

        String stored = jdbc.queryForObject(
                "SELECT payload::text FROM notifications WHERE user_id = ? AND type = 'VERIFY_EMAIL'", String.class, userId);
        assertThat(stored).doesNotContain(raw); // the secret is wiped once sent

        mvc.perform(get("/api/v1/auth/verify-email").param("token", raw)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.emailVerified").value(true));
        // single use
        mvc.perform(get("/api/v1/auth/verify-email").param("token", raw)).andExpect(status().isBadRequest());
    }

    @Test
    void passwordResetFlow() throws Exception {
        String email = email();
        JsonNode auth = signup(email, "password123");
        UUID userId = UUID.fromString(auth.get("user").get("id").asString());

        postJson("/api/v1/auth/forgot-password", Map.of("email", email), 202);
        postJson("/api/v1/auth/forgot-password", Map.of("email", "nobody@example.com"), 202);
        String raw = rawTokenFromOutbox(userId, "PASSWORD_RESET");

        postJson("/api/v1/auth/reset-password", Map.of("token", raw, "newPassword", "newpassword456"), 200);
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123"), 401);
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "newpassword456"), 200);
        // old access token no longer works
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(auth))).andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordReturnsFreshTokens() throws Exception {
        String email = email();
        JsonNode auth = signup(email, "password123");
        String body = json.writeValueAsString(Map.of("currentPassword", "password123", "newPassword", "another789"));
        String fresh = mvc.perform(put("/api/v1/me/password").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode freshAuth = json.readTree(fresh);
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(freshAuth))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(auth))).andExpect(status().isUnauthorized());
    }

    @Test
    void googleSignInCreatesThenReusesAccount() throws Exception {
        String email = email();
        when(googleVerifier.verify("good-token"))
                .thenReturn(new GoogleIdTokenVerifier.GoogleUser("g-" + email, email, true, "Gina Google"));

        JsonNode first = postJson("/api/v1/auth/google", Map.of("idToken", "good-token"), 200);
        JsonNode second = postJson("/api/v1/auth/google", Map.of("idToken", "good-token"), 200);
        assertThat(first.get("user").get("id").asString()).isEqualTo(second.get("user").get("id").asString());
        assertThat(first.get("user").get("emailVerified").asBoolean()).isTrue();

        mvc.perform(get("/api/v1/me").header("Authorization", bearer(first)))
                .andExpect(jsonPath("$.hasPassword").value(false))
                .andExpect(jsonPath("$.linkedProviders[0]").value("GOOGLE"));
        // Google-only accounts cannot log in with a password
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "anything1"), 401);
    }

    @Test
    void googleSignInLinksToExistingPasswordAccount() throws Exception {
        String email = email();
        JsonNode pwd = signup(email, "password123");
        when(googleVerifier.verify("link-token"))
                .thenReturn(new GoogleIdTokenVerifier.GoogleUser("g2-" + email, email, true, "Linked"));

        JsonNode g = postJson("/api/v1/auth/google", Map.of("idToken", "link-token"), 200);
        assertThat(g.get("user").get("id").asString()).isEqualTo(pwd.get("user").get("id").asString());
        assertThat(g.get("user").get("emailVerified").asBoolean()).isTrue();
    }

    @Test
    void badGoogleTokenIsRejected() throws Exception {
        when(googleVerifier.verify(any())).thenThrow(
                ApiException.unauthorized("invalid-google-token", "The Google sign-in token is not valid."));
        JsonNode err = postJson("/api/v1/auth/google", Map.of("idToken", "forged"), 401);
        assertThat(err.get("code").asString()).isEqualTo("invalid-google-token");
    }

    /** Reads the raw token the way the email would carry it, before the sender wipes it. */
    private String rawTokenFromOutbox(UUID userId, String type) {
        String payload = jdbc.queryForObject("""
                SELECT payload->'vars'->>'secret_token' FROM notifications
                WHERE user_id = ? AND type = ? ORDER BY created_at DESC LIMIT 1
                """, String.class, userId, type);
        assertThat(payload).isNotBlank();
        return payload;
    }
}
