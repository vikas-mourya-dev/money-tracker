package com.moneytracker.transaction;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.moneytracker.account.Account;
import com.moneytracker.account.AccountService;
import com.moneytracker.account.BalanceService;
import com.moneytracker.category.CategoryService;
import com.moneytracker.debt.DebtService;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.common.web.PageResponse;
import com.moneytracker.transaction.TransactionChangedEvent.Snapshot;
import com.moneytracker.transaction.TransactionDtos.TransactionRequest;
import com.moneytracker.transaction.TransactionDtos.TransactionView;
import com.moneytracker.user.UserPreferences;
import com.moneytracker.user.UserPreferencesRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Income, expense and transfer transactions. Every change moves the affected account balances in the same
 * database transaction.
 */
@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

    private final TransactionRepository transactions;
    private final TagRepository tags;
    private final AccountService accounts;
    private final BalanceService balances;
    private final CategoryService categories;
    private final UserPreferencesRepository preferences;
    private final ApplicationEventPublisher events;
    private final DebtService debts;

    public TransactionService(TransactionRepository transactions, TagRepository tags, AccountService accounts,
            BalanceService balances, CategoryService categories, UserPreferencesRepository preferences,
            ApplicationEventPublisher events, DebtService debts) {
        this.debts = debts;
        this.transactions = transactions;
        this.tags = tags;
        this.accounts = accounts;
        this.balances = balances;
        this.categories = categories;
        this.preferences = preferences;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionView> list(UUID userId, TransactionFilter filter, Pageable pageable) {
        return PageResponse.of(transactions.findAll(withCategoryTree(filter).toSpec(userId), pageable)
                .map(TransactionView::of));
    }

    @Transactional(readOnly = true)
    public List<Transaction> findAll(UUID userId, TransactionFilter filter) {
        return transactions.findAll(withCategoryTree(filter).toSpec(userId),
                Sort.by(Sort.Direction.DESC, "occurredAt"));
    }

    @Transactional(readOnly = true)
    public TransactionView get(UUID userId, UUID id) {
        return TransactionView.of(owned(userId, id));
    }

    @Transactional
    public TransactionView create(UUID userId, TransactionRequest req) {
        return TransactionView.of(createEntity(userId, req, null));
    }

    @Transactional
    public List<TransactionView> createAll(UUID userId, List<TransactionRequest> requests) {
        List<TransactionView> out = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            try {
                out.add(create(userId, requests.get(i)));
            } catch (ApiException e) {
                throw new ApiException(e.getStatus(), e.getCode(), "Item " + (i + 1) + ": " + e.getMessage());
            } catch (NotFoundException e) {
                throw ApiException.badRequest("not-found", "Item " + (i + 1) + ": " + e.getMessage());
            }
        }
        return out;
    }

    /** Creates a transaction for a recurring rule; the rule's own fields are used as they are. */
    @Transactional
    public Transaction createFromRule(UUID userId, UUID ruleId, TransactionRequest req) {
        return createEntity(userId, req, ruleId);
    }

    private Transaction createEntity(UUID userId, TransactionRequest req, UUID ruleId) {
        if (req.id() != null) {
            var existing = transactions.findById(req.id());
            if (existing.isPresent()) {
                if (existing.get().getUserId().equals(userId) && existing.get().getDeletedAt() == null) {
                    return existing.get(); // repeated offline create
                }
                throw ApiException.conflict("id-taken", "That id is already in use.");
            }
        }
        Transaction t = new Transaction(req.id(), userId);
        t.setRecurringRuleId(ruleId);
        fill(userId, t, req);
        transactions.saveAndFlush(t);
        balances.apply(t.getSourceAccountId(), t.getDestinationAccountId(), t.getAmount(), 1);
        publish(new TransactionChangedEvent(userId, null, Snapshot.of(t)));
        return t;
    }

    @Transactional
    public TransactionView update(UUID userId, UUID id, TransactionRequest req) {
        Transaction t = owned(userId, id);
        Snapshot before = Snapshot.of(t);
        balances.apply(t.getSourceAccountId(), t.getDestinationAccountId(), t.getAmount(), -1);
        fill(userId, t, req);
        transactions.saveAndFlush(t);
        balances.apply(t.getSourceAccountId(), t.getDestinationAccountId(), t.getAmount(), 1);
        publish(new TransactionChangedEvent(userId, before, Snapshot.of(t)));
        return TransactionView.of(t);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        log.info("Transaction {} deleted by user {}", id, userId);
        Transaction t = owned(userId, id);
        Snapshot before = Snapshot.of(t);
        t.markDeleted(Instant.now());
        transactions.saveAndFlush(t);
        balances.apply(t.getSourceAccountId(), t.getDestinationAccountId(), t.getAmount(), -1);
        publish(new TransactionChangedEvent(userId, before, null));
    }

    /** Brings back a deleted transaction (undo on a phone that already synced the delete), keeping its tags. */
    @Transactional
    public TransactionView restore(UUID userId, UUID id, TransactionRequest req) {
        Transaction t = transactions.findById(id)
                .filter(x -> x.getUserId().equals(userId) && x.getDeletedAt() != null)
                .orElseThrow(() -> new NotFoundException("Transaction", id));
        List<String> tags = t.getTags().stream().map(Tag::getName).toList();
        t.markDeleted(null);
        fill(userId, t, new TransactionRequest(req.id(), req.type(), req.amount(), req.sourceAccountId(),
                req.destinationAccountId(), req.categoryId(), req.occurredAt(), req.payee(), req.note(),
                req.tags() != null ? req.tags() : tags, req.debtId()));
        transactions.saveAndFlush(t);
        balances.apply(t.getSourceAccountId(), t.getDestinationAccountId(), t.getAmount(), 1);
        publish(new TransactionChangedEvent(userId, null, Snapshot.of(t)));
        return TransactionView.of(t);
    }

    @Transactional(readOnly = true)
    public List<String> tagNames(UUID userId) {
        return tags.findAllOwned(userId).stream().map(Tag::getName).toList();
    }

    private void publish(TransactionChangedEvent event) {
        if (!QuietMode.isOn()) {
            events.publishEvent(event);
        }
    }

    public Transaction owned(UUID userId, UUID id) {
        return transactions.findOwned(id, userId).orElseThrow(() -> new NotFoundException("Transaction", id));
    }

    // ---------- rules ----------

    private void fill(UUID userId, Transaction t, TransactionRequest req) {
        UserPreferences prefs = preferences.findById(userId).orElse(null);
        UUID source = req.sourceAccountId();
        UUID destination = req.destinationAccountId();
        UUID category = req.categoryId();
        TransactionType type = req.type();

        switch (type) {
            case INCOME -> {
                if (source != null) {
                    throw ApiException.badRequest("invalid-accounts", "Income has no source account.");
                }
                destination = destination != null ? destination : prefs == null ? null : prefs.getDefaultDestinationAccountId();
                category = category != null ? category : prefs == null ? null : prefs.getDefaultIncomeCategoryId();
                require(destination, "destination");
            }
            case EXPENSE -> {
                if (destination != null) {
                    throw ApiException.badRequest("invalid-accounts", "An expense has no destination account.");
                }
                source = source != null ? source : prefs == null ? null : prefs.getDefaultSourceAccountId();
                category = category != null ? category : prefs == null ? null : prefs.getDefaultExpenseCategoryId();
                require(source, "source");
            }
            case TRANSFER -> {
                source = source != null ? source : prefs == null ? null : prefs.getDefaultSourceAccountId();
                destination = destination != null ? destination : prefs == null ? null : prefs.getDefaultDestinationAccountId();
                require(source, "source");
                require(destination, "destination");
                if (source.equals(destination)) {
                    throw ApiException.badRequest("same-account", "A transfer needs two different accounts.");
                }
                // A transfer may carry a TRANSFER category (savings, card bill...), or none.
            }
            case LEND -> {
                if (destination != null) {
                    throw ApiException.badRequest("invalid-accounts", "Lending has a source account and no destination.");
                }
                // No source: a plain record that moves no balance.
            }
            case BORROW -> {
                if (source != null) {
                    throw ApiException.badRequest("invalid-accounts", "Borrowing has a destination account and no source.");
                }
                // No destination: a plain record that moves no balance.
            }
        }
        UUID debt = req.debtId();
        String debtCurrency = null;
        if (type == TransactionType.LEND || type == TransactionType.BORROW) {
            if (debt == null) {
                throw ApiException.badRequest("debt-required", "Lending and borrowing need the debt they belong to.");
            }
            debtCurrency = debts.usableCurrency(userId, debt);
            category = category != null ? category : debts.categoryOf(debt);
        } else if (debt != null) {
            throw ApiException.badRequest("invalid-debt", "Only LEND and BORROW transactions belong to a debt.");
        }

        // Accounts may stay as they are on an edit even if archived since; new ones must be usable.
        Account src = source == null ? null : accountFor(userId, source, t.getSourceAccountId(), "source");
        Account dst = destination == null ? null : accountFor(userId, destination, t.getDestinationAccountId(), "destination");
        String currency = src != null ? src.getCurrency() : dst != null ? dst.getCurrency() : debtCurrency;
        if (src != null && dst != null && !src.getCurrency().equals(dst.getCurrency())) {
            throw ApiException.badRequest("currency-mismatch",
                    "Transfers between accounts in different currencies are not supported yet.");
        }
        if (debtCurrency != null && !debtCurrency.equals(currency)) {
            throw ApiException.badRequest("currency-mismatch", "The account and the debt use different currencies.");
        }
        if (category != null && !category.equals(t.getCategoryId())) {
            categories.usable(userId, category, type.categoryType());
        } else if (category != null && type.categoryType() != null) {
            var c = categories.visible(userId, category);
            if (c.getType() != type.categoryType()) {
                throw ApiException.badRequest("category-type-mismatch", "Category " + c.getName()
                        + " does not match a " + type.name().toLowerCase() + ".");
            }
        }

        t.setType(type);
        t.setAmount(req.amount());
        t.setCurrency(currency);
        t.setSourceAccountId(source);
        t.setDestinationAccountId(destination);
        t.setCategoryId(category);
        t.setDebtId(debt);
        t.setOccurredAt(req.occurredAt() != null ? req.occurredAt() : t.getOccurredAt() != null ? t.getOccurredAt() : Instant.now());
        t.setPayee(blankToNull(req.payee()));
        t.setNote(blankToNull(req.note()));
        t.getTags().clear();
        t.getTags().addAll(resolveTags(userId, req.tags()));
    }

    private Account accountFor(UUID userId, UUID id, UUID current, String role) {
        return Objects.equals(id, current) ? accounts.owned(userId, id) : accounts.usable(userId, id, role);
    }

    private Set<Tag> resolveTags(UUID userId, List<String> names) {
        Set<Tag> out = new LinkedHashSet<>();
        if (names == null) {
            return out;
        }
        for (String raw : names) {
            String name = raw.trim();
            if (!name.isEmpty()) {
                out.add(tags.findOwnedByName(userId, name).orElseGet(() -> tags.saveAndFlush(new Tag(userId, name))));
            }
        }
        return out;
    }

    private TransactionFilter withCategoryTree(TransactionFilter f) {
        if (f.categoryIds() == null || f.categoryIds().size() != 1) {
            return f;
        }
        return new TransactionFilter(f.type(), f.accountId(), categories.withDescendants(f.categoryIds().get(0)),
                f.tag(), f.from(), f.to(), f.minAmount(), f.maxAmount(), f.q());
    }

    private static void require(UUID id, String role) {
        if (id == null) {
            throw ApiException.badRequest("missing-" + role, "Choose a " + role
                    + " account, or set a default " + role + " in your preferences.");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
