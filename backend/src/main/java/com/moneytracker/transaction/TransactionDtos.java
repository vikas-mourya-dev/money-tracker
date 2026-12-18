package com.moneytracker.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    /**
     * Creates or replaces a transaction. Leave out the source (expense, transfer), destination (income, transfer)
     * or category to use your defaults. {@code occurredAt} defaults to now.
     *
     * @param id optional id chosen by the app; creating twice with the same id returns the first one
     */
    public record TransactionRequest(
            UUID id,
            @NotNull TransactionType type,
            @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount,
            UUID sourceAccountId,
            UUID destinationAccountId,
            UUID categoryId,
            Instant occurredAt,
            @Size(max = 150) String payee,
            @Size(max = 500) String note,
            @Size(max = 10) List<@Size(min = 1, max = 50) String> tags,
            UUID debtId) {

        /** Without a debt: income, expense and transfer. */
        public TransactionRequest(UUID id, TransactionType type, BigDecimal amount, UUID sourceAccountId,
                UUID destinationAccountId, UUID categoryId, Instant occurredAt, String payee, String note,
                List<String> tags) {
            this(id, type, amount, sourceAccountId, destinationAccountId, categoryId, occurredAt, payee, note, tags,
                    null);
        }
    }

    public record BulkTransactionRequest(@NotEmpty @Size(max = 500) List<@Valid TransactionRequest> transactions) {
    }

    public record TransactionView(
            UUID id,
            TransactionType type,
            BigDecimal amount,
            String currency,
            UUID sourceAccountId,
            UUID destinationAccountId,
            UUID categoryId,
            UUID recurringRuleId,
            Instant occurredAt,
            String payee,
            String note,
            List<String> tags,
            UUID debtId,
            Instant createdAt,
            Instant updatedAt) {

        public static TransactionView of(Transaction t) {
            return new TransactionView(t.getId(), t.getType(), t.getAmount(), t.getCurrency(),
                    t.getSourceAccountId(), t.getDestinationAccountId(), t.getCategoryId(), t.getRecurringRuleId(),
                    t.getOccurredAt(), t.getPayee(), t.getNote(), t.getTags().stream().map(Tag::getName).toList(),
                    t.getDebtId(), t.getCreatedAt(), t.getUpdatedAt());
        }
    }

    public record DefaultsRequest(
            UUID defaultSourceAccountId,
            UUID defaultDestinationAccountId,
            UUID defaultExpenseCategoryId,
            UUID defaultIncomeCategoryId) {
    }

    public record DefaultsView(
            UUID defaultSourceAccountId,
            UUID defaultDestinationAccountId,
            UUID defaultExpenseCategoryId,
            UUID defaultIncomeCategoryId) {
    }
}
