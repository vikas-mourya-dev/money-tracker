package com.moneytracker.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Help and support tickets from the app. */
class SupportTests extends IntegrationTest {

    private UserSession admin() throws Exception {
        boolean exists = !jdbc.queryForList("SELECT 1 FROM users WHERE email = 'admin@example.com'").isEmpty();
        JsonNode auth = exists
                ? postJson("/api/v1/auth/login", Map.of("email", "admin@example.com", "password", "adminpass123"), 200)
                : signup("admin@example.com", "adminpass123");
        return new UserSession(bearer(auth), java.util.UUID.fromString(auth.get("user").get("id").asString()));
    }

    private static Map<String, Object> ticket(String subject) {
        Map<String, Object> m = new HashMap<>();
        m.put("kind", "BUG");
        m.put("subject", subject);
        m.put("message", "The dashboard shows the wrong month.\nSteps: open it on the 1st.");
        m.put("appVersion", "1.0.0 (12)");
        m.put("device", "Pixel 8, Android 15");
        m.put("logs", "E/Dashboard: month=2026-11");
        return m;
    }

    @Test
    void ticketIsStoredEmailedToAdminsAndManaged() throws Exception {
        UserSession adm = admin();
        UserSession user = newUser();
        JsonNode created = apiPost(user, "/api/v1/support/tickets", ticket("Wrong month"), 201);
        String id = created.get("id").asString();
        assertThat(created.get("createdAt").isNull()).isFalse();

        String payload = jdbc.queryForObject("""
                SELECT payload::text FROM notifications WHERE user_id = ? AND type = 'SUPPORT_TICKET' AND channel = 'EMAIL'
                ORDER BY created_at DESC LIMIT 1""", String.class, adm.userId());
        assertThat(payload).contains("admin@example.com").contains("[BUG] Wrong month").contains(id);
        assertThat(drainOutbox()).isPositive(); // the template renders

        assertThat(apiGet(user, "/api/v1/support/tickets").get(0).get("subject").asString()).isEqualTo("Wrong month");
        call(user, HttpMethod.GET, "/api/v1/admin/support/tickets", null, 403);

        JsonNode list = apiGet(adm, "/api/v1/admin/support/tickets?status=OPEN");
        assertThat(list.toString()).contains(id);
        assertThat(list.get(0).get("logs").isNull()).isTrue();
        JsonNode one = apiGet(adm, "/api/v1/admin/support/tickets/" + id);
        assertThat(one.get("logs").asString()).contains("month=2026-11");
        JsonNode closed = call(adm, HttpMethod.PATCH, "/api/v1/admin/support/tickets/" + id,
                Map.of("status", "CLOSED"), 200);
        assertThat(closed.get("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void ticketsAreValidatedAndLimited() throws Exception {
        UserSession user = newUser();
        Map<String, Object> tooLong = ticket("Logs");
        tooLong.put("logs", "x".repeat(20_481));
        apiPost(user, "/api/v1/support/tickets", tooLong, 400);
        Map<String, Object> noKind = ticket("No kind");
        noKind.remove("kind");
        apiPost(user, "/api/v1/support/tickets", noKind, 400);

        for (int i = 0; i < SupportService.MAX_PER_HOUR; i++) {
            apiPost(user, "/api/v1/support/tickets", ticket("Ticket " + i), 201);
        }
        JsonNode limited = apiPost(user, "/api/v1/support/tickets", ticket("One more"), 429);
        assertThat(limited.get("code").asString()).isEqualTo("too-many-tickets");
    }
}
