package com.moneytracker.budget;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import com.moneytracker.budget.BudgetDtos.BudgetRequest;
import com.moneytracker.budget.BudgetDtos.BudgetStatus;
import com.moneytracker.budget.BudgetDtos.BudgetView;
import com.moneytracker.category.Category;
import com.moneytracker.category.CategoryService;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    private final BudgetRepository budgets;
    private final CategoryService categories;
    private final NamedParameterJdbcTemplate jdbc;

    public BudgetService(BudgetRepository budgets, CategoryService categories, NamedParameterJdbcTemplate jdbc) {
        this.budgets = budgets;
        this.categories = categories;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<BudgetView> list(UUID userId) {
        return budgets.findAllOwned(userId).stream().map(b -> view(userId, b)).toList();
    }

    @Transactional
    public BudgetView create(UUID userId, BudgetRequest req) {
        if (req.id() != null && budgets.existsById(req.id())) {
            return budgets.findOwned(req.id(), userId).map(b -> view(userId, b))
                    .orElseThrow(() -> ApiException.conflict("id-taken", "That id is already in use."));
        }
        Budget b = new Budget(req.id(), userId);
        b.setCurrency(jdbc.getJdbcTemplate().queryForObject(
                "SELECT base_currency FROM users WHERE id = ?", String.class, userId));
        apply(userId, b, req);
        return view(userId, budgets.saveAndFlush(b));
    }

    @Transactional
    public BudgetView update(UUID userId, UUID id, BudgetRequest req) {
        Budget b = owned(userId, id);
        apply(userId, b, req);
        return view(userId, budgets.saveAndFlush(b));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        budgets.delete(owned(userId, id));
    }

    @Transactional(readOnly = true)
    public BudgetStatus status(UUID userId, UUID id, LocalDate date) {
        return status(userId, owned(userId, id), date);
    }

    @Transactional(readOnly = true)
    public List<BudgetStatus> statusAll(UUID userId, LocalDate date) {
        return budgets.findActive(userId).stream().map(b -> status(userId, b, date)).toList();
    }

    /** Spending against a budget in the period containing date (today in the user's timezone if null). */
    public BudgetStatus status(UUID userId, Budget b, LocalDate date) {
        ZoneId zone = zone(userId);
        LocalDate day = date != null ? date : LocalDate.now(zone);
        LocalDate start = b.getPeriod().startOf(day);
        LocalDate end = b.getPeriod().endAfter(start);
        BigDecimal spent = spent(userId, b, start.atStartOfDay(zone).toInstant(), end.atStartOfDay(zone).toInstant());
        int pct = spent.multiply(BigDecimal.valueOf(100)).divide(b.getAmount(), 0, RoundingMode.FLOOR).intValue();
        return new BudgetStatus(view(userId, b), start, end.minusDays(1), spent, b.getAmount().subtract(spent), pct,
                pct >= b.getAlertThresholdPct(), spent.compareTo(b.getAmount()) > 0);
    }

    /** Whether an expense in this category counts toward this budget. */
    public boolean covers(Budget b, UUID categoryId) {
        return b.getCategoryId() == null
                || (categoryId != null && categories.withDescendants(b.getCategoryId()).contains(categoryId));
    }

    ZoneId zone(UUID userId) {
        return ZoneId.of(jdbc.getJdbcTemplate().queryForObject("SELECT timezone FROM users WHERE id = ?",
                String.class, userId));
    }

    private BigDecimal spent(UUID userId, Budget b, java.time.Instant from, java.time.Instant to) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("user", userId)
                .addValue("from", Timestamp.from(from))
                .addValue("to", Timestamp.from(to))
                .addValue("currency", b.getCurrency());
        String categoryFilter = "";
        if (b.getCategoryId() != null) {
            categoryFilter = " AND category_id IN (:cats)";
            p.addValue("cats", categories.withDescendants(b.getCategoryId()));
        }
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM transactions
                WHERE user_id = :user AND deleted_at IS NULL AND type = 'EXPENSE' AND currency = :currency
                  AND occurred_at >= :from AND occurred_at < :to""" + categoryFilter, p, BigDecimal.class);
    }

    private void apply(UUID userId, Budget b, BudgetRequest req) {
        if (req.categoryId() != null) {
            Category c = categories.visible(userId, req.categoryId());
            if (c.getType() != CategoryType.EXPENSE) {
                throw ApiException.badRequest("category-type-mismatch", "Budgets are for expense categories.");
            }
        }
        b.setCategoryId(req.categoryId());
        b.setPeriod(req.period());
        b.setAmount(req.amount());
        if (req.alertThresholdPct() != null) {
            b.setAlertThresholdPct(req.alertThresholdPct());
        }
        if (req.active() != null) {
            b.setActive(req.active());
        }
    }

    private Budget owned(UUID userId, UUID id) {
        return budgets.findOwned(id, userId).orElseThrow(() -> new NotFoundException("Budget", id));
    }

    private BudgetView view(UUID userId, Budget b) {
        String name = b.getCategoryId() == null ? "All spending" : categories.visible(userId, b.getCategoryId()).getName();
        return new BudgetView(b.getId(), b.getCategoryId(), name, b.getPeriod(), b.getAmount(), b.getCurrency(),
                b.getAlertThresholdPct(), b.isActive());
    }
}
