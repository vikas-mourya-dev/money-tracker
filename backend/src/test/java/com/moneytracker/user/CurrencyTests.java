package com.moneytracker.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.moneytracker.IntegrationTest;
import org.junit.jupiter.api.Test;

/** Switching the account's currency relabels everything, keeps the numbers, and phones pull it. */
class CurrencyTests extends IntegrationTest {

    @Test
    void changingCurrencyRelabelsEverything() throws Exception {
        UserSession s = newUser();
        String cash = createAccount(s, "Wallet", "CASH", "1000");
        apiPost(s, "/api/v1/transactions", Map.of("type", "EXPENSE", "amount", "250", "sourceAccountId", cash), 201);
        apiPost(s, "/api/v1/debts", Map.of("person", "Ravi", "direction", "LENT", "amount", "100"), 201);
        String cursor = apiGet(s, "/api/v1/sync/pull").get("cursor").asText();

        JsonNode me = apiPut(s, "/api/v1/me/currency", Map.of("currency", "USD"), 200);
        assertThat(me.get("baseCurrency").asText()).isEqualTo("USD");
        assertThat(apiGet(s, "/api/v1/accounts/" + cash).get("currency").asText()).isEqualTo("USD");
        assertThat(balance(s, cash)).isEqualByComparingTo("750"); // same number, no conversion
        assertThat(apiGet(s, "/api/v1/dashboard").toString()).contains("750");

        JsonNode changes = apiGet(s, "/api/v1/sync/pull?cursor=" + cursor);
        assertThat(changes.get("accounts").get(0).get("currency").asText()).isEqualTo("USD");
        assertThat(changes.get("transactions").get(0).get("currency").asText()).isEqualTo("USD");
        assertThat(changes.get("debts").get(0).get("currency").asText()).isEqualTo("USD");
    }

    @Test
    void onlyTwoDecimalCurrencies() throws Exception {
        UserSession s = newUser();
        apiPut(s, "/api/v1/me/currency", Map.of("currency", "JPY"), 400);
        apiPut(s, "/api/v1/me/currency", Map.of("currency", "XYZ"), 400);
    }
}
