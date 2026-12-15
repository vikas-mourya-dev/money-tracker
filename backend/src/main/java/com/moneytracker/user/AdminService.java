package com.moneytracker.user;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import com.moneytracker.common.audit.AuditService;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.user.UserDtos.AdminUpdateUserRequest;
import com.moneytracker.user.UserDtos.AdminUserView;
import com.moneytracker.user.UserDtos.AuditEntry;
import com.moneytracker.user.UserDtos.PageResponse;
import com.moneytracker.user.UserDtos.RoleView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final AuditService audit;
    private final JdbcTemplate jdbc;

    public AdminService(UserRepository users, RoleRepository roles, AuditService audit, JdbcTemplate jdbc) {
        this.users = users;
        this.roles = roles;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserView> listUsers(String q, int page, int size) {
        Page<User> result = users.search(q == null || q.isBlank() ? null : q.trim(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResponse<>(result.map(AdminUserView::of).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public AdminUserView updateUser(UUID actorId, UUID userId, AdminUpdateUserRequest req) {
        User user = users.findActiveById(userId).orElseThrow(() -> new NotFoundException("User", userId));
        Map<String, Object> changes = new LinkedHashMap<>();
        boolean revokeTokens = false;

        if (req.status() != null && !req.status().equals(user.getStatus().name())) {
            if (userId.equals(actorId)) {
                throw ApiException.badRequest("cannot-change-self", "You cannot change your own status.");
            }
            user.setStatus(UserStatus.valueOf(req.status()));
            changes.put("status", req.status());
            revokeTokens = true;
        }
        if (req.roles() != null) {
            Set<String> wanted = new TreeSet<>(req.roles());
            wanted.add(Role.USER);
            List<Role> found = roles.findByNameIn(wanted);
            if (found.size() != wanted.size()) {
                throw ApiException.badRequest("unknown-role", "One or more roles do not exist.");
            }
            if (userId.equals(actorId) && !wanted.contains(Role.ADMIN)) {
                throw ApiException.badRequest("cannot-change-self", "You cannot remove your own ADMIN role.");
            }
            if (!wanted.equals(user.roleNames())) {
                user.getRoles().clear();
                user.getRoles().addAll(new HashSet<>(found));
                changes.put("roles", wanted);
                revokeTokens = true;
            }
        }
        if (Boolean.TRUE.equals(req.unlock())) {
            user.setLockedUntil(null);
            user.setFailedLogins(0);
            changes.put("unlocked", true);
        }
        if (revokeTokens) {
            user.bumpTokenVersion(); // new roles or status take effect on the next request
            jdbc.update("UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL",
                    java.sql.Timestamp.from(Instant.now()), userId);
        }
        if (!changes.isEmpty()) {
            audit.record(actorId, "ADMIN_UPDATE_USER", "user", userId, changes);
        }
        users.flush();
        return AdminUserView.of(user);
    }

    @Transactional(readOnly = true)
    public List<RoleView> listRoles() {
        return roles.findAll(Sort.by("name")).stream()
                .map(r -> new RoleView(r.getName(), r.getDescription(),
                        new TreeSet<>(r.getPermissions().stream().map(Permission::getName).toList())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntry> auditLog(UUID actorId, int page, int size) {
        String where = actorId == null ? "" : " WHERE actor_id = ?";
        Object[] args = actorId == null ? new Object[0] : new Object[] {actorId};
        Long total = jdbc.queryForObject("SELECT count(*) FROM audit_log" + where, Long.class, args);
        List<AuditEntry> items = jdbc.query("""
                SELECT id, actor_id, action, entity, entity_id, details::text AS details, ip, created_at
                FROM audit_log""" + where + " ORDER BY id DESC LIMIT " + size + " OFFSET " + ((long) page * size),
                (rs, i) -> new AuditEntry(rs.getLong("id"), rs.getObject("actor_id", UUID.class),
                        rs.getString("action"), rs.getString("entity"), rs.getString("entity_id"),
                        rs.getString("details"), rs.getString("ip"), rs.getTimestamp("created_at").toInstant()),
                args);
        long t = total == null ? 0 : total;
        return new PageResponse<>(items, page, size, t, (int) Math.ceil(t / (double) size));
    }
}
