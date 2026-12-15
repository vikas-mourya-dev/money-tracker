package com.moneytracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MoneyFlowTests extends IntegrationTest {

    private static Map<String, Object> tx(String type, String amount, String source, String destination,
            String category) {
        Map<String, Object> m = new HashMap<>();
        m.put("type", type);
        m.put("amount", amount);
        m.put("sourceAccountId", source);
        m.put("destinationAccountId", destination);
        m.put("categoryId", category);
        return m;
    }

    @Test
    void accountsUseBaseCurrencyAndRejectDuplicateNames() throws Exception {
        UserSession s = newUser();
        JsonNode a = apiPost(s, "/api/v1/accounts", Map.of("name", "Wallet", "type", "CASH", "openingBalance", "500"), 201);
        assertThat(a.get("currency").asString()).isEqualTo("INR");
        assertThat(a.get("currentBalance").decimalValue()).isEqualByComparingTo("500");
        JsonNode dup = apiPost(s, "/api/v1/accounts", Map.of("name", "wallet", "type", "CASH"), 409);
        assertThat(dup.get("code").asString()).isEqualTo("name-taken");
        assertThat(apiGet(s, "/api/v1/accounts").size()).isEqualTo(1);
    }

    @Test
    void incomeExpenseAndTransferMoveBalancesAndEditsCorrectThem() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "1000");
        String cash = createAccount(s, "Cash", "CASH", "0");

        apiPost(s, "/api/v1/transactions", tx("INCOME", "2500", null, bank, systemCategory("Salary")), 201);
        JsonNode expense = apiPost(s, "/api/v1/transactions", tx("EXPENSE", "300.50", bank, null, systemCategory("Groceries")), 201);
        apiPost(s, "/api/v1/transactions", tx("TRANSFER", "200", bank, cash, null), 201);

        assertThat(balance(s, bank)).isEqualByComparingTo("2999.50");
        assertThat(balance(s, cash)).isEqualByComparingTo("200");

        // Edit the expense: move it to cash and change the amount.
        String id = expense.get("id").asString();
        apiPut(s, "/api/v1/transactions/" + id, tx("EXPENSE", "50", cash, null, systemCategory("Groceries")), 200);
        assertThat(balance(s, bank)).isEqualByComparingTo("3300");
        assertThat(balance(s, cash)).isEqualByComparingTo("150");

        apiDelete(s, "/api/v1/transactions/" + id, 204);
        assertThat(balance(s, cash)).isEqualByComparingTo("200");
        call(s, org.springframework.http.HttpMethod.GET, "/api/v1/transactions/" + id, null, 404);
    }

    @Test
    void defaultsFillMissingAccountAndCategory() throws Exception {
        UserSession s = newUser();
        String wallet = createAccount(s, "Wallet", "CASH", "1000");
        String food = systemCategory("Food and dining");
        // Without defaults an expense needs a source.
        JsonNode err = apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "10"), 400);
        assertThat(err.get("code").asString()).isEqualTo("missing-source");

        apiPut(s, "/api/v1/me/defaults", Map.of("defaultSourceAccountId", wallet, "defaultDestinationAccountId", wallet,
                "defaultExpenseCategoryId", food), 200);
        JsonNode t = apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "99"), 201);
        assertThat(t.get("sourceAccountId").asString()).isEqualTo(wallet);
        assertThat(t.get("categoryId").asString()).isEqualTo(food);
        assertThat(balance(s, wallet)).isEqualByComparingTo("901");
    }

    @Test
    void rulesAreEnforced() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "0");
        assertThat(apiPost(s, "/api/v1/transactions", tx("TRANSFER", "5", bank, bank, null), 400).get("code").asString())
                .isEqualTo("same-account");
        assertThat(apiPost(s, "/api/v1/transactions", tx("INCOME", "5", bank, bank, null), 400).get("code").asString())
                .isEqualTo("invalid-accounts");
        assertThat(apiPost(s, "/api/v1/transactions", tx("EXPENSE", "5", bank, null, systemCategory("Salary")), 400)
                .get("code").asString()).isEqualTo("category-type-mismatch");
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "-5", bank, null, null), 400);

        UserSession other = newUser();
        apiPost(other, "/api/v1/transactions", tx("EXPENSE", "5", bank, null, null), 404);
        apiDelete(other, "/api/v1/accounts/" + bank, 404);
    }

    @Test
    void createWithClientIdIsIdempotent() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "100");
        Map<String, Object> body = tx("EXPENSE", "10", bank, null, null);
        body.put("id", UUID.randomUUID().toString());
        JsonNode first = apiPost(s, "/api/v1/transactions", body, 201);
        JsonNode again = apiPost(s, "/api/v1/transactions", body, 201);
        assertThat(again.get("id").asString()).isEqualTo(first.get("id").asString());
        assertThat(balance(s, bank)).isEqualByComparingTo("90");
    }

    @Test
    void listFiltersByTypeCategoryTreeTagAndText() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "10000");
        String food = systemCategory("Food and dining");
        String coffee = apiPost(s, "/api/v1/categories", Map.of("name", "Coffee", "type", "EXPENSE", "parentId", food), 201)
                .get("id").asString();

        Map<String, Object> latte = tx("EXPENSE", "4", bank, null, coffee);
        latte.put("payee", "Blue Tokai");
        latte.put("tags", List.of("trip-goa"));
        apiPost(s, "/api/v1/transactions", latte, 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "40", bank, null, food), 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "900", bank, null, systemCategory("Rent")), 201);
        apiPost(s, "/api/v1/transactions", tx("INCOME", "100", null, bank, null), 201);

        assertThat(apiGet(s, "/api/v1/transactions?type=EXPENSE").get("totalItems").asInt()).isEqualTo(3);
        assertThat(apiGet(s, "/api/v1/transactions?categoryId=" + food).get("totalItems").asInt()).isEqualTo(2);
        assertThat(apiGet(s, "/api/v1/transactions?tag=TRIP-GOA").get("totalItems").asInt()).isEqualTo(1);
        assertThat(apiGet(s, "/api/v1/transactions?q=tokai").get("totalItems").asInt()).isEqualTo(1);
        assertThat(apiGet(s, "/api/v1/transactions?minAmount=100").get("totalItems").asInt()).isEqualTo(2);
        JsonNode page = apiGet(s, "/api/v1/transactions?size=2");
        assertThat(page.get("items").size()).isEqualTo(2);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(apiGet(s, "/api/v1/transactions/tags").get(0).asString()).isEqualTo("trip-goa");
    }

    @Test
    void usedAccountIsArchivedNotDeletedAndThenRejected() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "100");
        String spare = createAccount(s, "Spare", "CASH", "0");
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "10", bank, null, null), 201);

        JsonNode archived = apiDelete(s, "/api/v1/accounts/" + bank, 200);
        assertThat(archived.get("archived").asBoolean()).isTrue();
        apiDelete(s, "/api/v1/accounts/" + spare, 204);

        assertThat(apiPost(s, "/api/v1/transactions", tx("EXPENSE", "10", bank, null, null), 400).get("code").asString())
                .isEqualTo("account-archived");
        assertThat(apiGet(s, "/api/v1/accounts").size()).isZero();
        assertThat(apiGet(s, "/api/v1/accounts?includeArchived=true").size()).isEqualTo(1);
    }

    @Test
    void openingBalanceCorrectionAndHistory() throws Exception {
        UserSession s = newUser();
        String bank = createAccount(s, "Bank", "BANK", "100");
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "30", bank, null, null), 201);
        JsonNode updated = apiPut(s, "/api/v1/accounts/" + bank, Map.of("openingBalance", "150"), 200);
        assertThat(updated.get("currentBalance").decimalValue()).isEqualByComparingTo("120");

        String today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toString();
        JsonNode history = apiGet(s, "/api/v1/accounts/" + bank + "/balance-history?from=" + today + "&to=" + today);
        assertThat(history.get(history.size() - 1).get("balance").decimalValue()).isEqualByComparingTo("120");
    }

    @Test
    void systemCategoriesAreReadOnly() throws Exception {
        UserSession s = newUser();
        assertThat(apiGet(s, "/api/v1/categories?type=INCOME").size()).isEqualTo(6);
        apiPut(s, "/api/v1/categories/" + systemCategory("Rent"), Map.of("name", "Housing"), 403);
        String mine = apiPost(s, "/api/v1/categories", Map.of("name", "Pets", "type", "EXPENSE"), 201).get("id").asString();
        apiPut(s, "/api/v1/categories/" + mine, Map.of("name", "Pet care"), 200);
        apiDelete(s, "/api/v1/categories/" + mine, 204);
    }

    @Test
    void largeExpenseEmailsVerifiedUsers() throws Exception {
        UserSession s = newUser();
        jdbc.update("UPDATE users SET email_verified = true WHERE id = ?", s.userId());
        apiPut(s, "/api/v1/me/preferences", Map.of("notifyLargeTransactionAbove", "1000"), 200);
        String bank = createAccount(s, "Bank", "BANK", "5000");
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "999", bank, null, null), 201);
        apiPost(s, "/api/v1/transactions", tx("EXPENSE", "1500", bank, null, null), 201);
        Integer emails = jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE user_id = ? AND type = 'LARGE_TRANSACTION'", Integer.class,
                s.userId());
        assertThat(emails).isEqualTo(1);
        assertThat(balance(s, bank)).isEqualByComparingTo(new BigDecimal("2501"));
    }
}
