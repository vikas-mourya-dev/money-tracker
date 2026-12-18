package com.moneytracker.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code app.mail}.
 *
 * @param from           sender address on every email
 * @param maxAttempts    send attempts before an email is marked FAILED
 * @param senderEnabled  run the scheduled outbox sender (turned off in tests)
 * @param appName        the app's name in email headers, footers and subjects
 */
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(String from, int maxAttempts, boolean senderEnabled, String appName) {

    public MailProperties {
        appName = appName == null || appName.isBlank() ? "Money Tracker" : appName.trim();
        from = from == null || from.isBlank() ? "Money Tracker <no-reply@moneytracker.local>" : from;
        maxAttempts = maxAttempts <= 0 ? 5 : maxAttempts;
    }
}
