package com.moneytracker.recurring;

import java.time.ZonedDateTime;

public enum Frequency {
    DAILY, WEEKLY, MONTHLY, YEARLY;

    public ZonedDateTime next(ZonedDateTime from, int interval) {
        return switch (this) {
            case DAILY -> from.plusDays(interval);
            case WEEKLY -> from.plusWeeks(interval);
            case MONTHLY -> from.plusMonths(interval);
            case YEARLY -> from.plusYears(interval);
        };
    }
}
