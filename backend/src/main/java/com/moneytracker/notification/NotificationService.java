package com.moneytracker.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Queues notifications. Emails are written to the outbox in the caller's transaction and sent later by
 * {@link EmailOutboxSender}, so an API call never waits on the mail server and nothing is sent for a rolled-back
 * change.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    /** Template variables with this prefix hold secrets (links with tokens) and are removed once the email is sent. */
    public static final String SECRET_PREFIX = "secret_";

    private final NotificationRepository repository;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;

    public NotificationService(NotificationRepository repository, ObjectMapper json, JdbcTemplate jdbc) {
        this.repository = repository;
        this.json = json;
        this.jdbc = jdbc;
    }

    /** Adds a message to the user's in-app list. */
    @Transactional
    public Notification addInApp(UUID userId, String type, Map<String, Object> data) {
        log.info("In-app notification {} for user {}", type, userId);
        Notification n = new Notification(userId, type, Notification.IN_APP, com.moneytracker.common.JsonText.write(json, data));
        n.markDelivered();
        return repository.save(n);
    }

    /**
     * True if a notification of this type already exists for the user with this dedupe key, so the same alert
     * (for example "budget X passed 80% in December") is sent once.
     */
    public boolean alreadySent(UUID userId, String type, String dedupeKey) {
        Integer n = jdbc.queryForObject("""
                SELECT count(*) FROM notifications WHERE user_id = ? AND type = ? AND payload->>'dedupeKey' = ?
                """, Integer.class, userId, type, dedupeKey);
        return n != null && n > 0;
    }

    /** Whether this user wants optional emails at all: only verified addresses get them. */
    public boolean canEmail(UUID userId) {
        Boolean verified = jdbc.queryForObject("SELECT email_verified FROM users WHERE id = ?", Boolean.class, userId);
        return Boolean.TRUE.equals(verified);
    }

    public String emailOf(UUID userId) {
        return jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, userId);
    }

    @Transactional
    public Notification queueEmail(UUID userId, String to, EmailType type, Map<String, Object> variables) {
        return queueEmail(userId, to, type, variables, null);
    }

    /** Queues an email; a non-null dedupe key lets {@link #alreadySent} find it later. */
    @Transactional
    public Notification queueEmail(UUID userId, String to, EmailType type, Map<String, Object> variables,
            String dedupeKey) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", to);
        payload.put("vars", variables);
        if (dedupeKey != null) {
            payload.put("dedupeKey", dedupeKey);
        }
        log.info("Email {} queued for user {}", type, userId);
        return repository.save(new Notification(userId, type.name(), Notification.EMAIL,
                com.moneytracker.common.JsonText.write(json, payload)));
    }
}
