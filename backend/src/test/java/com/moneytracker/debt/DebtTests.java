package com.moneytracker.debt;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.JsonNode;

/** Lending and borrowing, transfer categories and pinned or hidden categories, over REST and sync. */
class DebtTests extends IntegrationTest {

    private static final long T0 = 1_796_000_000_000L;

    private static String systemId(String type, String name) {
        return UUID.nameUUIDFromBytes(("system-category:" + type + ":" + name.toLowerCase())
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    @Test
    void seedsHaveThePhoneIds() {
        assertThat(systemCategory("Savings")).isEqualTo(systemId("TRANSFER", "Savings"));
        assertThat(systemCategory("Credit card bill")).isEqualTo(systemId("TRANSFER", "Credit card bill"));
        assertThat(systemCategory("Friends")).isEqualTo(systemId("DEBT", "Friends"));
        assertThat(systemCategory("Personal loan")).isEqualTo(systemId("DEBT", "Personal loan"));
    }

    @Test
    void lendingMovesMoneyAndRepaymentsReduceWhatIsOwed() throws Exception {
        UserSession s = newUser();
        String cash = createAccount(s, "Wallet", "CASH", "1000");
        String friends = systemCategory("Friends");
        JsonNode debt = apiPost(s, "/api/v1/debts", Map.of("person", "Ravi", "direction", "LENT", "amount", "500",
                "categoryId", friends, "dueDate", "2027-01-31"), 201);
        String debtId = debt.get("id").asText();
        assertThat(debt.get("currency").asText()).isEqualTo("INR");
        assertThat(debt.get("outstanding").decimalValue()).isEqualByComparingTo("500");

        // The money leaves the wallet through a LEND transaction; its category comes from the debt.
        JsonNode lend = apiPost(s, "/api/v1/transactions", Map.of("type", "LEND", "amount", "500",
                "sourceAccountId", cash, "debtId", debtId), 201);
        assertThat(lend.get("categoryId").asText()).isEqualTo(friends);
        assertThat(lend.get("debtId").asText()).isEqualTo(debtId);
        assertThat(balance(s, cash)).isEqualByComparingTo("500");

        apiPost(s, "/api/v1/transactions", Map.of("type", "BORROW", "amount", "200", "destinationAccountId", cash,
                "debtId", debtId), 201);
        assertThat(balance(s, cash)).isEqualByComparingTo("700");
        JsonNode after = apiGet(s, "/api/v1/debts/" + debtId);
        assertThat(after.get("repaid").decimalValue()).isEqualByComparingTo("200");
        assertThat(after.get("outstanding").decimalValue()).isEqualByComparingTo("300");

        // Rules: a debt is needed, only for LEND/BORROW, and cannot go while transactions point at it.
        apiPost(s, "/api/v1/transactions", Map.of("type", "LEND", "amount", "1", "sourceAccountId", cash), 400);
        apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "1", "sourceAccountId", cash,
                "debtId", debtId), 400);
        apiPost(s, "/api/v1/transactions", Map.of("type", "LEND", "amount", "1", "sourceAccountId", cash,
                "debtId", debtId, "categoryId", systemCategory("Salary")), 400);
        apiDelete(s, "/api/v1/debts/" + debtId, 409);

        // Settled debts drop out of the default list.
        Map<String, Object> settle = new HashMap<>(Map.of("person", "Ravi", "direction", "LENT", "amount", "500",
                "settledAt", "2027-01-15T10:00:00Z"));
        apiPut(s, "/api/v1/debts/" + debtId, settle, 200);
        assertThat(apiGet(s, "/api/v1/debts").size()).isZero();
        assertThat(apiGet(s, "/api/v1/debts?includeSettled=true").size()).isEqualTo(1);

        // Another user cannot use this debt.
        UserSession other = newUser();
        String theirs = createAccount(other, "Bank", "BANK", "100");
        apiPost(other, "/api/v1/transactions", Map.of("type", "LEND", "amount", "1", "sourceAccountId", theirs,
                "debtId", debtId), 404);
    }

