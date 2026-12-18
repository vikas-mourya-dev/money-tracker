package com.moneytracker.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.budget.Budget;
import com.moneytracker.budget.BudgetDtos.BudgetStatus;
import com.moneytracker.budget.BudgetRepository;
import com.moneytracker.budget.BudgetService;
import com.moneytracker.category.Category;
import com.moneytracker.category.CategoryRepository;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.report.Report.Column;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only aggregations over transactions, always for one user, in the user's timezone and base currency.
 * Dates are inclusive: from 1 Dec to 31 Dec covers the whole of December.
 */
@Service
public class ReportService {

    private static final int MAX_DAYS = 3660;

    private final NamedParameterJdbcTemplate jdbc;
    private final CategoryRepository categories;
    private final BudgetRepository budgets;
    private final BudgetService budgetService;

    public ReportService(NamedParameterJdbcTemplate jdbc, CategoryRepository categories, BudgetRepository budgets,
            BudgetService budgetService) {
        this.jdbc = jdbc;
        this.categories = categories;
        this.budgets = budgets;
        this.budgetService = budgetService;
    }

    /** Parameters every report understands; unused ones are ignored. */
    public record Query(LocalDate from, LocalDate to, GroupBy groupBy, CategoryType categoryType, boolean rollup,
            int limit) {
    }

    @Transactional(readOnly = true)
    public Report run(UUID userId, ReportType type, Query q) {
        UserContext u = user(userId);
        LocalDate today = LocalDate.now(u.zone());
        LocalDate from = q.from() != null ? q.from() : today.withDayOfMonth(1);
        LocalDate to = q.to() != null ? q.to() : today;
        if (to.isBefore(from) || from.plusDays(MAX_DAYS).isBefore(to)) {
            throw ApiException.badRequest("invalid-range", "Use a range of up to ten years, with from before to.");
        }
        Query fixed = new Query(from, to, q.groupBy() == null ? GroupBy.MONTH : q.groupBy(),
                q.categoryType() == null ? CategoryType.EXPENSE : q.categoryType(), q.rollup(),
                q.limit() <= 0 ? 20 : Math.min(q.limit(), 200));
        return switch (type) {
            case SPENDING_BY_CATEGORY -> byCategory(userId, u, fixed);
            case INCOME_VS_EXPENSE -> incomeVsExpense(userId, u, fixed, false);
            case CASH_FLOW -> incomeVsExpense(userId, u, fixed, true);
            case ACCOUNT_BALANCES -> accountBalances(userId, u, fixed);
            case PAYEES -> payees(userId, u, fixed);
            case TAGS -> tags(userId, u, fixed);
            case BUDGET_PERFORMANCE -> budgetPerformance(userId, u, fixed);
        };
    }

    // ---------- reports ----------

