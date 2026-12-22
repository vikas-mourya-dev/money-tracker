package com.moneytracker.debt;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.category.CategoryService;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Money lent to or borrowed from other people. A debt records who and how much; account balances only move through
 * transactions of type LEND (money leaves an account) and BORROW (money arrives) that point at the debt. For money
 * you lent, BORROW transactions are repayments; for money you borrowed, LEND transactions are.
 */
@Service
public class DebtService {

    private static final Logger log = LoggerFactory.getLogger(DebtService.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final CategoryService categories;

    DebtService(NamedParameterJdbcTemplate jdbc, CategoryService categories) {
        this.jdbc = jdbc;
        this.categories = categories;
    }

    public enum Direction { LENT, BORROWED }

    public record DebtRequest(
            UUID id,
            @NotBlank @Size(max = 100) String person,
            @NotNull Direction direction,
            @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount,
            @Pattern(regexp = "[A-Z]{3}") String currency,
            UUID categoryId,
            Instant occurredAt,
            LocalDate dueDate,
            @Size(max = 500) String note,
            Instant settledAt) {
    }

    /** {@code repaid} sums the repayments; {@code outstanding} is amount minus repaid, never below zero. */
    public record DebtView(UUID id, String person, Direction direction, BigDecimal amount, String currency,
            UUID categoryId, Instant occurredAt, LocalDate dueDate, String note, Instant settledAt, BigDecimal repaid,
            BigDecimal outstanding, Instant createdAt, Instant updatedAt) {
    }

    private static final String SELECT = """
            SELECT d.*,
                   COALESCE((SELECT SUM(t.amount) FROM transactions t
                             WHERE t.debt_id = d.id AND t.deleted_at IS NULL
                               AND t.type = CASE WHEN d.direction = 'LENT' THEN 'BORROW' ELSE 'LEND' END), 0) AS repaid
            FROM debts d
            """;

    @Transactional(readOnly = true)
    public List<DebtView> list(UUID userId, boolean includeSettled) {
        return jdbc.query(SELECT + """
                WHERE d.user_id = :user AND d.deleted_at IS NULL AND (:all OR d.settled_at IS NULL)
                ORDER BY d.occurred_at DESC, d.id""", Map.of("user", userId, "all", includeSettled), DebtService::view);
    }

    @Transactional(readOnly = true)
    public DebtView get(UUID userId, UUID id) {
        return jdbc.query(SELECT + " WHERE d.id = :id AND d.user_id = :user AND d.deleted_at IS NULL",
                Map.of("id", id, "user", userId), DebtService::view).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Debt", id));
    }

    /** Creates the debt, or returns the existing one if the client already sent this id. */
    @Transactional
    public DebtView create(UUID userId, DebtRequest req) {
        if (req.id() != null) {
            UUID owner = ownerOf(req.id());
            if (owner != null) {
                if (!owner.equals(userId)) {
                    throw ApiException.conflict("id-taken", "This id is already in use.");
                }
                return get(userId, req.id());
            }
        }
        checkCategory(userId, req.categoryId(), null);
        MapSqlParameterSource p = params(req)
                .addValue("id", req.id() != null ? req.id() : UUID.randomUUID())
                .addValue("user", userId)
                .addValue("currency", req.currency() != null ? req.currency() : jdbc.queryForObject(
                        "SELECT base_currency FROM users WHERE id = :user", Map.of("user", userId), String.class));
        UUID id = jdbc.queryForObject("""
                INSERT INTO debts (id, user_id, person, direction, amount, currency, category_id, occurred_at, due_date,
                                   note, settled_at)
                VALUES (:id, :user, :person, :direction, :amount, :currency, :category, :occurredAt, :dueDate, :note,
                        :settledAt)
                RETURNING id""", p, UUID.class);
        log.info("Debt {} ({}) created by user {}", id, req.direction(), userId);
        return get(userId, id);
    }

    @Transactional
    public DebtView update(UUID userId, UUID id, DebtRequest req) {
        DebtView current = get(userId, id);
        checkCategory(userId, req.categoryId(), current.categoryId());
        String currency = req.currency() != null ? req.currency() : current.currency();
        if (!currency.equals(current.currency()) && hasTransactions(id)) {
            throw ApiException.badRequest("currency-locked",
                    "The currency of a debt with transactions cannot change.");
        }
        jdbc.update("""
                UPDATE debts SET person = :person, direction = :direction, amount = :amount, currency = :currency,
                       category_id = :category, occurred_at = :occurredAt, due_date = :dueDate, note = :note,
                       settled_at = :settledAt, updated_at = now()
                WHERE id = :id AND user_id = :user""",
                params(req).addValue("id", id).addValue("user", userId).addValue("currency", currency)
                        .addValue("occurredAt", ts(req.occurredAt() != null ? req.occurredAt() : current.occurredAt())));
        return get(userId, id);
    }

    /** Soft-deletes a debt; refused while transactions still point at it. */
    @Transactional
    public void delete(UUID userId, UUID id) {
        get(userId, id);
        if (hasTransactions(id)) {
            throw ApiException.conflict("debt-in-use",
                    "Delete the lending and repayment transactions of this debt first.");
        }
        log.info("Debt {} deleted by user {}", id, userId);
        jdbc.update("UPDATE debts SET deleted_at = now(), updated_at = now() WHERE id = :id AND user_id = :user",
                Map.of("id", id, "user", userId));
    }

    /** The debt a LEND or BORROW transaction may point at: the user's own and not deleted. Returns its currency. */
    @Transactional(readOnly = true)
    public String usableCurrency(UUID userId, UUID id) {
        List<String> found = jdbc.queryForList(
                "SELECT currency FROM debts WHERE id = :id AND user_id = :user AND deleted_at IS NULL",
                Map.of("id", id, "user", userId), String.class);
        if (found.isEmpty()) {
            throw new NotFoundException("Debt", id);
        }
        return found.get(0);
    }

    /** The debt's category, if any, for transactions that name none. */
    @Transactional(readOnly = true)
    public UUID categoryOf(UUID id) {
        return jdbc.queryForList("SELECT category_id FROM debts WHERE id = :id", Map.of("id", id), UUID.class)
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    UUID ownerOf(UUID id) {
        return jdbc.queryForList("SELECT user_id FROM debts WHERE id = :id", Map.of("id", id), UUID.class)
                .stream().findFirst().orElse(null);
    }

    private boolean hasTransactions(UUID id) {
        Boolean any = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM transactions WHERE debt_id = :id AND deleted_at IS NULL)",
                Map.of("id", id), Boolean.class);
        return Boolean.TRUE.equals(any);
    }

