package com.moneytracker.notification;

import java.time.Instant;
import java.util.UUID;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.CreationTimestamp;

/** One message to a user, on one channel. Email rows double as the outbox the sender works through. */
@Entity
@Table(name = "notifications")
public class Notification {

    public static final String EMAIL = "EMAIL";
    public static final String IN_APP = "IN_APP";
    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue
    private UUID id;
    private UUID userId;
    private String type;
    private String channel;
    private String status = PENDING;

    @Column(columnDefinition = "jsonb")
    @ColumnTransformer(write = "?::jsonb")
    private String payload;

    private int attempts;
    private String lastError;
    private Instant sentAt;
    private Instant readAt;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(UUID userId, String type, String channel, String payload) {
        this.userId = userId;
        this.type = type;
        this.channel = channel;
        this.payload = payload;
    }

    public void markSent(String redactedPayload, Instant at) {
        this.status = SENT;
        this.sentAt = at;
        this.payload = redactedPayload;
        this.lastError = null;
    }

    /** In-app notifications are delivered as soon as they are stored. */
    public void markDelivered() {
        this.status = SENT;
        this.sentAt = Instant.now();
    }

    public void markRead(Instant at) {
        if (readAt == null) {
            readAt = at;
        }
    }

    public void markAttemptFailed(String error, int maxAttempts) {
        this.attempts++;
        this.lastError = error == null ? null : error.substring(0, Math.min(error.length(), 1000));
        if (attempts >= maxAttempts) {
            this.status = FAILED;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getType() {
        return type;
    }

    public String getChannel() {
        return channel;
    }

    public String getStatus() {
        return status;
    }

    public String getPayload() {
        return payload;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
