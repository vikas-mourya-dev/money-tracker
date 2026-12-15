package com.moneytracker.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.moneytracker.account.AccountDtos.AccountView;
import com.moneytracker.account.AccountDtos.BalancePoint;
import com.moneytracker.account.AccountDtos.CreateAccountRequest;
import com.moneytracker.account.AccountDtos.UpdateAccountRequest;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final BalanceService balances;
    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;

    public AccountService(AccountRepository accounts, BalanceService balances, JdbcTemplate jdbc,
            EntityManager entityManager) {
        this.accounts = accounts;
        this.balances = balances;
        this.jdbc = jdbc;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<AccountView> list(UUID userId, boolean includeArchived) {
        return accounts.findAllOwned(userId, includeArchived).stream().map(AccountView::of).toList();
    }

    @Transactional(readOnly = true)
    public AccountView get(UUID userId, UUID id) {
        return AccountView.of(owned(userId, id));
    }

    @Transactional
    public AccountView create(UUID userId, CreateAccountRequest req) {
        if (req.id() != null) {
            var existing = accounts.findById(req.id());
            if (existing.isPresent()) {
                if (existing.get().getUserId().equals(userId)) {
                    return AccountView.of(existing.get()); // repeated offline create
                }
                throw ApiException.conflict("id-taken", "That id is already in use.");
            }
        }
        accounts.findOwnedByName(userId, req.name().trim()).ifPresent(a -> {
            throw ApiException.conflict("name-taken", "You already have an account named " + a.getName() + ".");
        });
        String currency = req.currency() != null ? req.currency() : baseCurrency(userId);
        BigDecimal opening = req.openingBalance() == null ? BigDecimal.ZERO : req.openingBalance();
        Account a = new Account(req.id(), userId, req.name().trim(), req.type(), currency, opening);
        a.setIcon(req.icon());
        a.setColor(req.color());
        return AccountView.of(accounts.saveAndFlush(a));
    }

    @Transactional
    public AccountView update(UUID userId, UUID id, UpdateAccountRequest req) {
        Account a = owned(userId, id);
        if (req.name() != null && !req.name().trim().equalsIgnoreCase(a.getName())) {
            accounts.findOwnedByName(userId, req.name().trim()).ifPresent(other -> {
                throw ApiException.conflict("name-taken", "You already have an account named " + other.getName() + ".");
            });
        }
        if (req.name() != null) {
            a.setName(req.name().trim());
        }
        if (req.type() != null) {
            a.setType(req.type());
        }
        if (req.icon() != null) {
            a.setIcon(req.icon());
        }
        if (req.color() != null) {
            a.setColor(req.color());
        }
        if (req.archived() != null) {
            a.setArchived(req.archived());
        }
        accounts.flush();
        if (req.openingBalance() != null && req.openingBalance().compareTo(a.getOpeningBalance()) != 0) {
            BigDecimal delta = req.openingBalance().subtract(a.getOpeningBalance());
            a.setOpeningBalance(req.openingBalance());
            accounts.flush();
            balances.add(a.getId(), delta);
        }
        return AccountView.of(reload(a));
    }

    /** Deletes an unused account; an account with transactions is archived instead so history stays intact. */
    @Transactional
    public boolean delete(UUID userId, UUID id) {
        Account a = owned(userId, id);
        Integer used = jdbc.queryForObject("""
                SELECT count(*) FROM transactions WHERE deleted_at IS NULL
                AND (source_account_id = ? OR destination_account_id = ?)
                """, Integer.class, id, id);
        if (used != null && used > 0) {
            a.setArchived(true);
            return false;
        }
        a.markDeleted(Instant.now());
        jdbc.update("""
                UPDATE user_preferences SET
                  default_source_account_id = NULLIF(default_source_account_id, ?),
                  default_destination_account_id = NULLIF(default_destination_account_id, ?)
                WHERE user_id = ?
                """, id, id, userId);
        return true;
    }

    /** End-of-day balance for each day with activity between from and to, in the user's timezone. */
    @Transactional(readOnly = true)
    public List<BalancePoint> balanceHistory(UUID userId, UUID id, LocalDate from, LocalDate to) {
        Account a = owned(userId, id);
        ZoneId zone = ZoneId.of(jdbc.queryForObject("SELECT timezone FROM users WHERE id = ?", String.class, userId));
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        String signed = "CASE WHEN destination_account_id = ? THEN amount ELSE -amount END";
        BigDecimal before = jdbc.queryForObject("SELECT COALESCE(SUM(" + signed + "), 0) FROM transactions"
                + " WHERE deleted_at IS NULL AND (source_account_id = ? OR destination_account_id = ?) AND occurred_at < ?",
                BigDecimal.class, id, id, id, java.sql.Timestamp.from(start));
        Map<LocalDate, BigDecimal> perDay = new TreeMap<>();
        jdbc.query("SELECT (occurred_at AT TIME ZONE ?)::date AS d, SUM(" + signed + ") AS s FROM transactions"
                        + " WHERE deleted_at IS NULL AND (source_account_id = ? OR destination_account_id = ?)"
                        + " AND occurred_at >= ? AND occurred_at < ? GROUP BY d ORDER BY d",
                rs -> {
                    perDay.put(rs.getDate("d").toLocalDate(), rs.getBigDecimal("s"));
                }, zone.getId(), id, id, id, java.sql.Timestamp.from(start), java.sql.Timestamp.from(end));
        BigDecimal running = a.getOpeningBalance().add(before);
        List<BalancePoint> out = new ArrayList<>();
        out.add(new BalancePoint(from, running));
        for (var e : perDay.entrySet()) {
            running = running.add(e.getValue());
            out.add(new BalancePoint(e.getKey(), running));
        }
        return out;
    }

    /** Loads an account the user owns, or 404. */
    public Account owned(UUID userId, UUID id) {
        return accounts.findOwned(id, userId).orElseThrow(() -> new NotFoundException("Account", id));
    }

    /** Loads an account the user owns that can take new transactions. */
    public Account usable(UUID userId, UUID id, String role) {
        Account a = owned(userId, id);
        if (!a.isUsable()) {
            throw ApiException.badRequest("account-archived", "The " + role + " account " + a.getName() + " is archived.");
        }
        return a;
    }

    private Account reload(Account a) {
        accounts.flush();
        entityManager.refresh(a); // balances are moved in SQL, so read the current value back
        return a;
    }

    private String baseCurrency(UUID userId) {
        return jdbc.queryForObject("SELECT base_currency FROM users WHERE id = ?", String.class, userId);
    }
}
