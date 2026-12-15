package com.moneytracker.report;

/** Time bucket for trend reports. */
public enum GroupBy {
    DAY("day"), WEEK("week"), MONTH("month"), YEAR("year");

    private final String sql;

    GroupBy(String sql) {
        this.sql = sql;
    }

    /** The date_trunc unit; a fixed word, never user text, so it is safe in SQL. */
    public String sqlUnit() {
        return sql;
    }
}
