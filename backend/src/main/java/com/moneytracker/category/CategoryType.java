package com.moneytracker.category;

public enum CategoryType {
    INCOME, EXPENSE,
    /** Optional label on a transfer, such as Savings or Credit card bill. */
    TRANSFER,
    /** Groups lending and borrowing, such as Friends or Family. */
    DEBT
}
