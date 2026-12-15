package com.moneytracker.account;

public enum AccountType {
    CASH, BANK, CARD, WALLET, LOAN, INVESTMENT;

    /** Card and loan balances may go below zero; for the rest a negative balance is still allowed but unusual. */
    public boolean isLiability() {
        return this == CARD || this == LOAN;
    }
}
