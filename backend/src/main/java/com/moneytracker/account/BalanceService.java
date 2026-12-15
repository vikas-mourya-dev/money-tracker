package com.moneytracker.account;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Moves account balances with single atomic SQL updates, so two requests at once can never lose an update.
 */
@Service
public class BalanceService {

    private final JdbcTemplate jdbc;

    public BalanceService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(UUID accountId, BigDecimal delta) {
        if (accountId == null || delta.signum() == 0) {
            return;
        }
        jdbc.update("UPDATE accounts SET current_balance = current_balance + ?, updated_at = now() WHERE id = ?",
                delta, accountId);
    }

    /** Applies a transaction's effect (sign = 1) or undoes it (sign = -1). */
    public void apply(UUID sourceAccountId, UUID destinationAccountId, BigDecimal amount, int sign) {
        BigDecimal signed = sign >= 0 ? amount : amount.negate();
        add(sourceAccountId, signed.negate());
        add(destinationAccountId, signed);
    }
}
