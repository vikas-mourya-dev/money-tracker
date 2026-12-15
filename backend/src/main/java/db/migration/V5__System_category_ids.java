package db.migration;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Gives every system category the id the Android app derives on its own:
 * {@code UUID.nameUUIDFromBytes("system-category:" + TYPE + ":" + lowercase name)}. Rows that point at the old
 * ids are moved over first, so nothing is lost.
 */
public class V5__System_category_ids extends BaseJavaMigration {

    /** The id a system category has on every phone and on the server. */
    public static UUID systemId(String type, String name) {
        return UUID.nameUUIDFromBytes(("system-category:" + type + ":" + name.toLowerCase(Locale.ROOT))
                .getBytes(StandardCharsets.UTF_8));
    }

    private record Row(UUID id, String type, String name) {
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection c = context.getConnection();
        List<Row> rows = new ArrayList<>();
        try (Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT id, type, name FROM categories WHERE user_id IS NULL")) {
            while (rs.next()) {
                rows.add(new Row(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)));
            }
        }
        for (Row r : rows) {
            UUID target = systemId(r.type(), r.name());
            if (target.equals(r.id())) {
                continue;
            }
            update(c, "UPDATE categories SET name = name || ' #moving' WHERE id = ?", r.id());
            try (PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO categories (id, user_id, parent_id, name, type, icon, color, archived, created_at, updated_at)
                    SELECT ?, NULL, parent_id, ?, type, icon, color, archived, created_at, updated_at
                    FROM categories WHERE id = ?""")) {
                ps.setObject(1, target);
                ps.setString(2, r.name());
                ps.setObject(3, r.id());
                ps.executeUpdate();
            }
            for (String sql : new String[] {
                    "UPDATE categories SET parent_id = ? WHERE parent_id = ?",
                    "UPDATE transactions SET category_id = ? WHERE category_id = ?",
                    "UPDATE budgets SET category_id = ? WHERE category_id = ?",
                    "UPDATE recurring_rules SET category_id = ? WHERE category_id = ?",
                    "UPDATE user_preferences SET default_expense_category_id = ? WHERE default_expense_category_id = ?",
                    "UPDATE user_preferences SET default_income_category_id = ? WHERE default_income_category_id = ?"}) {
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setObject(1, target);
                    ps.setObject(2, r.id());
                    ps.executeUpdate();
                }
            }
            update(c, "DELETE FROM categories WHERE id = ?", r.id());
        }
    }

    private static void update(Connection c, String sql, UUID id) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, id);
            ps.executeUpdate();
        }
    }
}
