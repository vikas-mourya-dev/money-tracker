package com.moneytracker.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Phase 5: dashboard, reports and their exports, summary and new-device emails. */
class InsightsTests extends IntegrationTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Autowired
    SummaryEmailService summaries;

    @Autowired
    com.moneytracker.notification.EmailOutboxSender outbox;

    /** Sends the outbox through the mocked mail sender and returns the status of every email of this type. */
    private List<String> sendAndStatus(UUID id, String type) {
        org.mockito.Mockito.when(mailSender.createMimeMessage())
                .thenAnswer(i -> new jakarta.mail.internet.MimeMessage((jakarta.mail.Session) null));
        outbox.sendPending();
        return jdbc.queryForList("SELECT status FROM notifications WHERE user_id = ? AND type = ? AND channel = 'EMAIL'",
                String.class, id, type);
    }

    private Map<String, Object> tx(String type, String amount, String src, String dst, String category, String date,
            String payee, List<String> tags) {
        Map<String, Object> m = new HashMap<>();
        m.put("type", type);
        m.put("amount", amount);
        m.put("sourceAccountId", src);
        m.put("destinationAccountId", dst);
        m.put("categoryId", category);
        // noon IST on the given day, so the day is the same in UTC and IST
        m.put("occurredAt", java.time.LocalDate.parse(date).atTime(12, 0).atZone(IST).toInstant().toString());
        m.put("payee", payee);
        m.put("tags", tags);
        return m;
    }

    /** October 2026: salary 50,000, food 3,000 (1,000 of it in a subcategory), rent 15,000, a transfer. */
    private record Book(UserSession s, String bank, String cash, String food, String coffee) {
    }

    private Book october() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "10000");
        String cash = createAccount(s, "Cash", "CASH", "500");
        String food = systemCategory("Food and dining");
        String coffee = apiPost(s, "/api/v1/categories", Map.of("name", "Coffee", "type", "EXPENSE", "parentId", food), 201)
                .get("id").asString();
        apiPost(s, "/api/v1/transactions", tx("INCOME", "50000", null, bank, systemCategory("Salary"), "2026-10-01",
                "Acme Ltd", List.of()), 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "2000", bank, null, food, "2026-10-03", "Grocer",
                List.of("home")), 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "1000", cash, null, coffee, "2026-10-03", "Cafe",
                List.of("home", "fun")), 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "15000", bank, null, systemCategory("Rent"), "2026-10-05",
                "Landlord", List.of()), 201);
        apiPost(s, "/api/v1/transactions", tx("TRANSFER", "700", bank, cash, null, "2026-10-06", null, List.of()), 201);
        // September, for "previous month" and the opening balance
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "4000", bank, null, food, "2026-09-20", "Grocer",
                List.of()), 201);
        return new Book(s, bank, cash, food, coffee);
    }

    private static final String OCT = "from=2026-10-01&to=2026-10-31";

    @Test
    void spendingByCategoryRollsUpSubcategories() throws Exception {
        Book b = october();
        JsonNode r = apiGet(b.s(), "/api/v1/reports/spending-by-category?" + OCT);
        assertThat(r.get("rows").size()).isEqualTo(2);
        assertThat(r.get("rows").get(0).get("category").asString()).isEqualTo("Rent");
        assertThat(r.get("rows").get(1).get("total").decimalValue()).isEqualByComparingTo("3000");
        assertThat(r.get("totals").get("total").decimalValue()).isEqualByComparingTo("18000");

        JsonNode flat = apiGet(b.s(), "/api/v1/reports/spending-by-category?rollup=false&" + OCT);
        assertThat(flat.get("rows").size()).isEqualTo(3);

        JsonNode income = apiGet(b.s(), "/api/v1/reports/spending-by-category?categoryType=INCOME&" + OCT);
        assertThat(income.get("rows").get(0).get("category").asString()).isEqualTo("Salary");
    }

    @Test
    void incomeVsExpenseAndCashFlowIgnoreTransfers() throws Exception {
        Book b = october();
        JsonNode r = apiGet(b.s(), "/api/v1/reports/income-vs-expense?groupBy=MONTH&from=2026-09-01&to=2026-10-31");
        assertThat(r.get("rows").size()).isEqualTo(2);
        JsonNode oct = r.get("rows").get(1);
        assertThat(oct.get("period").asString()).isEqualTo("2026-10-01");
        assertThat(oct.get("income").decimalValue()).isEqualByComparingTo("50000");
        assertThat(oct.get("expense").decimalValue()).isEqualByComparingTo("18000");
        assertThat(oct.get("savingsRate").decimalValue()).isEqualByComparingTo("64.0");

        JsonNode flow = apiGet(b.s(), "/api/v1/reports/cash-flow?groupBy=DAY&" + OCT);
        // opening 10,500 minus September's 4,000
        assertThat(flow.get("totals").get("openingBalance").decimalValue()).isEqualByComparingTo("6500");
        assertThat(flow.get("totals").get("balance").decimalValue()).isEqualByComparingTo("38500");
        assertThat(flow.get("rows").size()).isEqualTo(3);
    }

    @Test
    void accountPayeeTagAndBudgetReports() throws Exception {
        Book b = october();
        JsonNode acc = apiGet(b.s(), "/api/v1/reports/account-balances?" + OCT);
        JsonNode bank = acc.get("rows").get(0);
        assertThat(bank.get("account").asString()).isEqualTo("Bank");
        assertThat(bank.get("start").decimalValue()).isEqualByComparingTo("6000");
        assertThat(bank.get("inflow").decimalValue()).isEqualByComparingTo("50000");
        assertThat(bank.get("outflow").decimalValue()).isEqualByComparingTo("17700");
        assertThat(bank.get("end").decimalValue()).isEqualByComparingTo(balance(b.s(), b.bank()));
        assertThat(acc.get("rows").get(1).get("end").decimalValue()).isEqualByComparingTo("200");

        JsonNode payees = apiGet(b.s(), "/api/v1/reports/payees?" + OCT);
        assertThat(payees.get("rows").get(0).get("payee").asString()).isEqualTo("Landlord");

        JsonNode tags = apiGet(b.s(), "/api/v1/reports/tags?" + OCT);
        assertThat(tags.get("rows").get(0).get("tag").asString()).isEqualTo("home");
        assertThat(tags.get("rows").get(0).get("expense").decimalValue()).isEqualByComparingTo("3000");

        apiPost(b.s(), "/api/v1/budgets", Map.of("categoryId", b.food(), "period", "MONTHLY", "amount", "2500"), 201);
        JsonNode perf = apiGet(b.s(), "/api/v1/reports/budget-performance?from=2026-09-01&to=2026-10-31");
        assertThat(perf.get("rows").size()).isEqualTo(2);
        assertThat(perf.get("rows").get(0).get("exceeded").asBoolean()).isTrue();  // September 4,000
        assertThat(perf.get("rows").get(1).get("spent").decimalValue()).isEqualByComparingTo("3000");

        assertThat(apiGet(b.s(), "/api/v1/reports").size()).isEqualTo(7);
        call(b.s(), org.springframework.http.HttpMethod.GET, "/api/v1/reports/nope", null, 400);
        call(b.s(), org.springframework.http.HttpMethod.GET, "/api/v1/reports/payees?from=2026-10-05&to=2026-10-01",
                null, 400);
    }

    @Test
    void reportsExportAsCsvAndPdf() throws Exception {
        Book b = october();
        var csv = mvc.perform(get("/api/v1/reports/spending-by-category/export?format=csv&" + OCT)
                        .header("Authorization", b.s().token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("spending-by-category_2026-10-01_2026-10-31.csv")))
                .andReturn().getResponse();
        String text = new String(csv.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(text).contains("Category,Transactions,Total,Share %").contains("Rent,1,15000");

        byte[] pdf = mvc.perform(get("/api/v1/reports/income-vs-expense/export?format=pdf&" + OCT)
                        .header("Authorization", b.s().token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void dashboardShowsTheMonthAtAGlance() throws Exception {
        Book b = october();
        JsonNode d = apiGet(b.s(), "/api/v1/dashboard?month=2026-10");
        assertThat(d.get("month").asString()).isEqualTo("2026-10");
        assertThat(d.get("totalBalance").decimalValue()).isEqualByComparingTo("38500");
        assertThat(d.get("accounts").size()).isEqualTo(2);
        assertThat(d.get("thisMonth").get("expense").decimalValue()).isEqualByComparingTo("18000");
        assertThat(d.get("previousMonth").get("expense").decimalValue()).isEqualByComparingTo("4000");
        assertThat(d.get("expenseChangePct").decimalValue()).isEqualByComparingTo("350.0");
        assertThat(d.get("topCategories").get(0).get("category").asString()).isEqualTo("Rent");
        assertThat(d.get("dailySpending").size()).isEqualTo(31);
        assertThat(d.get("dailySpending").get(2).get("expense").decimalValue()).isEqualByComparingTo("3000");
        assertThat(d.get("recentTransactions").size()).isEqualTo(6);
        assertThat(d.get("upcoming").isArray()).isTrue();

        JsonNode now = apiGet(b.s(), "/api/v1/dashboard");
        assertThat(now.get("thisMonth").get("expense").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void summaryEmailIsSentOncePerPeriodAfterEightLocal() throws Exception {
        Book b = october();
        UUID id = b.s().userId();
        jdbc.update("UPDATE users SET email_verified = true WHERE id = ?", id);
        Instant early = ZonedDateTime.of(2026, 11, 1, 7, 30, 0, 0, IST).toInstant();
        Instant later = ZonedDateTime.of(2026, 11, 1, 9, 0, 0, 0, IST).toInstant();
        summaries.sendDue(early);
        assertThat(summaryCount(id)).isZero();
        summaries.sendDue(later);
        summaries.sendDue(later.plusSeconds(3600));
        assertThat(summaryCount(id)).isEqualTo(1);
        String payload = jdbc.queryForObject("SELECT payload::text FROM notifications WHERE user_id = ? AND type = 'SUMMARY'",
                String.class, id);
        assertThat(payload).contains("October 2026").contains("\"expense\": \"18000.00\"");

        assertThat(SummaryEmailService.due("WEEKLY", ZonedDateTime.of(2026, 11, 2, 8, 0, 0, 0, IST)).from())
                .hasToString("2026-10-26");
        assertThat(sendAndStatus(id, "SUMMARY")).containsExactly("SENT"); // the template renders
        assertThat(SummaryEmailService.due("WEEKLY", ZonedDateTime.of(2026, 11, 3, 8, 0, 0, 0, IST))).isNull();
    }

    private int summaryCount(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'SUMMARY'",
                Integer.class, id);
    }

    @Test
    void newDeviceSignInIsReported() throws Exception {
        String email = "device" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        JsonNode auth = signup(email, "password123"); // device "test"
        UUID id = UUID.fromString(auth.get("user").get("id").asString());
        jdbc.update("UPDATE users SET email_verified = true WHERE id = ?", id);

        postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123", "deviceName", "test"), 200);
        assertThat(deviceAlerts(id)).isZero();
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123", "deviceName", "Pixel 9"), 200);
        assertThat(deviceAlerts(id)).isEqualTo(2); // in-app and email
        assertThat(sendAndStatus(id, "NEW_DEVICE_LOGIN")).containsExactly("SENT");
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123", "deviceName", "pixel 9"), 200);
        assertThat(deviceAlerts(id)).isEqualTo(2);

        jdbc.update("UPDATE user_preferences SET notify_new_device_login = false WHERE user_id = ?", id);
        postJson("/api/v1/auth/login", Map.of("email", email, "password", "password123", "deviceName", "Laptop"), 200);
        assertThat(deviceAlerts(id)).isEqualTo(2);
    }

    private int deviceAlerts(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'NEW_DEVICE_LOGIN'",
                Integer.class, id);
    }
}
