package com.moneytracker.recurring;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.moneytracker.transaction.TransactionType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A template that creates a transaction every day, week, month or year. */
@Entity
@Table(name = "recurring_rules")
public class RecurringRule {

    @Id
    private UUID id;
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private TransactionType type;

    private BigDecimal amount;

    @Column(length = 3, columnDefinition = "bpchar(3)") // char(3) in the schema
    private String currency;

    private UUID sourceAccountId;
    private UUID destinationAccountId;
    private UUID categoryId;
    private String payee;
    private String note;

    @Enumerated(EnumType.STRING)
    private Frequency frequency;

    private int intervalCount = 1;
    private Instant nextRunAt;
    private Instant endAt;
    private boolean active = true;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected RecurringRule() {
    }

    public RecurringRule(UUID id, UUID userId) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.userId = userId;
    }

    public boolean isFinishedAt(Instant when) {
        return endAt != null && when.isAfter(endAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public TransactionType getType() {
        return type;
    }

    public void setType(TransactionType type) {
        this.type = type;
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

    public UUID getSourceAccountId() {
        return sourceAccountId;
    }

    public void setSourceAccountId(UUID id) {
        this.sourceAccountId = id;
    }

    public UUID getDestinationAccountId() {
        return destinationAccountId;
    }

    public void setDestinationAccountId(UUID id) {
        this.destinationAccountId = id;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public String getPayee() {
        return payee;
    }

    public void setPayee(String payee) {
        this.payee = payee;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Frequency getFrequency() {
        return frequency;
    }

    public void setFrequency(Frequency frequency) {
        this.frequency = frequency;
    }

    public int getIntervalCount() {
        return intervalCount;
    }

    public void setIntervalCount(int intervalCount) {
        this.intervalCount = intervalCount;
    }

    public Instant getNextRunAt() {
        return nextRunAt;
    }

    public void setNextRunAt(Instant nextRunAt) {
        this.nextRunAt = nextRunAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public void setEndAt(Instant endAt) {
        this.endAt = endAt;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
