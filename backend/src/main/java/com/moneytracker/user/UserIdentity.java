package com.moneytracker.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

/** A linked external login, such as a Google account. */
@Entity
@Table(name = "user_identities")
public class UserIdentity {

    public static final String GOOGLE = "GOOGLE";

    @Id
    @GeneratedValue
    private UUID id;
    private UUID userId;
    private String provider;
    private String providerSubject;
    private String email;

    @CreationTimestamp
    private Instant createdAt;

    protected UserIdentity() {
    }

    public UserIdentity(UUID userId, String provider, String providerSubject, String email) {
        this.userId = userId;
        this.provider = provider;
        this.providerSubject = providerSubject;
        this.email = email;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getProvider() {
        return provider;
    }
}
