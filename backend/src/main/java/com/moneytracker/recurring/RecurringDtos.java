package com.moneytracker.recurring;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.moneytracker.transaction.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class RecurringDtos {

    private RecurringDtos() {
    }

    /**
     * @param startAt the first time a transaction is created (default now)
     * @param endAt   optional last moment a transaction may be created
     */
    public record RecurringRequest(
            UUID id,
            @NotNull TransactionType type,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount,
            UUID sourceAccountId,
            UUID destinationAccountId,
            UUID categoryId,
            @Size(max = 150) String payee,
            @Size(max = 500) String note,
            @NotNull Frequency frequency,
            @Min(1) @Max(365) Integer interval,
            Instant startAt,
            Instant endAt,
            Boolean active) {
    }

    public record RecurringView(UUID id, TransactionType type, BigDecimal amount, String currency,
            UUID sourceAccountId, UUID destinationAccountId, UUID categoryId, String payee, String note,
            Frequency frequency, int interval, Instant nextRunAt, Instant endAt, boolean active) {

        static RecurringView of(RecurringRule r) {
            return new RecurringView(r.getId(), r.getType(), r.getAmount(), r.getCurrency(), r.getSourceAccountId(),
                    r.getDestinationAccountId(), r.getCategoryId(), r.getPayee(), r.getNote(), r.getFrequency(),
                    r.getIntervalCount(), r.getNextRunAt(), r.getEndAt(), r.isActive());
        }
    }

    public record UpcomingOccurrence(UUID ruleId, Instant runAt, TransactionType type, BigDecimal amount,
            String currency, String payee) {
    }
}
