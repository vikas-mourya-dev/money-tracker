package db.migration;

import java.sql.PreparedStatement;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** System categories for transfers and for lending/borrowing, with the ids the phone derives. */
public class V9__Seed_transfer_and_debt_categories extends BaseJavaMigration {

    static final String[][] SEEDS = {
            {"TRANSFER", "Savings", "piggy-bank", "#2E7D32"},
            {"TRANSFER", "Investment", "chart-line", "#1565C0"},
            {"TRANSFER", "Credit card bill", "credit-card", "#6A1B9A"},
            {"TRANSFER", "Cash withdrawal", "wallet", "#EF6C00"},
            {"DEBT", "Friends", "users", "#00897B"},
            {"DEBT", "Family", "home-heart", "#D81B60"},
            {"DEBT", "Personal loan", "landmark", "#5D4037"},
    };

    @Override
    public void migrate(Context context) throws Exception {
        try (PreparedStatement ps = context.getConnection().prepareStatement(
                "INSERT INTO categories (id, user_id, name, type, icon, color) VALUES (?, NULL, ?, ?, ?, ?)")) {
            for (String[] s : SEEDS) {
                ps.setObject(1, V5__System_category_ids.systemId(s[0], s[1]));
                ps.setString(2, s[1]);
                ps.setString(3, s[0]);
                ps.setString(4, s[2]);
                ps.setString(5, s[3]);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
