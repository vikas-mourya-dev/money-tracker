package com.moneytracker.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import com.moneytracker.recurring.RecurringService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import com.fasterxml.jackson.databind.JsonNode;

/** Phase 4: budgets and alerts, recurring transactions, CSV, attachments, in-app notifications. */
class PlanningFeatureTests extends IntegrationTest {

    @Autowired
    RecurringService recurring;

    private Map<String, Object> expense(String amount, String account, String category) {
        Map<String, Object> m = new HashMap<>();
        m.put("type", "EXPENSE");
        m.put("amount", amount);
        m.put("sourceAccountId", account);
        m.put("categoryId", category);
        return m;
    }

    private int count(UUID userId, String type, String channel) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ? AND channel = ?",
                Integer.class, userId, type, channel);
        return n == null ? 0 : n;
    }

    @Test
    void budgetStatusAndAlertsFireOncePerLevel() throws Exception {
        UserSession s = newUser();
        jdbc.update("UPDATE users SET email_verified = true WHERE id = ?", s.userId());
        String bank = createAccount(s, "Bank", "BANK", "100000");
        String food = systemCategory("Food and dining");
        String coffee = apiPost(s, "/api/v1/categories", Map.of("name", "Coffee", "type", "EXPENSE", "parentId", food), 201)
                .get("id").asText();
        String budget = apiPost(s, "/api/v1/budgets",
                Map.of("categoryId", food, "period", "MONTHLY", "amount", "1000", "alertThresholdPct", 80), 201)
                .get("id").asText();

        apiPost(s, "/api/v1/transactions", expense("500", bank, food), 201);
        assertThat(count(s.userId(), "BUDGET_ALERT", "IN_APP")).isZero();

        apiPost(s, "/api/v1/transactions", expense("350", bank, coffee), 201); // subcategory counts: 85%
        apiPost(s, "/api/v1/transactions", expense("10", bank, coffee), 201);  // still 86%: no second alert
        assertThat(count(s.userId(), "BUDGET_ALERT", "IN_APP")).isEqualTo(1);
        assertThat(count(s.userId(), "BUDGET_ALERT", "EMAIL")).isEqualTo(1);

        apiPost(s, "/api/v1/transactions", expense("200", bank, food), 201); // 106%
        assertThat(count(s.userId(), "BUDGET_ALERT", "IN_APP")).isEqualTo(2);

        apiPost(s, "/api/v1/transactions", expense("999", bank, systemCategory("Rent")), 201); // other category
        JsonNode status = apiGet(s, "/api/v1/budgets/" + budget + "/status");
        assertThat(status.get("spent").decimalValue()).isEqualByComparingTo("1060");
        assertThat(status.get("percentUsed").asInt()).isEqualTo(106);
        assertThat(status.get("exceeded").asBoolean()).isTrue();
        assertThat(apiGet(s, "/api/v1/budgets/status").size()).isEqualTo(1);

        JsonNode inbox = apiGet(s, "/api/v1/notifications");
        assertThat(inbox.get("totalItems").asInt()).isEqualTo(2);
        assertThat(apiGet(s, "/api/v1/notifications/unread-count").get("unread").asInt()).isEqualTo(2);
        // One notification read: saved, so the count drops (needs a public @Transactional method on Spring 5).
        apiPost(s, "/api/v1/notifications/" + inbox.get("items").get(0).get("id").asText() + "/read", null, 204);
        assertThat(apiGet(s, "/api/v1/notifications/unread-count").get("unread").asInt()).isEqualTo(1);
        apiPost(s, "/api/v1/notifications/read-all", null, 204);
        assertThat(apiGet(s, "/api/v1/notifications/unread-count").get("unread").asInt()).isZero();
    }

    @Test
    void budgetsRejectIncomeCategories() throws Exception {
        UserSession s = newUser();
        apiPost(s, "/api/v1/budgets", Map.of("categoryId", systemCategory("Salary"), "period", "MONTHLY", "amount", "10"), 400);
        JsonNode overall = apiPost(s, "/api/v1/budgets", Map.of("period", "WEEKLY", "amount", "10"), 201);
        assertThat(overall.get("categoryName").asText()).isEqualTo("All spending");
    }

    @Test
    void recurringRuleCatchesUpOnceAndAdvances() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        Instant start = Instant.now().minus(Duration.ofDays(2)).minusSeconds(60);
        Map<String, Object> body = new HashMap<>(expense("100", bank, systemCategory("Rent")));
        body.put("frequency", "DAILY");
        body.put("payee", "Landlord");
        body.put("startAt", start.toString());
        String rule = apiPost(s, "/api/v1/recurring", body, 201).get("id").asText();

        recurring.runDue(Instant.now());
        recurring.runDue(Instant.now()); // a second run creates nothing new

        JsonNode list = apiGet(s, "/api/v1/transactions?q=Landlord");
        assertThat(list.get("totalItems").asInt()).isEqualTo(3); // two days ago, yesterday, today
        assertThat(balance(s, bank)).isEqualByComparingTo("700");
        JsonNode r = apiGet(s, "/api/v1/recurring/" + rule);
        assertThat(Instant.parse(r.get("nextRunAt").asText())).isAfter(Instant.now());
        assertThat(apiGet(s, "/api/v1/recurring/upcoming?days=7").size()).isBetween(6, 8);
    }

    @Test
    void recurringRulePausesWhenItsAccountIsArchived() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        Map<String, Object> body = new HashMap<>(expense("100", bank, null));
        body.put("frequency", "MONTHLY");
        body.put("startAt", Instant.now().minusSeconds(60).toString());
        String rule = apiPost(s, "/api/v1/recurring", body, 201).get("id").asText();
        apiPut(s, "/api/v1/accounts/" + bank, Map.of("archived", true), 200);

        recurring.runDue(Instant.now());
        assertThat(apiGet(s, "/api/v1/recurring/" + rule).get("active").asBoolean()).isFalse();
        assertThat(count(s.userId(), "RECURRING_PAUSED", "IN_APP")).isEqualTo(1);
        assertThat(balance(s, bank)).isEqualByComparingTo("1000");
    }

    @Test
    void recurringReminderIsSentOnceADayBefore() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        Map<String, Object> body = new HashMap<>(expense("100", bank, null));
        body.put("frequency", "MONTHLY");
        body.put("payee", "Netflix");
        body.put("startAt", Instant.now().plus(Duration.ofHours(5)).toString());
        apiPost(s, "/api/v1/recurring", body, 201);
        recurring.sendReminders(Instant.now());
        recurring.sendReminders(Instant.now());
        assertThat(count(s.userId(), "RECURRING_REMINDER", "IN_APP")).isEqualTo(1);
    }

    @Test
    void csvExportAndImportWithDryRunAndErrors() throws Exception {
        UserSession s = newUser();
        createAccount(s, "Bank", "BANK", "1000");
        createAccount(s, "Cash", "CASH", "0");
        String csv = """
                date,type,amount,from_account,to_account,category,payee,note,tags
                2026-12-01,EXPENSE,250,Bank,,Groceries,BigBasket,weekly shop,home|food
                2026-12-02 18:30,TRANSFER,100,Bank,Cash,,,,
                2026-12-03,,5000,,,Salary,ACME,,
                2026-12-04,EXPENSE,abc,Bank,,,,,
                2026-12-05,EXPENSE,10,Nowhere,,,,,
                """;
        // A third row with no type and no account is an error too.
        MockMultipartFile file = new MockMultipartFile("file", "tx.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        String dry = mvc.perform(multipart("/api/v1/transactions/import").file(file).param("dryRun", "true")
                        .header("Authorization", s.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode dryResult = json.readTree(dry);
        assertThat(dryResult.get("rows").asInt()).isEqualTo(5);
        assertThat(dryResult.get("imported").asInt()).isEqualTo(3);
        assertThat(dryResult.get("errors").size()).isEqualTo(2);
        assertThat(apiGet(s, "/api/v1/transactions").get("totalItems").asInt()).isZero();

        String real = mvc.perform(multipart("/api/v1/transactions/import").file(file).header("Authorization", s.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode result = json.readTree(real);
        // The salary row has no account and no default destination, so it fails on save.
        assertThat(result.get("imported").asInt()).isEqualTo(2);
        assertThat(result.get("errors").size()).isEqualTo(3);

        String exported = mvc.perform(get("/api/v1/transactions/export").header("Authorization", s.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(exported.lines().count()).isEqualTo(3);
        assertThat(exported).contains("BigBasket").contains("food|home").contains("2026-12-02 18:30");
    }

    @Test
    void attachmentsUploadDownloadAndDelete() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        String tx = apiPost(s, "/api/v1/transactions", expense("10", bank, null), 201).get("id").asText();
        String base = "/api/v1/transactions/" + tx + "/attachments";

        MockMultipartFile bad = new MockMultipartFile("file", "x.exe", "application/octet-stream", new byte[] {1});
        mvc.perform(multipart(base).file(bad).header("Authorization", s.token())).andExpect(status().isBadRequest());

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        MockMultipartFile receipt = new MockMultipartFile("file", "receipt.png", "image/png", png);
        String body = mvc.perform(multipart(base).file(receipt).header("Authorization", s.token()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("id").asText();

        byte[] back = mvc.perform(get(base + "/" + id).header("Authorization", s.token()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(back).isEqualTo(png);

        UserSession other = newUser();
        mvc.perform(get(base + "/" + id).header("Authorization", other.token())).andExpect(status().isNotFound());

        apiDelete(s, base + "/" + id, 204);
        assertThat(apiGet(s, base).size()).isZero();
    }
}