    private Report byCategory(UUID userId, UserContext u, Query q) {
        Map<UUID, BigDecimal> sums = new HashMap<>();
        Map<UUID, Integer> counts = new HashMap<>();
        jdbc.query("""
                SELECT category_id, SUM(amount) AS total, COUNT(*) AS n FROM transactions
                WHERE user_id = :user AND deleted_at IS NULL AND type = :type AND currency = :currency
                  AND occurred_at >= :from AND occurred_at < :to
                GROUP BY category_id
                """, range(userId, u, q).addValue("type", q.categoryType().name()), rs -> {
            UUID id = rs.getObject("category_id", UUID.class);
            sums.merge(id, rs.getBigDecimal("total"), BigDecimal::add);
            counts.merge(id, rs.getInt("n"), Integer::sum);
        });
        Map<UUID, Category> all = new HashMap<>();
        categories.findVisible(userId, q.categoryType(), true).forEach(c -> all.put(c.getId(), c));

        Map<UUID, BigDecimal> grouped = new LinkedHashMap<>();
        Map<UUID, Integer> groupedCounts = new HashMap<>();
        sums.forEach((id, total) -> {
            UUID key = q.rollup() ? root(id, all) : id;
            grouped.merge(key, total, BigDecimal::add);
            groupedCounts.merge(key, counts.get(id), Integer::sum);
        });
        BigDecimal grand = grouped.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Map<String, Object>> rows = new ArrayList<>();
        grouped.entrySet().stream().sorted(Map.Entry.<UUID, BigDecimal>comparingByValue().reversed()).forEach(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryId", e.getKey());
            row.put("category", e.getKey() == null ? "Uncategorised"
                    : all.containsKey(e.getKey()) ? all.get(e.getKey()).getName() : "Unknown");
            row.put("count", groupedCounts.get(e.getKey()));
            row.put("total", e.getValue());
            row.put("share", percent(e.getValue(), grand));
            rows.add(row);
        });
        String label = q.categoryType() == CategoryType.EXPENSE ? "Spending" : "Income";
        return new Report(ReportType.SPENDING_BY_CATEGORY.slug(), label + " by category", q.from(), q.to(),
                u.currency(), List.of(Column.text("category", "Category"), Column.text("count", "Transactions"),
                        Column.money("total", "Total"), Column.text("share", "Share %")),
                rows, Map.of("category", "Total", "total", grand, "share", grand.signum() == 0 ? 0 : 100));
    }

    private Report incomeVsExpense(UUID userId, UserContext u, Query q, boolean cashFlow) {
        MapSqlParameterSource p = range(userId, u, q).addValue("tz", u.zone().getId());
        String unit = q.groupBy().sqlUnit();
        List<Map<String, Object>> rows = new ArrayList<>();
        BigDecimal[] totals = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        BigDecimal running = cashFlow ? balanceBefore(userId, u, q) : BigDecimal.ZERO;
        BigDecimal startBalance = running;
        List<Map<String, Object>> raw = jdbc.queryForList("""
                SELECT date_trunc('%s', occurred_at AT TIME ZONE :tz)::date AS period,
                       COALESCE(SUM(amount) FILTER (WHERE type = 'INCOME'), 0) AS income,
                       COALESCE(SUM(amount) FILTER (WHERE type = 'EXPENSE'), 0) AS expense,
                       COALESCE(SUM(CASE WHEN type = 'BORROW' THEN amount WHEN type = 'LEND' THEN -amount END), 0)
                           AS lending
                FROM transactions
                WHERE user_id = :user AND deleted_at IS NULL AND type IN (%s) AND currency = :currency
                  AND occurred_at >= :from AND occurred_at < :to
                  AND (source_account_id IS NOT NULL OR destination_account_id IS NOT NULL)
                GROUP BY period ORDER BY period
                """.formatted(unit, cashFlow ? "'INCOME', 'EXPENSE', 'LEND', 'BORROW'" : "'INCOME', 'EXPENSE'"), p);
        for (Map<String, Object> r : raw) {
            BigDecimal income = (BigDecimal) r.get("income");
            BigDecimal expense = (BigDecimal) r.get("expense");
            BigDecimal net = income.subtract(expense);
            // Money lent out or borrowed moves account balances without being income or expense.
            BigDecimal lending = (BigDecimal) r.get("lending");
            running = running.add(net).add(lending);
            totals[0] = totals[0].add(income);
            totals[1] = totals[1].add(expense);
            totals[2] = totals[2].add(lending);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("period", r.get("period").toString());
            row.put("income", income);
            row.put("expense", expense);
            row.put("net", net);
            row.put("savingsRate", income.signum() == 0 ? null : percent(net, income));
            if (cashFlow) {
                row.put("lending", lending);
                row.put("balance", running);
            }
            rows.add(row);
        }
        List<Column> cols = new ArrayList<>(List.of(Column.text("period", "Period"), Column.money("income", "Income"),
                Column.money("expense", "Expense"), Column.money("net", "Net"), Column.text("savingsRate", "Saved %")));
        Map<String, Object> total = new LinkedHashMap<>();
        total.put("period", "Total");
        total.put("income", totals[0]);
        total.put("expense", totals[1]);
        total.put("net", totals[0].subtract(totals[1]));
        total.put("savingsRate", totals[0].signum() == 0 ? null : percent(totals[0].subtract(totals[1]), totals[0]));
        if (cashFlow) {
            cols.add(Column.money("lending", "Lent (-) / borrowed (+)"));
            cols.add(Column.money("balance", "Balance at end"));
            total.put("lending", totals[2]);
            total.put("balance", running);
            total.put("openingBalance", startBalance);
        }
        ReportType type = cashFlow ? ReportType.CASH_FLOW : ReportType.INCOME_VS_EXPENSE;
        return new Report(type.slug(), cashFlow ? "Cash flow" : "Income versus expense", q.from(), q.to(),
                u.currency(), cols, rows, total);
    }

    private Report accountBalances(UUID userId, UserContext u, Query q) {
        MapSqlParameterSource p = range(userId, u, q);
        List<Map<String, Object>> raw = jdbc.queryForList("""
                SELECT a.id, a.name, a.type, a.archived, a.opening_balance,
                  COALESCE(SUM(CASE WHEN t.destination_account_id = a.id THEN t.amount ELSE -t.amount END)
                           FILTER (WHERE t.occurred_at < :from), 0) AS before,
                  COALESCE(SUM(t.amount) FILTER (WHERE t.destination_account_id = a.id
                           AND t.occurred_at >= :from AND t.occurred_at < :to), 0) AS inflow,
                  COALESCE(SUM(t.amount) FILTER (WHERE t.source_account_id = a.id
                           AND t.occurred_at >= :from AND t.occurred_at < :to), 0) AS outflow
                FROM accounts a
                LEFT JOIN transactions t ON t.deleted_at IS NULL AND t.occurred_at < :to
                  AND (t.source_account_id = a.id OR t.destination_account_id = a.id)
                WHERE a.user_id = :user AND a.deleted_at IS NULL AND a.currency = :currency
                GROUP BY a.id ORDER BY a.archived, a.name
                """, p);
        List<Map<String, Object>> rows = new ArrayList<>();
        BigDecimal[] t = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        for (Map<String, Object> r : raw) {
            BigDecimal start = ((BigDecimal) r.get("opening_balance")).add((BigDecimal) r.get("before"));
            BigDecimal in = (BigDecimal) r.get("inflow");
            BigDecimal out = (BigDecimal) r.get("outflow");
            BigDecimal end = start.add(in).subtract(out);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("accountId", r.get("id"));
            row.put("account", r.get("name"));
            row.put("type", r.get("type"));
            row.put("start", start);
            row.put("inflow", in);
            row.put("outflow", out);
            row.put("end", end);
            rows.add(row);
            t[0] = t[0].add(start);
            t[1] = t[1].add(in);
            t[2] = t[2].add(out);
            t[3] = t[3].add(end);
        }
        return new Report(ReportType.ACCOUNT_BALANCES.slug(), "Account balances", q.from(), q.to(), u.currency(),
                List.of(Column.text("account", "Account"), Column.text("type", "Type"), Column.money("start", "Start"),
                        Column.money("inflow", "In"), Column.money("outflow", "Out"), Column.money("end", "End")),
                rows, Map.of("account", "Total", "start", t[0], "inflow", t[1], "outflow", t[2], "end", t[3]));
    }

    private Report payees(UUID userId, UserContext u, Query q) {
        MapSqlParameterSource p = range(userId, u, q).addValue("limit", q.limit())
                .addValue("type", q.categoryType().name());
        List<Map<String, Object>> rows = new ArrayList<>();
        jdbc.query("""
                SELECT COALESCE(NULLIF(trim(payee), ''), '(no payee)') AS payee, SUM(amount) AS total, COUNT(*) AS n,
                       MAX(occurred_at) AS last_at
                FROM transactions
                WHERE user_id = :user AND deleted_at IS NULL AND type = :type AND currency = :currency
                  AND occurred_at >= :from AND occurred_at < :to
                GROUP BY 1 ORDER BY total DESC LIMIT :limit
                """, p, rs -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("payee", rs.getString("payee"));
            row.put("count", rs.getInt("n"));
            row.put("total", rs.getBigDecimal("total"));
            row.put("lastDate", rs.getTimestamp("last_at").toInstant().atZone(u.zone()).toLocalDate().toString());
            rows.add(row);
        });
        return new Report(ReportType.PAYEES.slug(), q.categoryType() == CategoryType.EXPENSE ? "Top payees" : "Top payers",
                q.from(), q.to(), u.currency(), List.of(Column.text("payee", "Payee"), Column.text("count", "Transactions"),
                        Column.money("total", "Total"), Column.text("lastDate", "Last")), rows, Map.of());
    }

    private Report tags(UUID userId, UserContext u, Query q) {
        List<Map<String, Object>> rows = new ArrayList<>();
        jdbc.query("""
                SELECT g.name, COUNT(*) AS n,
                       COALESCE(SUM(t.amount) FILTER (WHERE t.type = 'INCOME'), 0) AS income,
                       COALESCE(SUM(t.amount) FILTER (WHERE t.type = 'EXPENSE'), 0) AS expense
                FROM tags g JOIN transaction_tags tt ON tt.tag_id = g.id
                JOIN transactions t ON t.id = tt.transaction_id
                WHERE g.user_id = :user AND t.deleted_at IS NULL AND t.currency = :currency
                  AND t.occurred_at >= :from AND t.occurred_at < :to
                GROUP BY g.name ORDER BY expense DESC, g.name
                """, range(userId, u, q), rs -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tag", rs.getString("name"));
            row.put("count", rs.getInt("n"));
            row.put("income", rs.getBigDecimal("income"));
            row.put("expense", rs.getBigDecimal("expense"));
            rows.add(row);
        });
        return new Report(ReportType.TAGS.slug(), "Spending by tag", q.from(), q.to(), u.currency(),
                List.of(Column.text("tag", "Tag"), Column.text("count", "Transactions"),
                        Column.money("income", "Income"), Column.money("expense", "Expense")), rows, Map.of());
    }

    private Report budgetPerformance(UUID userId, UserContext u, Query q) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Budget b : budgets.findAllOwned(userId)) {
            LocalDate start = b.getPeriod().startOf(q.from());
            int guard = 0;
            while (!start.isAfter(q.to()) && guard++ < 400) {
                BudgetStatus s = budgetService.status(userId, b, start);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("budgetId", b.getId());
                row.put("budget", s.budget().categoryName());
                row.put("period", s.periodStart() + " to " + s.periodEnd());
                row.put("limit", b.getAmount());
                row.put("spent", s.spent());
                row.put("percentUsed", s.percentUsed());
                row.put("exceeded", s.exceeded());
                rows.add(row);
                start = b.getPeriod().endAfter(start);
            }
        }
        long over = rows.stream().filter(r -> Boolean.TRUE.equals(r.get("exceeded"))).count();
        return new Report(ReportType.BUDGET_PERFORMANCE.slug(), "Budget performance", q.from(), q.to(), u.currency(),
                List.of(Column.text("budget", "Budget"), Column.text("period", "Period"), Column.money("limit", "Limit"),
                        Column.money("spent", "Spent"), Column.text("percentUsed", "Used %")),
                rows, Map.of("budget", "Periods over budget", "period", over + " of " + rows.size()));
    }

    // ---------- helpers ----------

    public record UserContext(ZoneId zone, String currency) {
    }

    public UserContext user(UUID userId) {
        return jdbc.getJdbcTemplate().queryForObject("SELECT timezone, base_currency FROM users WHERE id = ?",
                (rs, i) -> new UserContext(ZoneId.of(rs.getString(1)), rs.getString(2)), userId);
    }

    private MapSqlParameterSource range(UUID userId, UserContext u, Query q) {
        return new MapSqlParameterSource()
                .addValue("user", userId)
                .addValue("currency", u.currency())
                .addValue("from", Timestamp.from(q.from().atStartOfDay(u.zone()).toInstant()))
                .addValue("to", Timestamp.from(q.to().plusDays(1).atStartOfDay(u.zone()).toInstant()));
    }

    /** Total of every account in the base currency at the start of the range. */
    private BigDecimal balanceBefore(UUID userId, UserContext u, Query q) {
        BigDecimal opening = jdbc.queryForObject("""
                SELECT COALESCE(SUM(opening_balance), 0) FROM accounts
                WHERE user_id = :user AND deleted_at IS NULL AND currency = :currency
                """, range(userId, u, q), BigDecimal.class);
        BigDecimal net = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN type IN ('INCOME', 'BORROW') THEN amount ELSE -amount END), 0)
                FROM transactions
                WHERE user_id = :user AND deleted_at IS NULL AND type IN ('INCOME', 'EXPENSE', 'LEND', 'BORROW')
                  AND currency = :currency AND occurred_at < :from
                  AND (source_account_id IS NOT NULL OR destination_account_id IS NOT NULL)
                """, range(userId, u, q), BigDecimal.class);
        return opening.add(net);
    }

    private static UUID root(UUID id, Map<UUID, Category> all) {
        UUID current = id;
        for (int i = 0; i < 20 && current != null && all.containsKey(current)
                && all.get(current).getParentId() != null; i++) {
            current = all.get(current).getParentId();
        }
        return current;
    }

    public static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        return whole.signum() == 0 ? BigDecimal.ZERO
                : part.multiply(BigDecimal.valueOf(100)).divide(whole, 1, RoundingMode.HALF_UP);
    }
}
