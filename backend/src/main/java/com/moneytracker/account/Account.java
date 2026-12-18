package com.moneytracker.account;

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

/** A money source or destination: a wallet, bank account, card and so on. */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private UUID id;
    private UUID userId;
    private String name;

    @Enumerated(EnumType.STRING)
    private AccountType type;

    @Column(length = 3, columnDefinition = "bpchar(3)") // char(3) in the schema
    private String currency;

    private BigDecimal openingBalance = BigDecimal.ZERO;

    /** Kept in step by {@link BalanceService}; never set directly from a request. */
    private BigDecimal currentBalance = BigDecimal.ZERO;

    private String icon;
    private String color;
    private boolean archived;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    private Instant deletedAt;

    protected Account() {
    }

    public Account(UUID id, UUID userId, String name, AccountType type, String currency, BigDecimal openingBalance) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.userId = userId;
        this.name = name;
        this.type = type;
        this.currency = currency;
        this.openingBalance = openingBalance;
        this.currentBalance = openingBalance;
    }

    public boolean isUsable() {
        return !archived && deletedAt == null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AccountType getType() {
        return type;
    }

    public void setType(AccountType type) {
        this.type = type;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getOpeningBalance() {
        return openingBalance;
    }

    public void setOpeningBalance(BigDecimal openingBalance) {
        this.openingBalance = openingBalance;
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void markDeleted(Instant at) {
        this.deletedAt = at;
    }
}
