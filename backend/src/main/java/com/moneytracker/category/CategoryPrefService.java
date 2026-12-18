package com.moneytracker.category;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Per-user settings on any visible category, built-in or own: pinned for quick access (in order) or hidden. */
@Service
public class CategoryPrefService {

    private final NamedParameterJdbcTemplate jdbc;
    private final CategoryService categories;

    CategoryPrefService(NamedParameterJdbcTemplate jdbc, CategoryService categories) {
        this.jdbc = jdbc;
        this.categories = categories;
    }

    public record PrefRequest(boolean pinned, @Min(0) @Max(10_000) int pinOrder, boolean hidden) {
    }

    public record PrefView(UUID categoryId, boolean pinned, int pinOrder, boolean hidden, Instant updatedAt) {
    }

    @Transactional(readOnly = true)
    public List<PrefView> list(UUID userId) {
        return jdbc.query("""
                SELECT p.* FROM category_prefs p WHERE p.user_id = :user
                ORDER BY p.pinned DESC, p.pin_order, p.category_id""", Map.of("user", userId), CategoryPrefService::view);
    }

    @Transactional
    public PrefView set(UUID userId, UUID categoryId, PrefRequest req) {
        categories.visible(userId, categoryId);
        return jdbc.queryForObject("""
                INSERT INTO category_prefs (user_id, category_id, pinned, pin_order, hidden)
                VALUES (:user, :category, :pinned, :order, :hidden)
                ON CONFLICT (user_id, category_id)
                DO UPDATE SET pinned = EXCLUDED.pinned, pin_order = EXCLUDED.pin_order, hidden = EXCLUDED.hidden,
                              updated_at = now()
                RETURNING *""", new MapSqlParameterSource()
                .addValue("user", userId).addValue("category", categoryId).addValue("pinned", req.pinned())
                .addValue("order", req.pinOrder()).addValue("hidden", req.hidden()), CategoryPrefService::view);
    }

    static PrefView view(ResultSet rs, int row) throws SQLException {
        return new PrefView(rs.getObject("category_id", UUID.class), rs.getBoolean("pinned"), rs.getInt("pin_order"),
                rs.getBoolean("hidden"), rs.getTimestamp("updated_at").toInstant());
    }
}
