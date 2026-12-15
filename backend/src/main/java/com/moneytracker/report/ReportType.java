package com.moneytracker.report;

import java.util.Locale;

import com.moneytracker.common.error.ApiException;

public enum ReportType {
    SPENDING_BY_CATEGORY("spending-by-category"),
    INCOME_VS_EXPENSE("income-vs-expense"),
    CASH_FLOW("cash-flow"),
    ACCOUNT_BALANCES("account-balances"),
    PAYEES("payees"),
    TAGS("tags"),
    BUDGET_PERFORMANCE("budget-performance");

    private final String slug;

    ReportType(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }

    public static ReportType fromSlug(String slug) {
        for (ReportType t : values()) {
            if (t.slug.equals(slug.toLowerCase(Locale.ROOT))) {
                return t;
            }
        }
        throw ApiException.badRequest("unknown-report", "Unknown report " + slug + ".");
    }
}
