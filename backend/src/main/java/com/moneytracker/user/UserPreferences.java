package com.moneytracker.user;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;

/** Per-user settings. Default source and destination accounts are set once accounts exist (phase 3). */
@Entity
@Table(name = "user_preferences")
public class UserPreferences {

    @Id
    private UUID userId;
    private UUID defaultSourceAccountId;
    private UUID defaultDestinationAccountId;
    private UUID defaultExpenseCategoryId;
    private UUID defaultIncomeCategoryId;
    private boolean notifyBudgetAlerts = true;
    private BigDecimal notifyLargeTransactionAbove;
    private boolean notifyLowBalance = true;
    private boolean notifyNewDeviceLogin = true;
    private String summaryEmailFrequency = "MONTHLY";

    @UpdateTimestamp
    private Instant updatedAt;

    protected UserPreferences() {
    }

    public UserPreferences(UUID userId) {
        this.userId = userId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getDefaultSourceAccountId() {
        return defaultSourceAccountId;
    }

    public void setDefaultSourceAccountId(UUID id) {
        this.defaultSourceAccountId = id;
    }

    public UUID getDefaultDestinationAccountId() {
        return defaultDestinationAccountId;
    }

    public void setDefaultDestinationAccountId(UUID id) {
        this.defaultDestinationAccountId = id;
    }

    public UUID getDefaultExpenseCategoryId() {
        return defaultExpenseCategoryId;
    }

    public void setDefaultExpenseCategoryId(UUID id) {
        this.defaultExpenseCategoryId = id;
    }

    public UUID getDefaultIncomeCategoryId() {
        return defaultIncomeCategoryId;
    }

    public void setDefaultIncomeCategoryId(UUID id) {
        this.defaultIncomeCategoryId = id;
    }

    public boolean isNotifyBudgetAlerts() {
        return notifyBudgetAlerts;
    }

    public void setNotifyBudgetAlerts(boolean v) {
        this.notifyBudgetAlerts = v;
    }

    public BigDecimal getNotifyLargeTransactionAbove() {
        return notifyLargeTransactionAbove;
    }

    public void setNotifyLargeTransactionAbove(BigDecimal v) {
        this.notifyLargeTransactionAbove = v;
    }

    public boolean isNotifyLowBalance() {
        return notifyLowBalance;
    }

    public void setNotifyLowBalance(boolean v) {
        this.notifyLowBalance = v;
    }

    public boolean isNotifyNewDeviceLogin() {
        return notifyNewDeviceLogin;
    }

    public void setNotifyNewDeviceLogin(boolean v) {
        this.notifyNewDeviceLogin = v;
    }

    public String getSummaryEmailFrequency() {
        return summaryEmailFrequency;
    }

    public void setSummaryEmailFrequency(String v) {
        this.summaryEmailFrequency = v;
    }
}
