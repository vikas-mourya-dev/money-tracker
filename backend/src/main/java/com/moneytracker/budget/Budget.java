package com.moneytracker.budget;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A spending limit for one expense category (and its subcategories), or for all spending when category is null. */
@Entity
@Table(name = "budgets")
public class Budget {

    @Id
    private UUID id;
    private UUID userId;
    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    private BudgetPeriod period;

    private BigDecimal amount;

    @Column(length = 3, columnDefinition = "bpchar(3)") // char(3) in the schema
    private String currency;

    private short alertThresholdPct = 80;
    private boolean active = true;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected Budget() {
    }

    public Budget(UUID id, UUID userId) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.userId = userId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public BudgetPeriod getPeriod() {
        return period;
    }

    public void setPeriod(BudgetPeriod period) {
        this.period = period;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public int getAlertThresholdPct() {
        return alertThresholdPct;
    }

    public void setAlertThresholdPct(int pct) {
        this.alertThresholdPct = (short) pct;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
