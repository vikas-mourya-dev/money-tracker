package com.moneytracker.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published inside the database transaction that creates, edits or deletes a money transaction, so other modules
 * (budget alerts, large-transaction emails) can react without this module knowing about them.
 *
 * @param before the values before the change, or null on create
 * @param after  the values after the change, or null on delete
 */
public record TransactionChangedEvent(UUID userId, Snapshot before, Snapshot after) {

    public boolean isCreate() {
        return before == null && after != null;
    }

    public record Snapshot(UUID id, TransactionType type, BigDecimal amount, String currency, UUID sourceAccountId,
            UUID destinationAccountId, UUID categoryId, Instant occurredAt, String payee, UUID recurringRuleId) {

        static Snapshot of(Transaction t) {
            return new Snapshot(t.getId(), t.getType(), t.getAmount(), t.getCurrency(), t.getSourceAccountId(),
                    t.getDestinationAccountId(), t.getCategoryId(), t.getOccurredAt(), t.getPayee(),
                    t.getRecurringRuleId());
        }
    }
}