    private void checkCategory(UUID userId, UUID category, UUID current) {
        if (category != null && !category.equals(current)) {
            categories.usable(userId, category, CategoryType.DEBT);
        }
    }

    private static MapSqlParameterSource params(DebtRequest req) {
        String note = req.note() == null || req.note().isBlank() ? null : req.note().trim();
        return new MapSqlParameterSource()
                .addValue("person", req.person().trim())
                .addValue("direction", req.direction().name())
                .addValue("amount", req.amount())
                .addValue("category", req.categoryId())
                .addValue("occurredAt", ts(req.occurredAt() != null ? req.occurredAt() : Instant.now()))
                .addValue("dueDate", req.dueDate())
                .addValue("note", note)
                .addValue("settledAt", ts(req.settledAt()));
    }

    private static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }

    private static DebtView view(ResultSet rs, int row) throws SQLException {
        BigDecimal amount = rs.getBigDecimal("amount");
        BigDecimal repaid = rs.getBigDecimal("repaid");
        BigDecimal left = amount.subtract(repaid);
        return new DebtView(rs.getObject("id", UUID.class), rs.getString("person"),
                Direction.valueOf(rs.getString("direction")), amount, rs.getString("currency").trim(),
                rs.getObject("category_id", UUID.class), instant(rs, "occurred_at"),
                rs.getObject("due_date", LocalDate.class), rs.getString("note"), instant(rs, "settled_at"), repaid,
                left.signum() < 0 ? BigDecimal.ZERO : left, instant(rs, "created_at"), instant(rs, "updated_at"));
    }
}
