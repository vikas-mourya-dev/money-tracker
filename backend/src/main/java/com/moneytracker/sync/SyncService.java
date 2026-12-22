package com.moneytracker.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import com.moneytracker.account.AccountDtos.CreateAccountRequest;
import com.moneytracker.account.AccountDtos.UpdateAccountRequest;
import com.moneytracker.account.AccountService;
import com.moneytracker.account.AccountType;
import com.moneytracker.category.CategoryDtos.CreateCategoryRequest;
import com.moneytracker.category.CategoryDtos.UpdateCategoryRequest;
import com.moneytracker.category.CategoryService;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.BusinessRuleException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.sync.SyncDtos.AccountItem;
import com.moneytracker.category.CategoryPrefService;
import com.moneytracker.debt.DebtService;
import com.moneytracker.debt.DebtService.DebtRequest;
import com.moneytracker.debt.DebtService.Direction;
import com.moneytracker.sync.SyncDtos.CategoryItem;
import com.moneytracker.sync.SyncDtos.CategoryPrefItem;
import com.moneytracker.sync.SyncDtos.DebtItem;
import com.moneytracker.sync.SyncDtos.ItemResult;
import com.moneytracker.sync.SyncDtos.PullResponse;
import com.moneytracker.sync.SyncDtos.PushRequest;
import com.moneytracker.sync.SyncDtos.PushResponse;
import com.moneytracker.sync.SyncDtos.Status;
import com.moneytracker.sync.SyncDtos.TransactionItem;
import com.moneytracker.transaction.QuietMode;
import com.moneytracker.transaction.TransactionDtos.TransactionRequest;
import com.moneytracker.transaction.TransactionService;
import com.moneytracker.transaction.TransactionType;
import javax.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Applies pushed changes through the same services as the REST API (so balances, rules and alerts behave the same),
 * each item in its own database transaction: one bad item never blocks the rest.
 *
 * <p>Conflicts: a change applies when the app's version equals the server's. If not, it still counts as applied when
 * the app's row already equals the server's (a retried push); otherwise the answer is CONFLICT with the server's row.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    static final int MAX_PULL = 1000;

    private final AccountService accounts;
    private final CategoryService categories;
    private final TransactionService transactions;
    private final DebtService debts;
    private final CategoryPrefService prefs;
    private final NamedParameterJdbcTemplate jdbc;
    private final EntityManager em;
    private final TransactionTemplate perItem;

    SyncService(AccountService accounts, CategoryService categories, TransactionService transactions,
            DebtService debts, CategoryPrefService prefs, NamedParameterJdbcTemplate jdbc, EntityManager em,
            PlatformTransactionManager txManager) {
        this.debts = debts;
        this.prefs = prefs;
        this.accounts = accounts;
        this.categories = categories;
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.em = em;
        this.perItem = new TransactionTemplate(txManager);
        this.perItem.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---------- push and import ----------

    public PushResponse push(UUID userId, PushRequest req) {
        return apply(userId, req, false);
    }

    public PushResponse importGuest(UUID userId, PushRequest req) {
        return QuietMode.run(() -> apply(userId, req, true));
    }

    private PushResponse apply(UUID userId, PushRequest req, boolean importing) {
        List<AccountItem> acc = req.accountsOrEmpty();
        List<CategoryItem> cat = req.categoriesOrEmpty();
        List<TransactionItem> tx = req.transactionsOrEmpty();
        List<ItemResult<AccountItem>> accRes = new ArrayList<>(nulls(acc.size()));
        List<ItemResult<CategoryItem>> catRes = new ArrayList<>(nulls(cat.size()));
        List<ItemResult<TransactionItem>> txRes = new ArrayList<>(nulls(tx.size()));
        List<DebtItem> dbt = req.debtsOrEmpty();
        List<CategoryPrefItem> prf = req.categoryPrefsOrEmpty();
        List<ItemResult<DebtItem>> dbtRes = new ArrayList<>(nulls(dbt.size()));
        List<ItemResult<CategoryPrefItem>> prfRes = new ArrayList<>(nulls(prf.size()));

        // Creates and edits first, parents before children; then debts, transactions and category settings;
        // deletes last.
        for (int i = 0; i < acc.size(); i++) {
            if (acc.get(i).deletedAt() == null) {
                accRes.set(i, account(userId, acc.get(i), importing));
            }
        }
        for (int i : parentsFirst(cat)) {
            catRes.set(i, category(userId, cat.get(i), importing));
        }
        for (int i = 0; i < dbt.size(); i++) {
            if (dbt.get(i).deletedAt() == null) {
                dbtRes.set(i, debt(userId, dbt.get(i), importing));
            }
        }
        for (int i = 0; i < tx.size(); i++) {
            txRes.set(i, transaction(userId, tx.get(i), importing));
        }
        for (int i = 0; i < prf.size(); i++) {
            prfRes.set(i, categoryPref(userId, prf.get(i), importing));
        }
        for (int i = 0; i < dbt.size(); i++) {
            if (dbt.get(i).deletedAt() != null) {
                dbtRes.set(i, debt(userId, dbt.get(i), importing));
            }
        }
        List<Integer> catDeletes = new ArrayList<>();
        for (int i = 0; i < cat.size(); i++) {
            if (cat.get(i).deletedAt() != null) {
                catDeletes.add(0, i);
            }
        }
        for (int i : catDeletes) {
            catRes.set(i, category(userId, cat.get(i), importing));
        }
        for (int i = 0; i < acc.size(); i++) {
            if (acc.get(i).deletedAt() != null) {
                accRes.set(i, account(userId, acc.get(i), importing));
            }
        }
        PushResponse response = new PushResponse(accRes, catRes, txRes, dbtRes, prfRes);
        logPush(userId, importing, response);
        return response;
    }

    /** One summary line per push or import, plus a line for each item that did not apply. */
    private static void logPush(UUID userId, boolean importing, PushResponse r) {
        Map<String, Integer> counts = new java.util.TreeMap<>();
        List<List<? extends ItemResult<?>>> all = List.of(r.accounts(), r.categories(), r.transactions(), r.debts(),
                r.categoryPrefs());
        String[] names = {"account", "category", "transaction", "debt", "categoryPref"};
        for (int k = 0; k < all.size(); k++) {
            for (ItemResult<?> res : all.get(k)) {
                if (res == null) {
                    continue;
                }
                counts.merge(res.status().name(), 1, Integer::sum);
                if (res.status() == Status.REJECTED || res.status() == Status.CONFLICT) {
                    log.warn("Sync {} {} {}: {} {}", names[k], res.id(), res.status(), res.code(),
                            res.message() == null ? "" : res.message());
                }
            }
        }
        log.info("{} for user {}: {} accounts, {} categories, {} transactions, {} debts, {} category settings -> {}",
                importing ? "Guest import" : "Sync push", userId, r.accounts().size(), r.categories().size(),
                r.transactions().size(), r.debts().size(), r.categoryPrefs().size(), counts);
    }

    private ItemResult<AccountItem> account(UUID userId, AccountItem item, boolean importing) {
        return guarded(item.id(), () -> readAccount(item.id()), () -> {
            Owner row = lock("accounts", item.id());
            if (row == null) {
                if (item.deletedAt() != null) {
                    return result(item.id(), importing ? Status.SKIPPED : Status.ACCEPTED, null, null);
                }
                require(item.name() != null && !item.name().isBlank() && item.type() != null, "name and type");
                String name = importing ? freeAccountName(userId, item.name().trim()) : item.name().trim();
                accounts.create(userId, new CreateAccountRequest(item.id(), name, AccountType.valueOf(item.type()),
                        item.currency(), money(item.openingBalance()), item.icon(), item.color()));
                if (item.archived()) {
                    accounts.update(userId, item.id(), new UpdateAccountRequest(null, null, null, null, null, true));
                }
                return created(item.id(), importing, !name.equals(item.name().trim()), readAccount(item.id()));
            }
            if (!row.userId().equals(userId)) {
                return result(item.id(), Status.REJECTED, "id-taken", null);
            }
            AccountItem server = readAccount(item.id());
            if (importing) {
                return result(item.id(), Status.EXISTING, null, server);
            }
            if (sameAccount(item, server)) {
                return result(item.id(), Status.ACCEPTED, null, server);
            }
            if (row.version() != item.version()) {
                return result(item.id(), Status.CONFLICT, null, server);
            }
            if (server.deletedAt() != null) {
                throw ApiException.conflict("deleted", "This account was deleted.");
            }
            if (item.deletedAt() != null) {
                accounts.delete(userId, item.id());
            } else {
                require(item.name() != null && !item.name().isBlank() && item.type() != null, "name and type");
                if (item.currency() != null && !item.currency().equals(server.currency())) {
                    throw ApiException.badRequest("currency-locked", "An account's currency cannot change.");
                }
                accounts.update(userId, item.id(), new UpdateAccountRequest(item.name().trim(),
                        AccountType.valueOf(item.type()), money(item.openingBalance()), item.icon(), item.color(),
                        item.archived()));
            }
            em.flush();
            return result(item.id(), Status.ACCEPTED, null, readAccount(item.id()));
        });
    }

    private ItemResult<CategoryItem> category(UUID userId, CategoryItem item, boolean importing) {
        return guarded(item.id(), () -> readCategory(item.id()), () -> {
            Owner row = lock("categories", item.id());
            if (row == null) {
                if (item.deletedAt() != null) {
                    return result(item.id(), importing ? Status.SKIPPED : Status.ACCEPTED, null, null);
                }
                if (!importing && item.version() > 0 && tombstoned(userId, item.id())) {
                    return result(item.id(), Status.CONFLICT, "deleted", null); // deleted on the server meanwhile
                }
                require(item.name() != null && !item.name().isBlank() && item.type() != null, "name and type");
                CategoryType type = CategoryType.valueOf(item.type());
                String name = importing ? freeCategoryName(userId, type, item.name().trim()) : item.name().trim();
                jdbc.update("DELETE FROM category_tombstones WHERE id = :id", Map.of("id", item.id()));
                categories.create(userId, new CreateCategoryRequest(item.id(), name, type, item.parentId(),
                        item.icon(), item.color()));
                if (item.archived()) {
                    categories.update(userId, item.id(), new UpdateCategoryRequest(null, null, null, null, true));
                }
                return created(item.id(), importing, !name.equals(item.name().trim()), readCategory(item.id()));
            }
            if (row.userId() == null) {
                return result(item.id(), Status.REJECTED, "system-category", readCategory(item.id()));
            }
            if (!row.userId().equals(userId)) {
                return result(item.id(), Status.REJECTED, "id-taken", null);
            }
            CategoryItem server = readCategory(item.id());
            if (importing) {
                return result(item.id(), Status.EXISTING, null, server);
            }
            if (item.deletedAt() == null && sameCategory(item, server)) {
                return result(item.id(), Status.ACCEPTED, null, server);
            }
            if (row.version() != item.version()) {
                return result(item.id(), Status.CONFLICT, null, server);
            }
            if (item.deletedAt() != null) {
                categories.delete(userId, item.id()); // archived instead when still in use
            } else {
                require(item.name() != null && !item.name().isBlank(), "name");
                if (item.type() != null && !item.type().equals(server.type())) {
                    throw ApiException.badRequest("type-locked", "A category's type cannot change.");
                }
                categories.update(userId, item.id(), new UpdateCategoryRequest(item.name().trim(), item.parentId(),
                        item.icon(), item.color(), item.archived()));
                em.flush();
                if (item.parentId() == null && server.parentId() != null) {
                    jdbc.update("UPDATE categories SET parent_id = NULL WHERE id = :id",
                            Map.of("id", item.id()));
                }
            }
            em.flush();
            return result(item.id(), Status.ACCEPTED, null, readCategory(item.id()));
        });
    }

    private ItemResult<TransactionItem> transaction(UUID userId, TransactionItem item, boolean importing) {
        return guarded(item.id(), () -> readTransaction(item.id()), () -> {
            Owner row = lock("transactions", item.id());
            if (row == null) {
                if (item.deletedAt() != null) {
                    return result(item.id(), importing ? Status.SKIPPED : Status.ACCEPTED, null, null);
                }
                transactions.create(userId, request(item, null));
                return created(item.id(), importing, false, readTransaction(item.id()));
            }
            if (!row.userId().equals(userId)) {
                return result(item.id(), Status.REJECTED, "id-taken", null);
            }
            TransactionItem server = readTransaction(item.id());
            if (importing) {
                return result(item.id(), Status.EXISTING, null, server);
            }
            if (sameTransaction(item, server)) {
                return result(item.id(), Status.ACCEPTED, null, server);
            }
            if (row.version() != item.version()) {
                return result(item.id(), Status.CONFLICT, null, server);
            }
            if (server.deletedAt() != null) {
                if (item.deletedAt() != null) {
                    throw ApiException.conflict("deleted", "This transaction was deleted.");
                }
                // Undo of a delete this device already sent: the same version brings the row back.
                transactions.restore(userId, item.id(), request(item, null));
            } else if (item.deletedAt() != null) {
                transactions.delete(userId, item.id());
            } else {
                // Sync does not carry tags: keep the ones the transaction has.
                transactions.update(userId, item.id(), request(item, transactions.get(userId, item.id()).tags()));
            }
            em.flush();
            return result(item.id(), Status.ACCEPTED, null, readTransaction(item.id()));
        });
    }

    private ItemResult<DebtItem> debt(UUID userId, DebtItem item, boolean importing) {
        return guarded(item.id(), () -> readDebt(item.id()), () -> {
            Owner row = lock("debts", item.id());
            if (row == null) {
                if (item.deletedAt() != null) {
                    return result(item.id(), importing ? Status.SKIPPED : Status.ACCEPTED, null, null);
                }
                debts.create(userId, debtRequest(item));
                return created(item.id(), importing, false, readDebt(item.id()));
            }
            if (!row.userId().equals(userId)) {
                return result(item.id(), Status.REJECTED, "id-taken", null);
            }
            DebtItem server = readDebt(item.id());
            if (importing) {
                return result(item.id(), Status.EXISTING, null, server);
            }
            if (sameDebt(item, server)) {
                return result(item.id(), Status.ACCEPTED, null, server);
            }
            if (row.version() != item.version()) {
                return result(item.id(), Status.CONFLICT, null, server);
            }
            if (server.deletedAt() != null) {
                throw ApiException.conflict("deleted", "This debt was deleted.");
            }
            if (item.deletedAt() != null) {
                debts.delete(userId, item.id());
            } else {
                debts.update(userId, item.id(), debtRequest(item));
            }
            return result(item.id(), Status.ACCEPTED, null, readDebt(item.id()));
        });
    }

    private static DebtRequest debtRequest(DebtItem item) {
        require(item.person() != null && !item.person().isBlank() && item.direction() != null
                && item.amount() != null && item.amount() > 0, "person, direction and a positive amount");
        return new DebtRequest(item.id(), item.person(), Direction.valueOf(item.direction()), money(item.amount()),
                item.currency(), item.categoryId(),
                item.occurredAt() == null ? null : Instant.ofEpochMilli(item.occurredAt()),
                item.dueDate() == null || item.dueDate().isBlank() ? null : LocalDate.parse(item.dueDate()),
                item.note(), item.settledAt() == null ? null : Instant.ofEpochMilli(item.settledAt()));
    }

    private ItemResult<CategoryPrefItem> categoryPref(UUID userId, CategoryPrefItem item, boolean importing) {
        UUID id = item.categoryId();
        return guarded(id, () -> readPref(userId, id), () -> {
            List<Long> row = jdbc.queryForList(
                    "SELECT version FROM category_prefs WHERE user_id = :user AND category_id = :id FOR UPDATE",
                    Map.of("user", userId, "id", id), Long.class);
            CategoryPrefItem server = row.isEmpty() ? null : readPref(userId, id);
            if (server != null && importing) {
                return result(id, Status.EXISTING, null, server);
            }
            if (server != null && server.pinned() == item.pinned() && server.pinOrder() == item.pinOrder()
                    && server.hidden() == item.hidden()) {
                return result(id, Status.ACCEPTED, null, server);
            }
            if (server != null && server.version() != item.version()) {
                return result(id, Status.CONFLICT, null, server);
            }
            prefs.set(userId, id, new CategoryPrefService.PrefRequest(item.pinned(), item.pinOrder(), item.hidden()));
            return server == null ? created(id, importing, false, readPref(userId, id))
                    : result(id, Status.ACCEPTED, null, readPref(userId, id));
        });
    }

    private static TransactionRequest request(TransactionItem item, List<String> tags) {
        require(item.type() != null && item.amount() != null && item.amount() > 0, "type and a positive amount");
        return new TransactionRequest(item.id(), TransactionType.valueOf(item.type()), money(item.amount()),
                item.sourceAccountId(), item.destinationAccountId(), item.categoryId(),
                item.occurredAt() == null ? null : Instant.ofEpochMilli(item.occurredAt()), item.payee(), item.note(),
                tags, item.debtId());
    }

    /** Runs one item in its own transaction; a broken rule becomes REJECTED with the server's row, if any. */
    private <T> ItemResult<T> guarded(UUID id, Supplier<T> current, Supplier<ItemResult<T>> work) {
        try {
            return perItem.execute(s -> work.get());
        } catch (ApiException e) {
            return rejected(id, e.getCode(), e.getMessage(), current);
        } catch (BusinessRuleException e) {
            return rejected(id, e.getCode(), e.getMessage(), current);
        } catch (NotFoundException e) {
            return rejected(id, "not-found", e.getMessage(), current);
        } catch (IllegalArgumentException e) {
            return rejected(id, "invalid", e.getMessage(), current);
        } catch (DataIntegrityViolationException e) {
            log.warn("Sync item {} broke a database rule: {}", id, e.getMostSpecificCause().getMessage());
            return rejected(id, "invalid", "The change breaks a database rule.", current);
        }
    }

    private <T> ItemResult<T> rejected(UUID id, String code, String message, Supplier<T> current) {
        T server = perItem.execute(s -> current.get());
        return new ItemResult<>(id, Status.REJECTED, code, message, server);
    }

    private static <T> ItemResult<T> result(UUID id, Status status, String code, T server) {
        return new ItemResult<>(id, status, code, null, server);
    }

    private static <T> ItemResult<T> created(UUID id, boolean importing, boolean renamed, T server) {
        return new ItemResult<>(id, importing ? Status.IMPORTED : Status.ACCEPTED, renamed ? "renamed" : null,
                renamed ? "The name was taken, so a suffix was added." : null, server);
    }

    private static void require(boolean ok, String what) {
        if (!ok) {
            throw ApiException.badRequest("invalid", "Missing " + what + ".");
        }
    }

    private record Owner(UUID userId, long version) {
    }

    private Owner lock(String table, UUID id) {
        // table is one of four fixed names, never user input
        List<Owner> rows = jdbc.query("SELECT user_id, version FROM " + table + " WHERE id = :id FOR UPDATE",
                Map.of("id", id), (rs, i) -> new Owner(rs.getObject(1, UUID.class), rs.getLong(2)));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean tombstoned(UUID userId, UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM category_tombstones WHERE id = :id AND user_id = :user)",
                Map.of("id", id, "user", userId), Boolean.class));
    }

    private String freeAccountName(UUID userId, String name) {
        return freeName(name, n -> Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM accounts WHERE user_id = :user AND deleted_at IS NULL
                               AND lower(name) = lower(:name))""",
                Map.of("user", userId, "name", n), Boolean.class)));
    }

    private String freeCategoryName(UUID userId, CategoryType type, String name) {
        return freeName(name, n -> Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM categories WHERE (user_id = :user OR user_id IS NULL)
                               AND type = :type AND lower(name) = lower(:name))""",
                Map.of("user", userId, "type", type.name(), "name", n), Boolean.class)));
    }

    private static String freeName(String name, java.util.function.Predicate<String> taken) {
        if (!taken.test(name)) {
            return name;
        }
        for (int i = 1; i < 100; i++) {
            String candidate = name + (i == 1 ? " (phone)" : " (phone " + i + ")");
            if (!taken.test(candidate)) {
                return candidate;
            }
        }
        return name; // the create then reports name-taken
    }

    /** Indexes of non-deleted categories, each parent before the children that name it. */
    private static List<Integer> parentsFirst(List<CategoryItem> items) {
        Map<UUID, Integer> byId = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).deletedAt() == null) {
                byId.put(items.get(i).id(), i);
            }
        }
        List<Integer> out = new ArrayList<>();
        Set<Integer> done = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            visit(i, items, byId, done, out, 0);
        }
        return out;
    }

    private static void visit(int i, List<CategoryItem> items, Map<UUID, Integer> byId, Set<Integer> done,
            List<Integer> out, int depth) {
        CategoryItem c = items.get(i);
        if (c.deletedAt() != null || done.contains(i) || depth > 50) {
            return;
        }
        Integer parent = c.parentId() == null ? null : byId.get(c.parentId());
        if (parent != null && parent != i) {
            visit(parent, items, byId, done, out, depth + 1);
        }
        if (done.add(i)) {
            out.add(i);
        }
    }

    private static boolean sameAccount(AccountItem a, AccountItem s) {
        return Objects.equals(a.name() == null ? null : a.name().trim(), s.name()) && Objects.equals(a.type(), s.type())
                && (a.currency() == null || a.currency().equals(s.currency()))
                && Objects.equals(nz(a.openingBalance()), nz(s.openingBalance()))
                && Objects.equals(a.icon(), s.icon()) && Objects.equals(a.color(), s.color())
                && a.archived() == s.archived() && (a.deletedAt() == null) == (s.deletedAt() == null);
    }

    private static boolean sameCategory(CategoryItem a, CategoryItem s) {
        return Objects.equals(a.name() == null ? null : a.name().trim(), s.name()) && Objects.equals(a.type(), s.type())
                && Objects.equals(a.parentId(), s.parentId()) && Objects.equals(a.icon(), s.icon())
                && Objects.equals(a.color(), s.color()) && a.archived() == s.archived();
    }

    private static boolean sameTransaction(TransactionItem a, TransactionItem s) {
        return Objects.equals(a.type(), s.type()) && Objects.equals(a.amount(), s.amount())
                && Objects.equals(a.sourceAccountId(), s.sourceAccountId())
                && Objects.equals(a.destinationAccountId(), s.destinationAccountId())
                && Objects.equals(a.categoryId(), s.categoryId()) && Objects.equals(a.occurredAt(), s.occurredAt())
                && Objects.equals(blank(a.payee()), s.payee()) && Objects.equals(blank(a.note()), s.note())
                && Objects.equals(a.debtId(), s.debtId())
                && (a.deletedAt() == null) == (s.deletedAt() == null);
    }

    private static boolean sameDebt(DebtItem a, DebtItem s) {
        return Objects.equals(a.person() == null ? null : a.person().trim(), s.person())
                && Objects.equals(a.direction(), s.direction()) && Objects.equals(a.amount(), s.amount())
                && (a.currency() == null || a.currency().equals(s.currency()))
                && Objects.equals(a.categoryId(), s.categoryId()) && Objects.equals(a.occurredAt(), s.occurredAt())
                && Objects.equals(blank(a.dueDate()), s.dueDate()) && Objects.equals(blank(a.note()), s.note())
                && Objects.equals(a.settledAt(), s.settledAt())
                && (a.deletedAt() == null) == (s.deletedAt() == null);
    }

    // ---------- pull ----------

    private record Change(String entity, UUID id, String xid, long seq) {
    }

    /**
     * Rows changed after the cursor, from committed transactions only. The cursor is "xid:seq": the database
     * transaction id and change number of the last row sent. Repeatable read keeps every query on one snapshot.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PullResponse pull(UUID userId, String cursor, int limit) {
        int max = Math.max(1, Math.min(limit, MAX_PULL));
        boolean initial = cursor == null || cursor.isBlank();
        String[] parts = initial ? new String[] {"0", "0"} : cursor.split(":");
        if (parts.length != 2 || !parts[0].matches("\\d{1,20}") || !parts[1].matches("\\d{1,19}")) {
            throw ApiException.badRequest("invalid-cursor", "Use the cursor from the last pull, or none to start.");
        }
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("user", userId).addValue("cx", parts[0]).addValue("cs", Long.parseLong(parts[1]))
                .addValue("initial", initial).addValue("limit", max + 1);
        String xmin = jdbc.queryForObject("SELECT pg_snapshot_xmin(pg_current_snapshot())::text", p, String.class);
        p.addValue("xmin", xmin);
        List<Change> changes = jdbc.query("""
                SELECT entity, id, x::text AS xid_text, s FROM (
                    SELECT 'account' AS entity, id, sync_xid AS x, sync_seq AS s, deleted_at IS NOT NULL AS del
                      FROM accounts WHERE user_id = :user
                    UNION ALL
                    SELECT 'category', id, sync_xid, sync_seq, false FROM categories WHERE user_id = :user
                    UNION ALL
                    SELECT 'transaction', id, sync_xid, sync_seq, deleted_at IS NOT NULL
                      FROM transactions WHERE user_id = :user
                    UNION ALL
                    SELECT 'debt', id, sync_xid, sync_seq, deleted_at IS NOT NULL FROM debts WHERE user_id = :user
                    UNION ALL
                    SELECT 'category-pref', category_id, sync_xid, sync_seq, false
                      FROM category_prefs WHERE user_id = :user
                    UNION ALL
                    SELECT 'category-deleted', id, sync_xid, sync_seq, true FROM category_tombstones WHERE user_id = :user
                ) c
                WHERE (x, s) > (CAST(:cx AS text)::xid8, :cs) AND x < CAST(:xmin AS text)::xid8
                  AND NOT (:initial AND del)
                ORDER BY c.x, c.s -- as xid8: sorting the text would put 1000 before 997
                LIMIT :limit
                """, p, (rs, i) -> new Change(rs.getString(1), rs.getObject(2, UUID.class), rs.getString(3),
                rs.getLong(4)));
        boolean more = changes.size() > max;
        if (more) {
            changes = changes.subList(0, max);
        }
        String next;
        if (more) {
            Change last = changes.get(changes.size() - 1);
            next = last.xid() + ":" + last.seq();
        } else {
            // Everything before the oldest running transaction has been sent.
            next = new BigDecimal(xmin).compareTo(new BigDecimal(parts[0])) > 0 ? xmin + ":0" : parts[0] + ":" + parts[1];
        }
        log.info("Sync pull for user {}: {} changes{}, cursor {} -> {}", userId, changes.size(),
                more ? " (more to come)" : "", initial ? "start" : cursor, next);
        List<UUID> acc = ids(changes, "account");
        List<UUID> cat = ids(changes, "category");
        List<UUID> tx = ids(changes, "transaction");
        return new PullResponse(readAccounts(acc), readCategories(cat), readTransactions(tx),
                readDebts(ids(changes, "debt")), readPrefs(userId, ids(changes, "category-pref")),
                ids(changes, "category-deleted"), next, more);
    }

    private static List<UUID> ids(List<Change> changes, String entity) {
        return changes.stream().filter(c -> c.entity().equals(entity)).map(Change::id).toList();
    }

    // ---------- reading rows as the app sees them ----------

    private AccountItem readAccount(UUID id) {
        List<AccountItem> rows = readAccounts(List.of(id));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private CategoryItem readCategory(UUID id) {
        List<CategoryItem> rows = readCategories(List.of(id));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private TransactionItem readTransaction(UUID id) {
        List<TransactionItem> rows = readTransactions(List.of(id));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<AccountItem> readAccounts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT id, version, name, type, currency, opening_balance, current_balance, icon, color, archived,
                       created_at, updated_at, deleted_at
                FROM accounts WHERE id IN (:ids) ORDER BY sync_xid, sync_seq""", Map.of("ids", ids),
                (rs, i) -> new AccountItem(rs.getObject("id", UUID.class), rs.getLong("version"), rs.getString("name"),
                        rs.getString("type"), rs.getString("currency"), paise(rs.getBigDecimal("opening_balance")),
                        paise(rs.getBigDecimal("current_balance")), rs.getString("icon"), rs.getString("color"),
                        rs.getBoolean("archived"), millis(rs, "created_at"), millis(rs, "updated_at"),
                        millis(rs, "deleted_at")));
    }

    private List<CategoryItem> readCategories(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT id, version, name, type, parent_id, icon, color, archived, created_at, updated_at
                FROM categories WHERE id IN (:ids) ORDER BY sync_xid, sync_seq""", Map.of("ids", ids),
                (rs, i) -> new CategoryItem(rs.getObject("id", UUID.class), rs.getLong("version"),
                        rs.getString("name"), rs.getString("type"), rs.getObject("parent_id", UUID.class),
                        rs.getString("icon"), rs.getString("color"), rs.getBoolean("archived"),
                        millis(rs, "created_at"), millis(rs, "updated_at"), null));
    }

    private List<TransactionItem> readTransactions(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT id, version, type, amount, currency, source_account_id, destination_account_id, category_id,
                       occurred_at, payee, note, created_at, updated_at, deleted_at, debt_id
                FROM transactions WHERE id IN (:ids) ORDER BY sync_xid, sync_seq""", Map.of("ids", ids),
                (rs, i) -> new TransactionItem(rs.getObject("id", UUID.class), rs.getLong("version"),
                        rs.getString("type"), paise(rs.getBigDecimal("amount")), rs.getString("currency"),
                        rs.getObject("source_account_id", UUID.class),
                        rs.getObject("destination_account_id", UUID.class), rs.getObject("category_id", UUID.class),
                        millis(rs, "occurred_at"), rs.getString("payee"), rs.getString("note"),
                        millis(rs, "created_at"), millis(rs, "updated_at"), millis(rs, "deleted_at"),
                        rs.getObject("debt_id", UUID.class)));
    }

    private DebtItem readDebt(UUID id) {
        List<DebtItem> rows = readDebts(List.of(id));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<DebtItem> readDebts(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT id, version, person, direction, amount, currency, category_id, occurred_at, due_date, note,
                       settled_at, created_at, updated_at, deleted_at
                FROM debts WHERE id IN (:ids) ORDER BY sync_xid, sync_seq""", Map.of("ids", ids),
                (rs, i) -> {
                    LocalDate due = rs.getObject("due_date", LocalDate.class);
                    return new DebtItem(rs.getObject("id", UUID.class), rs.getLong("version"), rs.getString("person"),
                            rs.getString("direction"), paise(rs.getBigDecimal("amount")),
                            rs.getString("currency").trim(), rs.getObject("category_id", UUID.class),
                            millis(rs, "occurred_at"), due == null ? null : due.toString(), rs.getString("note"),
                            millis(rs, "settled_at"), millis(rs, "created_at"), millis(rs, "updated_at"),
                            millis(rs, "deleted_at"));
                });
    }

    private CategoryPrefItem readPref(UUID userId, UUID categoryId) {
        List<CategoryPrefItem> rows = readPrefs(userId, List.of(categoryId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<CategoryPrefItem> readPrefs(UUID userId, Collection<UUID> categoryIds) {
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT category_id, version, pinned, pin_order, hidden, updated_at FROM category_prefs
                WHERE user_id = :user AND category_id IN (:ids) ORDER BY sync_xid, sync_seq""",
                Map.of("user", userId, "ids", categoryIds),
                (rs, i) -> new CategoryPrefItem(rs.getObject("category_id", UUID.class), rs.getLong("version"),
                        rs.getBoolean("pinned"), rs.getInt("pin_order"), rs.getBoolean("hidden"),
                        millis(rs, "updated_at")));
    }

    // ---------- units ----------

    /** Minor units (paise) to the server's decimal amount. */
    static BigDecimal money(Long minor) {
        return minor == null ? null : BigDecimal.valueOf(minor, 2);
    }

    /** The server's decimal amount to minor units, rounded half up (amounts entered on the web may have 4 places). */
    static Long paise(BigDecimal amount) {
        return amount == null ? null : amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static Long millis(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant().toEpochMilli();
    }

    private static long nz(Long v) {
        return v == null ? 0 : v;
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static <T> List<T> nulls(int n) {
        List<T> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(null);
        }
        return out;
    }
}
