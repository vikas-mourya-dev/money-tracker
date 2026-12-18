package com.moneytracker.auth;

import java.time.Instant;
import java.util.UUID;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

/** A stored refresh token (hash only). Tokens rotate on every use; all tokens from one login share a family. */
@Entity
@Table(name = "refresh_tokens")
class RefreshToken {

    @Id
    @GeneratedValue
    private UUID id;
    private UUID userId;
    private String tokenHash;
    private UUID familyId;
    private String deviceName;
    private Instant expiresAt;
    private Instant revokedAt;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    protected RefreshToken() {
    }

    RefreshToken(UUID userId, String tokenHash, UUID familyId, String deviceName, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.deviceName = deviceName;
        this.expiresAt = expiresAt;
    }

    boolean isRevoked() {
        return revokedAt != null;
    }

    boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }

    UUID getUserId() {
        return userId;
    }

    UUID getFamilyId() {
        return familyId;
    }

    String getDeviceName() {
        return deviceName;
    }
}
