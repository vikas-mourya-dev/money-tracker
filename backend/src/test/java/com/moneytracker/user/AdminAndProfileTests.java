package com.moneytracker.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import com.fasterxml.jackson.databind.JsonNode;

class AdminAndProfileTests extends IntegrationTest {

    private JsonNode admin() throws Exception {
        List<String> existing = jdbc.queryForList("SELECT id::text FROM users WHERE email = 'admin@example.com'", String.class);
        if (existing.isEmpty()) {
            return signup("admin@example.com", "adminpass123");
        }
        return postJson("/api/v1/auth/login", Map.of("email", "admin@example.com", "password", "adminpass123"), 200);
    }

    @Test
    void ordinaryUserCannotReachAdminEndpoints() throws Exception {
        JsonNode user = signup("plain-" + UUID.randomUUID() + "@example.com", "password123");
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(user)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void adminEmailGetsAdminRoleAndCanManageUsers() throws Exception {
        JsonNode admin = admin();
        JsonNode user = signup("managed-" + UUID.randomUUID() + "@example.com", "password123");
        String userId = user.get("user").get("id").asText();

        mvc.perform(get("/api/v1/admin/users").param("q", "managed-").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").isNumber());

        // Disable the user: their token stops working at once.
        mvc.perform(patch("/api/v1/admin/users/" + userId).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(user))).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/admin/audit-log").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").exists());
        mvc.perform(get("/api/v1/admin/roles").header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void adminCanGrantSupportRole() throws Exception {
        JsonNode admin = admin();
        JsonNode user = signup("support-" + UUID.randomUUID() + "@example.com", "password123");
        String userId = user.get("user").get("id").asText();
        mvc.perform(patch("/api/v1/admin/users/" + userId).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"SUPPORT\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2));
    }

    @Test
    void profileAndPreferencesUpdate() throws Exception {
        JsonNode user = signup("prefs-" + UUID.randomUUID() + "@example.com", "password123");
        mvc.perform(patch("/api/v1/me").header("Authorization", bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Renamed\",\"baseCurrency\":\"USD\",\"timezone\":\"Europe/London\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Renamed"))
                .andExpect(jsonPath("$.baseCurrency").value("USD"));
        mvc.perform(patch("/api/v1/me").header("Authorization", bearer(user))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"Mars/Base\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-timezone"));

        mvc.perform(put("/api/v1/me/preferences").header("Authorization", bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notifyBudgetAlerts\":false,\"summaryEmailFrequency\":\"WEEKLY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifyBudgetAlerts").value(false))
                .andExpect(jsonPath("$.summaryEmailFrequency").value("WEEKLY"));
    }
}
