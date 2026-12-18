package com.moneytracker.privacy;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.common.audit.AuditService;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.storage.FileStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Export and erasure of one user's data. The export leaves out secrets (password and token hashes). Deleting removes
 * the user row, which cascades to every table that holds their data, and their uploaded files; the audit log keeps
 * a row that the account was deleted, with no personal details.
 */
@Service
public class PrivacyService {

    public static final String CONFIRM_WORD = "DELETE";
    private static final Logger log = LoggerFactory.getLogger(PrivacyService.class);

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final FileStorage files;
    private final AuditService audit;

    PrivacyService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, FileStorage files, AuditService audit) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.files = files;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> export(UUID userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", Instant.now().toString());
        out.put("format", "money-tracker-export/1");
        out.put("profile", jdbc.queryForMap("""
                SELECT id, email, full_name, email_verified, status, base_currency, timezone,
                       created_at, updated_at, last_login_at
                FROM users WHERE id = ?""", userId));
        out.put("roles", jdbc.queryForList("""
                SELECT r.name FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = ?
                ORDER BY r.name""", String.class, userId));
        out.put("linkedSignIns", jdbc.queryForList(
                "SELECT provider, email, created_at FROM user_identities WHERE user_id = ?", userId));
        out.put("devices", jdbc.queryForList("""
                SELECT device_name, MIN(created_at) AS first_seen, MAX(created_at) AS last_seen
                FROM refresh_tokens WHERE user_id = ? GROUP BY device_name ORDER BY last_seen DESC""", userId));
        out.put("preferences", jdbc.queryForList("SELECT * FROM user_preferences WHERE user_id = ?", userId)
                .stream().findFirst().orElse(Map.of()));
        out.put("accounts", rows("SELECT * FROM accounts WHERE user_id = ? ORDER BY created_at", userId));
        out.put("categories", rows("SELECT * FROM categories WHERE user_id = ? ORDER BY created_at", userId));
        out.put("transactions", rows("""
                SELECT t.*, COALESCE(array_to_string(ARRAY(
                         SELECT g.name FROM transaction_tags tt JOIN tags g ON g.id = tt.tag_id
                         WHERE tt.transaction_id = t.id ORDER BY g.name), '|'), '') AS tags
                FROM transactions t WHERE t.user_id = ? ORDER BY t.occurred_at""", userId));
        out.put("attachments", rows("""
                SELECT a.id, a.transaction_id, a.file_name, a.content_type, a.size_bytes, a.created_at
                FROM attachments a JOIN transactions t ON t.id = a.transaction_id
                WHERE t.user_id = ? ORDER BY a.created_at""", userId));
        out.put("debts", rows("SELECT * FROM debts WHERE user_id = ? ORDER BY occurred_at", userId));
        out.put("categoryPrefs", rows("SELECT * FROM category_prefs WHERE user_id = ? ORDER BY category_id", userId));
        out.put("budgets", rows("SELECT * FROM budgets WHERE user_id = ? ORDER BY created_at", userId));
        out.put("recurringRules", rows("SELECT * FROM recurring_rules WHERE user_id = ? ORDER BY created_at", userId));
        out.put("savingsGoals", rows("SELECT * FROM savings_goals WHERE user_id = ? ORDER BY created_at", userId));
        out.put("notifications", rows("""
                SELECT id, type, channel, status, payload::text AS payload, created_at, sent_at, read_at
                FROM notifications WHERE user_id = ? AND channel = 'IN_APP' ORDER BY created_at""", userId));
        out.put("supportTickets", rows("""
                SELECT id, kind, subject, message, app_version, device, status, created_at FROM support_tickets
                WHERE user_id = ? ORDER BY created_at""", userId));
        out.put("activity", rows("""
                SELECT action, entity, entity_id, created_at FROM audit_log WHERE actor_id = ?
                ORDER BY created_at""", userId));
        return out;
    }

    private List<Map<String, Object>> rows(String sql, UUID userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, userId);
        rows.forEach(r -> {
            r.remove("user_id");
            r.remove("sync_xid");
            r.remove("sync_seq");
        });
        return rows;
    }

    /**
     * Deletes the account for good. Accounts with a password must give it; Google-only accounts type the word DELETE.
     */
    @Transactional
    public void delete(UUID userId, String password, String confirm) {
        String hash = jdbc.query("SELECT password_hash FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if (hash != null) {
            if (password == null || !passwordEncoder.matches(password, hash)) {
                throw ApiException.forbidden("password-required", "Enter your current password to delete the account.");
            }
        } else if (!CONFIRM_WORD.equals(confirm)) {
            throw ApiException.badRequest("confirmation-required",
                    "Type " + CONFIRM_WORD + " in the confirm field to delete the account.");
        }
        List<String> keys = jdbc.queryForList("""
                SELECT a.file_key FROM attachments a JOIN transactions t ON t.id = a.transaction_id
                WHERE t.user_id = ?""", String.class, userId);
        Integer txCount = jdbc.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class,
                userId);
        audit.record(userId, "ACCOUNT_DELETED", "user", userId, Map.of("transactions", txCount, "files", keys.size()));
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
        jdbc.update("DELETE FROM category_tombstones WHERE user_id = ?", userId);
        // Files go only once the rows are gone for good; a failed delete leaves a stray file, never a broken row.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (String key : keys) {
                    try {
                        files.delete(key);
                    } catch (IOException | RuntimeException e) {
                        log.warn("Could not delete file {} of a deleted account: {}", key, e.getMessage());
                    }
                }
            }
        });
    }
}
