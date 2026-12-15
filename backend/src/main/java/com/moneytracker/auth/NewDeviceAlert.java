package com.moneytracker.auth;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import com.moneytracker.user.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Tells a user when their account signs in on a device name it has not seen before. Runs before the new refresh
 * token is saved. Skipped for a first-ever sign-in, when the app sends no device name, or when the user turned it off.
 */
@Component
class NewDeviceAlert {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm z");

    private final JdbcTemplate jdbc;
    private final NotificationService notifications;

    NewDeviceAlert(JdbcTemplate jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    void check(User user, String deviceName, String method) {
        if (deviceName == null || deviceName.isBlank()) {
            return;
        }
        UUID id = user.getId();
        Map<String, Object> seen = jdbc.queryForMap("""
                SELECT COUNT(*) AS logins,
                       COUNT(*) FILTER (WHERE lower(device_name) = lower(?)) AS same
                FROM refresh_tokens WHERE user_id = ?
                """, deviceName.trim(), id);
        if (((Number) seen.get("logins")).longValue() == 0 || ((Number) seen.get("same")).longValue() > 0) {
            return;
        }
        Boolean wanted = jdbc.query("SELECT notify_new_device_login FROM user_preferences WHERE user_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.TRUE, id);
        if (!Boolean.TRUE.equals(wanted)) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("device", deviceName.trim());
        data.put("method", method);
        notifications.addInApp(id, EmailType.NEW_DEVICE_LOGIN.name(), data);
        if (user.isEmailVerified()) {
            Map<String, Object> vars = new LinkedHashMap<>(data);
            vars.put("name", user.getFullName());
            vars.put("time", TIME.format(Instant.now().atZone(ZoneId.of(user.getTimezone()))));
            notifications.queueEmail(id, user.getEmail(), EmailType.NEW_DEVICE_LOGIN, vars);
        }
    }
}
