package com.moneytracker.transaction;

import com.moneytracker.category.CategoryType;

public enum TransactionType {
    /** Money arrives in a destination account. */
    INCOME,
    /** Money leaves a source account. */
    EXPENSE,
    /** Money moves from a source account to a destination account. */
    TRANSFER,
    /** Money leaves a source account to a debt: lending to someone, or paying back what you borrowed. */
    LEND,
    /** Money arrives in a destination account from a debt: borrowing, or being paid back. */
    BORROW;

    public CategoryType categoryType() {
        return switch (this) {
            case INCOME -> CategoryType.INCOME;
            case EXPENSE -> CategoryType.EXPENSE;
            case TRANSFER -> CategoryType.TRANSFER;
            case LEND, BORROW -> CategoryType.DEBT;
        };
    }
}
