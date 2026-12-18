package com.moneytracker.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import com.fasterxml.jackson.databind.JsonNode;

/** Android sync: push, pull with cursor, conflicts, deletes, guest import. */
class SyncTests extends IntegrationTest {

    private static final long T0 = 1_796_000_000_000L; // a fixed time, epoch millis

    private static String systemId(String type, String name) {
        return UUID.nameUUIDFromBytes(("system-category:" + type + ":" + name.toLowerCase())
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static Map<String, Object> account(String id, long version, String name, long opening) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", id);
        m.put("version", version);
        m.put("name", name);
        m.put("type", "BANK");
        m.put("currency", "INR");
        m.put("openingBalance", opening);
        m.put("archived", false);
        return m;
    }

    private static Map<String, Object> expense(String id, long version, long paise, String source, String category) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", id);
        m.put("version", version);
        m.put("type", "EXPENSE");
        m.put("amount", paise);
        m.put("sourceAccountId", source);
        m.put("categoryId", category);
        m.put("occurredAt", T0);
        m.put("payee", "Cafe");
        return m;
    }

    private static Map<String, Object> push(List<?> accounts, List<?> categories, List<?> transactions) {
        Map<String, Object> m = new HashMap<>();
        m.put("accounts", accounts);
        m.put("categories", categories);
        m.put("transactions", transactions);
        return m;
    }

    private JsonNode pull(UserSession s, String cursor) throws Exception {
        return apiGet(s, "/api/v1/sync/pull" + (cursor == null ? "" : "?cursor=" + cursor));
    }

    @Test
    void systemCategoryIdsMatchThePhone() {
        assertThat(systemCategory("Food and dining")).isEqualTo(systemId("EXPENSE", "Food and dining"));
        assertThat(systemCategory("Salary")).isEqualTo(systemId("INCOME", "Salary"));
        Integer mismatched = jdbc.queryForObject("SELECT count(*) FROM categories WHERE user_id IS NULL", Integer.class);
        assertThat(mismatched).isEqualTo(29);
    }

    @Test
    void pushCreatesInPaiseAndPullReturnsEverythingOnce() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        String cat = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        Map<String, Object> category = new HashMap<>(Map.of("id", cat, "version", 0, "name", "Coffee", "type", "EXPENSE",
                "parentId", systemId("EXPENSE", "Food and dining"), "archived", false));
        JsonNode res = apiPost(s, "/api/v1/sync/push", push(List.of(account(acc, 0, "HDFC", 100_000)),
                List.of(category), List.of(expense(tx, 0, 12_550, acc, cat))), 200);
        assertThat(res.get("accounts").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("transactions").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("transactions").get(0).get("server").get("version").asLong()).isEqualTo(1);
        assertThat(res.get("transactions").get(0).get("server").get("amount").asLong()).isEqualTo(12_550);
        assertThat(balance(s, acc)).isEqualByComparingTo("874.50");

        JsonNode first = pull(s, null);
        assertThat(first.get("accounts").size()).isEqualTo(1);
        assertThat(first.get("accounts").get(0).get("currentBalance").asLong()).isEqualTo(87_450);
        assertThat(first.get("accounts").get(0).get("version").asLong()).isEqualTo(1); // balance moves do not bump it
        assertThat(first.get("categories").size()).isEqualTo(1);       // only the user's own categories
        assertThat(first.get("transactions").get(0).get("occurredAt").asLong()).isEqualTo(T0);
        assertThat(first.get("hasMore").asBoolean()).isFalse();
        String cursor = first.get("cursor").asText();

        JsonNode again = pull(s, cursor);
        assertThat(again.get("transactions").size()).isZero();
        assertThat(again.get("accounts").size()).isZero();

