package com.moneytracker.common.audit;

import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

/** Writes security and admin events to the audit_log table. */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final EntityManager entityManager;

    public AuditService(JdbcTemplate jdbc, JsonMapper json, EntityManager entityManager) {
        this.jdbc = jdbc;
        this.json = json;
        this.entityManager = entityManager;
    }

    public void record(UUID actorId, String action, String entity, Object entityId, Map<String, ?> details) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            entityManager.flush(); // the row may point at a user that is not written yet
        }
        jdbc.update("""
                INSERT INTO audit_log (actor_id, action, entity, entity_id, details, ip)
                VALUES (?, ?, ?, ?, ?::jsonb, ?)
                """, actorId, action, entity, entityId == null ? null : entityId.toString(),
                details == null ? null : json.writeValueAsString(details), clientIp());
    }

    private static String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            return forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : req.getRemoteAddr();
        }
        return null;
    }
}
