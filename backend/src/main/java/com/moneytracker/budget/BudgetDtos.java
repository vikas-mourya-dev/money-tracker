package com.moneytracker.budget;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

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
