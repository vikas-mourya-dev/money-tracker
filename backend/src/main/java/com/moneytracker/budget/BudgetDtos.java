package com.moneytracker.budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public final class BudgetDtos {

    private BudgetDtos() {
    }

    /**
     * @param categoryId an expense category, or null for a budget on all spending
     */
    public record BudgetRequest(
            UUID id,
            UUID categoryId,
            @NotNull BudgetPeriod period,
            @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 4) BigDecimal amount,
            @Min(1) @Max(100) Integer alertThresholdPct,
            Boolean active) {
    }

    public record BudgetView(UUID id, UUID categoryId, String categoryName, BudgetPeriod period, BigDecimal amount,
            String currency, int alertThresholdPct, boolean active) {
    }

    public record BudgetStatus(
            BudgetView budget,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal spent,
            BigDecimal remaining,
            int percentUsed,
            boolean overThreshold,
            boolean exceeded) {
    }
}