        // An edit made through the normal API shows up in the next pull, with a new version.
        apiPut(s, "/api/v1/transactions/" + tx, Map.of("type", "EXPENSE", "amount", "200", "sourceAccountId", acc,
                "categoryId", cat), 200);
        JsonNode next = pull(s, again.get("cursor").asText());
        assertThat(next.get("transactions").size()).isEqualTo(1);
        assertThat(next.get("transactions").get(0).get("version").asLong()).isEqualTo(2);
        assertThat(next.get("accounts").size()).isZero();
    }

    @Test
    void staleVersionsConflictUnlessNothingDiffers() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        String food = systemId("EXPENSE", "Food and dining");
        apiPost(s, "/api/v1/sync/push", push(List.of(account(acc, 0, "Cash", 0)), List.of(),
                List.of(expense(tx, 0, 5_000, acc, food))), 200);

        // A retry of the same create (the answer got lost) is not a conflict.
        JsonNode retry = apiPost(s, "/api/v1/sync/push", push(List.of(), List.of(),
                List.of(expense(tx, 0, 5_000, acc, food))), 200);
        assertThat(retry.get("transactions").get(0).get("status").asText()).isEqualTo("ACCEPTED");

        // The server row changes elsewhere: version 2.
        apiPut(s, "/api/v1/transactions/" + tx, Map.of("type", "EXPENSE", "amount", "70", "sourceAccountId", acc,
                "categoryId", food), 200);
        JsonNode stale = apiPost(s, "/api/v1/sync/push", push(List.of(), List.of(),
                List.of(expense(tx, 1, 9_900, acc, food))), 200);
        JsonNode r = stale.get("transactions").get(0);
        assertThat(r.get("status").asText()).isEqualTo("CONFLICT");
        assertThat(r.get("server").get("version").asLong()).isEqualTo(2);
        assertThat(r.get("server").get("amount").asLong()).isEqualTo(7_000);

        JsonNode fixed = apiPost(s, "/api/v1/sync/push", push(List.of(), List.of(),
                List.of(expense(tx, 2, 9_900, acc, food))), 200);
        assertThat(fixed.get("transactions").get(0).get("server").get("version").asLong()).isEqualTo(3);
        assertThat(balance(s, acc)).isEqualByComparingTo("-99");
        assertThat(apiGet(s, "/api/v1/transactions/" + tx).get("amount").decimalValue()).isEqualByComparingTo("99");
    }

    @Test
    void deletesTravelBothWays() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        String cat = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        String unused = UUID.randomUUID().toString();
        apiPost(s, "/api/v1/sync/push", push(List.of(account(acc, 0, "Bank", 10_000)),
                List.of(Map.of("id", cat, "version", 0, "name", "Snacks", "type", "EXPENSE", "archived", false),
                        Map.of("id", unused, "version", 0, "name", "Unused", "type", "EXPENSE", "archived", false)),
                List.of(expense(tx, 0, 1_000, acc, cat))), 200);
        String cursor = pull(s, null).get("cursor").asText();

        Map<String, Object> del = expense(tx, 1, 1_000, acc, cat);
        del.put("deletedAt", T0 + 1000);
        Map<String, Object> delCat = new HashMap<>(Map.of("id", cat, "version", 1, "name", "Snacks", "type", "EXPENSE",
                "archived", false, "deletedAt", T0 + 1000));
        Map<String, Object> delUnused = new HashMap<>(Map.of("id", unused, "version", 1, "name", "Unused",
                "type", "EXPENSE", "archived", false, "deletedAt", T0 + 1000));
        JsonNode res = apiPost(s, "/api/v1/sync/push", push(List.of(), List.of(delCat, delUnused), List.of(del)), 200);
        assertThat(res.get("transactions").get(0).get("server").get("deletedAt").isNull()).isFalse();
        // A category that history still points to is archived instead; an unused one is deleted.
        assertThat(res.get("categories").get(0).get("server").get("archived").asBoolean()).isTrue();
        assertThat(res.get("categories").get(1).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("categories").get(1).has("server")).isFalse();
        assertThat(balance(s, acc)).isEqualByComparingTo("100");

        JsonNode changes = pull(s, cursor);
        assertThat(changes.get("transactions").get(0).get("deletedAt").asLong()).isPositive();
        assertThat(changes.get("deletedCategoryIds").get(0).asText()).isEqualTo(unused);
        // A fresh device does not download things that are already gone.
        JsonNode fresh = pull(s, null);
        assertThat(fresh.get("transactions").size()).isZero();
        assertThat(fresh.get("deletedCategoryIds").size()).isZero();
    }

    @Test
    void undoOfASyncedDeleteBringsTheTransactionBack() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        String food = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        apiPost(s, "/api/v1/sync/push", push(List.of(account(acc, 0, "Bank", 10_000)),
                List.of(Map.of("id", food, "version", 0, "name", "Food", "type", "EXPENSE", "archived", false)),
                List.of(expense(tx, 0, 1_000, acc, food))), 200);
        Map<String, Object> del = expense(tx, 1, 1_000, acc, food);
        del.put("deletedAt", T0 + 1000);
        JsonNode gone = apiPost(s, "/api/v1/sync/push", push(List.of(), List.of(), List.of(del)), 200);
        long version = gone.get("transactions").get(0).get("server").get("version").asLong();
        assertThat(balance(s, acc)).isEqualByComparingTo("100");

        JsonNode back = apiPost(s, "/api/v1/sync/push",
                push(List.of(), List.of(), List.of(expense(tx, version, 1_000, acc, food))), 200);
        assertThat(back.get("transactions").get(0).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(back.get("transactions").get(0).get("server").get("deletedAt").isNull()).isTrue();
        assertThat(balance(s, acc)).isEqualByComparingTo("90");
        assertThat(apiGet(s, "/api/v1/transactions/" + tx).get("amount").decimalValue()).isEqualByComparingTo("10");
    }

    @Test
    void badItemsAreRejectedWithoutBlockingTheRest() throws Exception {
        UserSession a = newUser();
        UserSession b = newUser();
        String accA = UUID.randomUUID().toString();
        apiPost(a, "/api/v1/sync/push", push(List.of(account(accA, 0, "Mine", 0)), List.of(), List.of()), 200);

        String accB = UUID.randomUUID().toString();
        Map<String, Object> noSource = expense(UUID.randomUUID().toString(), 0, 100, null, null);
        noSource.remove("sourceAccountId");
        JsonNode res = apiPost(b, "/api/v1/sync/push", push(
                List.of(account(accA, 0, "Stolen id", 0), account(accB, 0, "Good", 0)),
                List.of(Map.of("id", systemId("EXPENSE", "Rent"), "version", 1, "name", "Mine now", "type", "EXPENSE",
                        "archived", false)),
                List.of(noSource, expense(UUID.randomUUID().toString(), 0, 300, accB, null))), 200);
        assertThat(res.get("accounts").get(0).get("status").asText()).isEqualTo("REJECTED");
        assertThat(res.get("accounts").get(0).get("code").asText()).isEqualTo("id-taken");
        assertThat(res.get("accounts").get(1).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(res.get("categories").get(0).get("code").asText()).isEqualTo("system-category");
        assertThat(res.get("transactions").get(0).get("status").asText()).isEqualTo("REJECTED");
        assertThat(res.get("transactions").get(1).get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(balance(b, accB)).isEqualByComparingTo("-3");
        call(a, HttpMethod.GET, "/api/v1/sync/pull?cursor=bad", null, 400);
    }

    @Test
    void pullPagesThroughLargeChanges() throws Exception {
        UserSession s = newUser();
        String acc = UUID.randomUUID().toString();
        List<Object> txs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            txs.add(expense(UUID.randomUUID().toString(), 0, 100 + i, acc, null));
        }
        apiPost(s, "/api/v1/sync/push", push(List.of(account(acc, 0, "Bank", 0)), List.of(), txs), 200);
        String cursor = null;
        int seen = 0;
        for (int page = 0; page < 10; page++) {
            JsonNode p = apiGet(s, "/api/v1/sync/pull?limit=2" + (cursor == null ? "" : "&cursor=" + cursor));
            seen += p.get("accounts").size() + p.get("transactions").size();
            cursor = p.get("cursor").asText();
            if (!p.get("hasMore").asBoolean()) {
                break;
            }
        }
        assertThat(seen).isEqualTo(6);
    }

    @Test
    void guestImportIsIdempotentRenamesClashesAndStaysQuiet() throws Exception {
        UserSession s = newUser();
        jdbc.update("UPDATE users SET email_verified = true WHERE id = ?", s.userId());
        createAccount(s, "Cash", "CASH", "0");
        String food = systemId("EXPENSE", "Food and dining");
        apiPost(s, "/api/v1/budgets", Map.of("categoryId", food, "period", "MONTHLY", "amount", "100"), 201);

        String acc = UUID.randomUUID().toString();
        String gone = UUID.randomUUID().toString();
        String tx = UUID.randomUUID().toString();
        Map<String, Object> deleted = account(gone, 0, "Old", 0);
        deleted.put("deletedAt", T0);
        Map<String, Object> big = expense(tx, 0, 9_000_000, acc, food);
        big.put("occurredAt", System.currentTimeMillis());
        Map<String, Object> body = push(List.of(account(acc, 0, "Cash", 500_00), deleted), List.of(), List.of(big));

        JsonNode first = apiPost(s, "/api/v1/import/guest", body, 200);
        JsonNode a = first.get("accounts").get(0);
        assertThat(a.get("status").asText()).isEqualTo("IMPORTED");
        assertThat(a.get("code").asText()).isEqualTo("renamed");
        assertThat(a.get("server").get("name").asText()).isEqualTo("Cash (phone)");
        assertThat(first.get("accounts").get(1).get("status").asText()).isEqualTo("SKIPPED");
        assertThat(first.get("transactions").get(0).get("status").asText()).isEqualTo("IMPORTED");

        JsonNode second = apiPost(s, "/api/v1/import/guest", body, 200);
        assertThat(second.get("accounts").get(0).get("status").asText()).isEqualTo("EXISTING");
        assertThat(second.get("transactions").get(0).get("status").asText()).isEqualTo("EXISTING");
        assertThat(balance(s, acc)).isEqualByComparingTo("-89500");

        Integer alerts = jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type IN"
                + " ('BUDGET_ALERT', 'LARGE_TRANSACTION')", Integer.class, s.userId());
        assertThat(alerts).isZero();
    }
}
