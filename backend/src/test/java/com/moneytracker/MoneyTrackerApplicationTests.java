package com.moneytracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MoneyTrackerApplicationTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywaySeedsRolesWithPermissions() {
        List<String> roles = jdbc.queryForList("SELECT name FROM roles ORDER BY name", String.class);
        assertThat(roles).containsExactly("ADMIN", "SUPPORT", "USER");

        Integer adminPerms = jdbc.queryForObject("""
                SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id WHERE r.name = 'ADMIN'
                """, Integer.class);
        Integer userPerms = jdbc.queryForObject("""
                SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id WHERE r.name = 'USER'
                """, Integer.class);
        assertThat(adminPerms).isEqualTo(13);
        assertThat(userPerms).isEqualTo(9);
    }

    @Test
    void flywaySeedsSystemCategories() {
        Integer income = jdbc.queryForObject(
                "SELECT count(*) FROM categories WHERE user_id IS NULL AND type = 'INCOME'", Integer.class);
        Integer expense = jdbc.queryForObject(
                "SELECT count(*) FROM categories WHERE user_id IS NULL AND type = 'EXPENSE'", Integer.class);
        assertThat(income).isEqualTo(6);
        assertThat(expense).isEqualTo(16);
    }

    @Test
    void transferToSameAccountIsRejectedByTheDatabase() {
        String userId = jdbc.queryForObject(
                "INSERT INTO users (email, full_name) VALUES ('t@example.com', 'Test') RETURNING id::text", String.class);
        String accountId = jdbc.queryForObject("""
                INSERT INTO accounts (user_id, name, type, currency) VALUES (?::uuid, 'Wallet', 'CASH', 'INR')
                RETURNING id::text
                """, String.class, userId);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO transactions (user_id, type, amount, currency, source_account_id, destination_account_id, occurred_at)
                VALUES (?::uuid, 'TRANSFER', 100, 'INR', ?::uuid, ?::uuid, now())
                """, userId, accountId, accountId))
                .hasMessageContaining("ck_transactions_accounts");

        jdbc.update("DELETE FROM users WHERE id = ?::uuid", userId);
    }

    @Test
    void pingAndHealthAreReachable() throws Exception {
        mvc.perform(get("/api/v1/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiSpecIsPublished() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Money Tracker API"));
    }

    @Test
    void unknownRouteReturnsProblemDetails() throws Exception {
        mvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound());
    }
}
