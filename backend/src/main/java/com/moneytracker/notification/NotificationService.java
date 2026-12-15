package com.moneytracker.notification;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Queues notifications. Emails are written to the outbox in the caller's transaction and sent later by
 * {@link EmailOutboxSender}, so an API call never waits on the mail server and nothing is sent for a rolled-back
 * change.
 */
@Service
public class NotificationService {

    /** Template variables with this prefix hold secrets (links with tokens) and are removed once the email is sent. */
    public static final String SECRET_PREFIX = "secret_";

    private final NotificationRepository repository;
    private final JsonMapper json;

    public NotificationService(NotificationRepository repository, JsonMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Transactional
    public Notification queueEmail(UUID userId, String to, EmailType type, Map<String, Object> variables) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("to", to);
        payload.put("vars", variables);
        return repository.save(new Notification(userId, type.name(), Notification.EMAIL,
                json.writeValueAsString(payload)));
    }
}
