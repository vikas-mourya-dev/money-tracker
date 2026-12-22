package com.moneytracker.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stores tickets and emails every admin through the outbox. */
@Service
public class SupportService {

    private static final Logger log = LoggerFactory.getLogger(SupportService.class);

    static final int MAX_PER_HOUR = 10;

    private final NamedParameterJdbcTemplate jdbc;
    private final NotificationService notifications;

    SupportService(NamedParameterJdbcTemplate jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    public enum Kind { QUESTION, BUG, FEATURE }

    public enum Status { OPEN, CLOSED }

    public record TicketRequest(
            @NotNull Kind kind,
            @NotBlank @Size(max = 120) String subject,
            @NotBlank @Size(max = 4000) String message,
            @Size(max = 40) String appVersion,
            @Size(max = 120) String device,
            @Size(max = 20_480) String logs) {
    }

    public record Created(UUID id, Instant createdAt) {
    }

    /** {@code logs} is only filled in for the admin view of one ticket. */
    public record TicketView(UUID id, UUID userId, String userEmail, Kind kind, String subject, String message,
            String appVersion, String device, boolean hasLogs, String logs, Status status, Instant createdAt,
            Instant updatedAt) {
    }

    @Transactional
    public Created create(UUID userId, TicketRequest req) {
        Integer recent = jdbc.queryForObject("""
                SELECT count(*) FROM support_tickets WHERE user_id = :user AND created_at > now() - interval '1 hour'
                """, Map.of("user", userId), Integer.class);
        if (recent != null && recent >= MAX_PER_HOUR) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too-many-tickets",
                    "You have sent " + MAX_PER_HOUR + " messages in the last hour. Please try again later.");
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("user", userId).addValue("kind", req.kind().name())
                .addValue("subject", req.subject().trim()).addValue("message", req.message().trim())
                .addValue("appVersion", blank(req.appVersion())).addValue("device", blank(req.device()))
                .addValue("logs", blank(req.logs()));
        Map<String, Object> row = jdbc.queryForMap("""
                INSERT INTO support_tickets (user_id, kind, subject, message, app_version, device, logs)
                VALUES (:user, :kind, :subject, :message, :appVersion, :device, :logs)
                RETURNING id, created_at""", p);
        UUID id = (UUID) row.get("id");
        Instant createdAt = ((java.sql.Timestamp) row.get("created_at")).toInstant();
        log.info("Support ticket {} ({}) from user {}, app {}, device {}", id, req.kind(), userId, req.appVersion(),
                req.device());
        emailAdmins(userId, id, req);
        return new Created(id, createdAt);
    }

    private void emailAdmins(UUID userId, UUID ticketId, TicketRequest req) {
        Map<String, Object> from = jdbc.queryForMap("SELECT email, full_name FROM users WHERE id = :id",
                Map.of("id", userId));
        List<Map<String, Object>> admins = jdbc.queryForList("""
                SELECT u.id, u.email FROM users u JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id
                WHERE r.name = 'ADMIN' AND u.deleted_at IS NULL AND u.status = 'ACTIVE'""", Map.of());
        for (Map<String, Object> admin : admins) {
            Map<String, Object> vars = new LinkedHashMap<>();
            vars.put("subject", "[" + req.kind() + "] " + req.subject().trim());
            vars.put("kind", req.kind().name());
            vars.put("ticketId", ticketId.toString());
            vars.put("fromName", from.get("full_name"));
            vars.put("fromEmail", from.get("email"));
            vars.put("device", req.device() == null ? "unknown device" : req.device());
            vars.put("appVersion", req.appVersion() == null ? "unknown" : req.appVersion());
            vars.put("message", req.message().trim());
            vars.put("hasLogs", req.logs() != null && !req.logs().isBlank());
            notifications.queueEmail((UUID) admin.get("id"), (String) admin.get("email"), EmailType.SUPPORT_TICKET,
                    vars);
        }
    }

    @Transactional(readOnly = true)
    public List<TicketView> mine(UUID userId) {
        return jdbc.query(SELECT + " WHERE t.user_id = :user ORDER BY t.created_at DESC LIMIT 100",
                Map.of("user", userId), (rs, i) -> view(rs, false));
    }

    @Transactional(readOnly = true)
    public List<TicketView> list(Status status, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("status", status == null ? null : status.name())
                .addValue("limit", size).addValue("offset", (long) page * size);
        return jdbc.query(SELECT + """
                 WHERE (CAST(:status AS varchar) IS NULL OR t.status = :status)
                ORDER BY t.created_at DESC LIMIT :limit OFFSET :offset""", p, (rs, i) -> view(rs, false));
    }

    @Transactional(readOnly = true)
    public TicketView get(UUID id) {
        return jdbc.query(SELECT + " WHERE t.id = :id", Map.of("id", id), (rs, i) -> view(rs, true)).stream()
                .findFirst().orElseThrow(() -> new NotFoundException("Ticket", id));
    }

    @Transactional
    public TicketView setStatus(UUID id, Status status) {
        int n = jdbc.update("UPDATE support_tickets SET status = :status, updated_at = now() WHERE id = :id",
                Map.of("status", status.name(), "id", id));
        if (n == 0) {
            throw new NotFoundException("Ticket", id);
        }
        return get(id);
    }

    private static final String SELECT = """
            SELECT t.id, t.user_id, u.email, t.kind, t.subject, t.message, t.app_version, t.device,
                   t.logs IS NOT NULL AS has_logs, t.logs, t.status, t.created_at, t.updated_at
            FROM support_tickets t JOIN users u ON u.id = t.user_id""";

    private static TicketView view(ResultSet rs, boolean withLogs) throws SQLException {
        return new TicketView(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("email"), Kind.valueOf(rs.getString("kind")), rs.getString("subject"),
                rs.getString("message"), rs.getString("app_version"), rs.getString("device"),
                rs.getBoolean("has_logs"), withLogs ? rs.getString("logs") : null,
                Status.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