    @Test
    void transfersMayCarryATransferCategory() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        String piggy = createAccount(s, "Piggy", "BANK", "0");
        JsonNode t = apiPost(s, "/api/v1/transactions", Map.of("type", "TRANSFER", "amount", "100",
                "sourceAccountId", bank, "destinationAccountId", piggy, "categoryId", systemCategory("Savings")), 201);
        assertThat(t.get("categoryId").asText()).isEqualTo(systemCategory("Savings"));
        apiPost(s, "/api/v1/transactions", Map.of("type", "TRANSFER", "amount", "100", "sourceAccountId", bank,
                "destinationAccountId", piggy, "categoryId", systemCategory("Salary")), 400);
        JsonNode custom = apiPost(s, "/api/v1/categories", Map.of("name", "Gold", "type", "TRANSFER"), 201);
        apiPost(s, "/api/v1/transactions", Map.of("type", "TRANSFER", "amount", "10", "sourceAccountId", bank,
                "destinationAccountId", piggy, "categoryId", custom.get("id").asText()), 201);
        apiPost(s, "/api/v1/categories", Map.of("name", "Office pool", "type", "DEBT"), 201);
    }

    @Test
    void categoryPrefsWorkOverRestAndSync() throws Exception {
        UserSession s = newUser();
        String food = systemCategory("Food and dining");
        String rent = systemCategory("Rent");
        apiPut(s, "/api/v1/categories/" + food + "/prefs", Map.of("pinned", true, "pinOrder", 2, "hidden", false), 200);
        JsonNode prefs = apiGet(s, "/api/v1/categories/prefs");
        assertThat(prefs.size()).isEqualTo(1);
        assertThat(prefs.get(0).get("pinOrder").asInt()).isEqualTo(2);

        JsonNode pulled = apiGet(s, "/api/v1/sync/pull");
        assertThat(pulled.get("categoryPrefs").size()).isEqualTo(1);
        long version = pulled.get("categoryPrefs").get(0).get("version").asLong();
        String cursor = pulled.get("cursor").asText();

        JsonNode res = apiPost(s, "/api/v1/sync/push", Map.of("categoryPrefs", List.of(
                Map.of("categoryId", food, "version", version, "pinned", true, "pinOrder", 0, "hidden", false),
                Map.of("categoryId", rent, "version", 0, "pinned", false, "pinOrder", 0, "hidden", true))), 200);
        assertThat(res.get("categoryPrefs").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("categoryPrefs").get(1).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("categoryPrefs").get(1).get("server").get("hidden").asBoolean()).isTrue();

        // A stale version is a conflict.
        JsonNode stale = apiPost(s, "/api/v1/sync/push", Map.of("categoryPrefs", List.of(
                Map.of("categoryId", food, "version", version, "pinned", false, "pinOrder", 5, "hidden", false))), 200);
        assertThat(stale.get("categoryPrefs").get(0).get("status").asText()).isEqualTo("CONFLICT");

        assertThat(apiGet(s, "/api/v1/sync/pull?cursor=" + cursor).get("categoryPrefs").size()).isEqualTo(2);
        // Unknown categories are refused.
        JsonNode bad = apiPost(s, "/api/v1/sync/push", Map.of("categoryPrefs", List.of(Map.of("categoryId",
                UUID.randomUUID().toString(), "version", 0, "pinned", true, "pinOrder", 0, "hidden", false))), 200);
        assertThat(bad.get("categoryPrefs").get(0).get("status").asText()).isEqualTo("REJECTED");
    }

    @Test
    void debtsSyncAndImportWithTheirTransactions() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        String debt = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        Map<String, Object> account = Map.of("id", acc, "version", 0, "name", "Cash", "type", "CASH",
                "currency", "INR", "openingBalance", 100_000, "archived", false);
        Map<String, Object> debtItem = new HashMap<>(Map.of("id", debt, "version", 0, "person", "Asha",
                "direction", "BORROWED", "amount", 25_000, "categoryId", systemId("DEBT", "Family"),
                "occurredAt", T0, "dueDate", "2027-03-01"));
        Map<String, Object> borrow = new HashMap<>(Map.of("id", tx, "version", 0, "type", "BORROW", "amount", 25_000,
                "destinationAccountId", acc, "debtId", debt, "occurredAt", T0));
        Map<String, Object> pref = Map.of("categoryId", systemId("DEBT", "Family"), "version", 0, "pinned", true,
                "pinOrder", 1, "hidden", false);
        JsonNode res = apiPost(s, "/api/v1/import/guest", Map.of("accounts", List.of(account),
                "debts", List.of(debtItem), "transactions", List.of(borrow), "categoryPrefs", List.of(pref)), 200);
        assertThat(res.get("debts").get(0).get("status").asText()).isEqualTo("IMPORTED");
        assertThat(res.get("debts").get(0).get("server").get("amount").asLong()).isEqualTo(25_000);
        assertThat(res.get("debts").get(0).get("server").get("dueDate").asText()).isEqualTo("2027-03-01");
        assertThat(res.get("transactions").get(0).get("status").asText()).isEqualTo("IMPORTED");
        assertThat(res.get("categoryPrefs").get(0).get("status").asText()).isEqualTo("IMPORTED");
        assertThat(balance(s, acc)).isEqualByComparingTo("1250");

        JsonNode pulled = apiGet(s, "/api/v1/sync/pull");
        assertThat(pulled.get("debts").size()).isEqualTo(1);
        assertThat(pulled.get("transactions").get(0).get("debtId").asText()).isEqualTo(debt);

        // Deleting the transaction and the debt in one push works: transactions go first.
        Map<String, Object> txDel = new HashMap<>(borrow);
        txDel.put("version", 1);
        txDel.put("deletedAt", T0 + 1);
        Map<String, Object> debtDel = new HashMap<>(debtItem);
        debtDel.put("version", 1);
        debtDel.put("deletedAt", T0 + 1);
        JsonNode del = apiPost(s, "/api/v1/sync/push", Map.of("transactions", List.of(txDel),
                "debts", List.of(debtDel)), 200);
        assertThat(del.get("transactions").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(del.get("debts").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(del.get("debts").get(0).get("server").get("deletedAt").isNull()).isFalse();
        assertThat(balance(s, acc)).isEqualByComparingTo("1000");
    }

    @Test
    void cashFlowCountsLending() throws Exception {
        UserSession s = newUser();
        String cash = createAccount(s, "Wallet", "CASH", "1000");
        String debtId = apiPost(s, "/api/v1/debts", Map.of("person", "Ravi", "direction", "LENT", "amount", "300",
                "occurredAt", "2026-06-10T10:00:00Z"), 201).get("id").asText();
        apiPost(s, "/api/v1/transactions", Map.of("type", "LEND", "amount", "300", "sourceAccountId", cash,
                "debtId", debtId, "occurredAt", "2026-06-10T10:00:00Z"), 201);
        JsonNode report = apiGet(s, "/api/v1/reports/cash-flow?from=2026-06-01&to=2026-06-30&groupBy=MONTH");
        assertThat(report.get("totals").get("lending").decimalValue()).isEqualByComparingTo("-300");
        assertThat(report.get("totals").get("balance").decimalValue()).isEqualByComparingTo("700");
    }
    @Test
    void aRecordOnlyLoanMovesNoBalance() throws Exception {
        UserSession s = newUser();
        String cash = createAccount(s, "Wallet", "CASH", "1000");
        String debtId = apiPost(s, "/api/v1/debts", Map.of("person", "Asha", "direction", "BORROWED", "amount", "400",
                "occurredAt", "2026-06-10T10:00:00Z"), 201).get("id").asText();
        // No account: just a note of who is owed what.
        JsonNode borrow = apiPost(s, "/api/v1/transactions", Map.of("type", "BORROW", "amount", "400",
                "debtId", debtId, "occurredAt", "2026-06-10T10:00:00Z"), 201);
        assertThat(borrow.get("destinationAccountId").isNull()).isTrue();
        assertThat(borrow.get("currency").asText()).isEqualTo("INR");
        apiPost(s, "/api/v1/transactions", Map.of("type", "LEND", "amount", "100",
                "debtId", debtId, "occurredAt", "2026-06-12T10:00:00Z"), 201);
        assertThat(balance(s, cash)).isEqualByComparingTo("1000");
        assertThat(apiGet(s, "/api/v1/debts/" + debtId).get("outstanding").decimalValue()).isEqualByComparingTo("300");
        JsonNode report = apiGet(s, "/api/v1/reports/cash-flow?from=2026-06-01&to=2026-06-30&groupBy=MONTH");
        assertThat(report.get("totals").get("lending").decimalValue()).isEqualByComparingTo("0");
        assertThat(report.get("totals").get("balance").decimalValue()).isEqualByComparingTo("1000");
    }
}
