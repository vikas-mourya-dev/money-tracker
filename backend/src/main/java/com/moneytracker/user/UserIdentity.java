package com.moneytracker.user;

import java.time.Instant;
import java.util.UUID;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Table;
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
    @javax.persistence.Column(updatable = false)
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
