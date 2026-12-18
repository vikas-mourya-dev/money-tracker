package com.moneytracker.auth;

import java.time.Instant;
import java.util.UUID;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

/** Single-use token for email verification or password reset (hash only). */
@Entity
@Table(name = "verification_tokens")
class VerificationToken {

    static final String EMAIL_VERIFY = "EMAIL_VERIFY";
    static final String PASSWORD_RESET = "PASSWORD_RESET";

    @Id
    @GeneratedValue
    private UUID id;
    private UUID userId;
    private String type;
    private String tokenHash;
    private Instant expiresAt;
    private Instant usedAt;
    private int attempts;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    protected VerificationToken() {
    }

    VerificationToken(UUID userId, String type, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.type = type;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    boolean isUsableAt(Instant now) {
        return usedAt == null && expiresAt.isAfter(now);
    }

    void use(Instant now) {
        usedAt = now;
    }

    /** Counts a wrong code; after [max] wrong tries the code stops working. */
    void failedAttempt(int max, Instant now) {
        attempts++;
        if (attempts >= max) {
            usedAt = now;
        }
    }

    String getTokenHash() {
        return tokenHash;
    }

    UUID getUserId() {
        return userId;
    }

    String getType() {
        return type;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
