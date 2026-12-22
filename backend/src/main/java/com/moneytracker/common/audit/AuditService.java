package com.moneytracker.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Map;
import java.util.UUID;

import javax.persistence.EntityManager;
import javax.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Writes security and admin events to the audit_log table. */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final EntityManager entityManager;

    public AuditService(JdbcTemplate jdbc, ObjectMapper json, EntityManager entityManager) {
        this.jdbc = jdbc;
        this.json = json;
        this.entityManager = entityManager;
    }

    public void record(UUID actorId, String action, String entity, Object entityId, Map<String, ?> details) {
        log.info("Audit {}: {} {} by {}{}", action, entity, entityId, actorId,
                details == null || details.isEmpty() ? "" : " " + details);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            entityManager.flush(); // the row may point at a user that is not written yet
        }
        jdbc.update("""
                INSERT INTO audit_log (actor_id, action, entity, entity_id, details, ip)
                VALUES (?, ?, ?, ?, ?::jsonb, ?)
                """, actorId, action, entity, entityId == null ? null : entityId.toString(),
                details == null ? null : com.moneytracker.common.JsonText.write(json, details), clientIp());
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
