package com.moneytracker.recurring;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.account.Account;
import com.moneytracker.account.AccountService;
import com.moneytracker.category.CategoryService;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import com.moneytracker.recurring.RecurringDtos.RecurringRequest;
import com.moneytracker.recurring.RecurringDtos.RecurringView;
import com.moneytracker.recurring.RecurringDtos.UpcomingOccurrence;
import com.moneytracker.transaction.TransactionDtos.TransactionRequest;
import com.moneytracker.transaction.TransactionService;
import com.moneytracker.transaction.TransactionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RecurringService {

    private static final Logger log = LoggerFactory.getLogger(RecurringService.class);
    /** Most occurrences created in one go for a rule that fell behind (for example after downtime). */
    private static final int MAX_CATCH_UP = 60;

    private final RecurringRuleRepository rules;
    private final AccountService accounts;
    private final CategoryService categories;
    private final TransactionService transactions;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate perRule;

    public RecurringService(RecurringRuleRepository rules, AccountService accounts, CategoryService categories,
            TransactionService transactions, NotificationService notifications, JdbcTemplate jdbc,
            PlatformTransactionManager txManager) {
        this.rules = rules;
        this.accounts = accounts;
        this.categories = categories;
        this.transactions = transactions;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.perRule = new TransactionTemplate(txManager);
    }

    @Transactional(readOnly = true)
    public List<RecurringView> list(UUID userId) {
        return rules.findAllOwned(userId).stream().map(RecurringView::of).toList();
    }

    @Transactional(readOnly = true)
    public RecurringView get(UUID userId, UUID id) {
        return RecurringView.of(owned(userId, id));
    }

    @Transactional
    public RecurringView create(UUID userId, RecurringRequest req) {
        if (req.id() != null && rules.existsById(req.id())) {
            return rules.findOwned(req.id(), userId).map(RecurringView::of)
                    .orElseThrow(() -> ApiException.conflict("id-taken", "That id is already in use."));
        }
        RecurringRule r = new RecurringRule(req.id(), userId);
        apply(userId, r, req);
        r.setNextRunAt(req.startAt() != null ? req.startAt() : Instant.now());
        return RecurringView.of(rules.saveAndFlush(r));
    }

    @Transactional
    public RecurringView update(UUID userId, UUID id, RecurringRequest req) {
        RecurringRule r = owned(userId, id);
        apply(userId, r, req);
        if (req.startAt() != null) {
            r.setNextRunAt(req.startAt());
        }
        return RecurringView.of(rules.saveAndFlush(r));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        rules.delete(owned(userId, id)); // transactions already created keep their history
    }

    /** Projected occurrences of your active rules over the next days. */
    @Transactional(readOnly = true)
    public List<UpcomingOccurrence> upcoming(UUID userId, int days) {
        ZoneId zone = zone(userId);
        Instant until = Instant.now().plusSeconds(days * 86_400L);
        List<UpcomingOccurrence> out = new ArrayList<>();
        for (RecurringRule r : rules.findAllOwned(userId)) {
            if (!r.isActive()) {
                continue;
            }
            ZonedDateTime at = r.getNextRunAt().atZone(zone);
            for (int i = 0; i < 400 && !at.toInstant().isAfter(until) && !r.isFinishedAt(at.toInstant()); i++) {
                out.add(new UpcomingOccurrence(r.getId(), at.toInstant(), r.getType(), r.getAmount(), r.getCurrency(),
                        r.getPayee()));
                at = r.getFrequency().next(at, r.getIntervalCount());
            }
        }
        out.sort(Comparator.comparing(UpcomingOccurrence::runAt));
        return out;
    }

    // ---------- scheduled work ----------

    /** Creates the transactions of every due rule; each rule runs in its own database transaction. */
    public int runDue(Instant now) {
        int created = 0;
        log.debug("Recurring run at {}", now);
        for (UUID id : rules.findDueIds(now, 200)) {
            Integer n = perRule.execute(status -> runOne(id, now));
            created += n == null ? 0 : n;
        }
        if (created > 0) {
            log.info("Recurring run: {} transactions created", created);
        }
        return created;
    }

    private int runOne(UUID ruleId, Instant now) {
        RecurringRule r = rules.lockActive(ruleId).orElse(null);
        if (r == null) {
            return 0; // another instance has it, or it was paused
        }
        String problem = whyCannotRun(r);
        if (problem != null) {
            // An account was archived or deleted, for example: pause the rule and tell the user.
            log.info("Pausing recurring rule {}: {}", r.getId(), problem);
            r.setActive(false);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("ruleId", r.getId().toString());
            data.put("payee", r.getPayee());
            data.put("reason", problem);
            notifications.addInApp(r.getUserId(), "RECURRING_PAUSED", data);
            rules.save(r);
            return 0;
        }
        ZoneId zone = zone(r.getUserId());
        int created = 0;
        while (!r.getNextRunAt().isAfter(now) && created < MAX_CATCH_UP) {
            if (r.isFinishedAt(r.getNextRunAt())) {
                break;
            }
            Instant runAt = r.getNextRunAt();
            transactions.createFromRule(r.getUserId(), r.getId(), new TransactionRequest(
                    occurrenceId(r.getId(), runAt), r.getType(), r.getAmount(), r.getSourceAccountId(),
                    r.getDestinationAccountId(), r.getCategoryId(), runAt, r.getPayee(), r.getNote(), null));
            created++;
            r.setNextRunAt(r.getFrequency().next(runAt.atZone(zone), r.getIntervalCount()).toInstant());
        }
        if (r.isFinishedAt(r.getNextRunAt())) {
            r.setActive(false);
        }
        rules.save(r);
        return created;
    }

    /** One reminder (in the app, and by email if verified) a day before each recurring expense. */
    @Transactional
    public int sendReminders(Instant now) {
        int sent = 0;
        for (RecurringRule r : rules.findExpensesDueBetween(now, now.plusSeconds(86_400))) {
            String key = r.getId() + ":" + r.getNextRunAt();
            if (notifications.alreadySent(r.getUserId(), "RECURRING_REMINDER", key)) {
                continue;
            }
            ZoneId zone = zone(r.getUserId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("dedupeKey", key);
            data.put("ruleId", r.getId().toString());
            data.put("title", r.getPayee() != null ? r.getPayee() : r.getNote() != null ? r.getNote() : "Recurring payment");
            data.put("amount", r.getAmount().stripTrailingZeros().toPlainString());
            data.put("currency", r.getCurrency());
            data.put("date", r.getNextRunAt().atZone(zone).toLocalDate().toString());
            notifications.addInApp(r.getUserId(), "RECURRING_REMINDER", data);
            if (notifications.canEmail(r.getUserId())) {
                Map<String, Object> vars = new LinkedHashMap<>(data);
                vars.put("name", jdbc.queryForObject("SELECT full_name FROM users WHERE id = ?", String.class,
                        r.getUserId()));
                notifications.queueEmail(r.getUserId(), notifications.emailOf(r.getUserId()),
                        EmailType.RECURRING_REMINDER, vars, key);
            }
            sent++;
        }
        return sent;
    }

    // ---------- helpers ----------

    /** Why the rule cannot create a transaction now, or null if it can. */
    private String whyCannotRun(RecurringRule r) {
        for (UUID accountId : new UUID[] {r.getSourceAccountId(), r.getDestinationAccountId()}) {
            if (accountId == null) {
                continue;
            }
            Boolean usable = jdbc.query("SELECT NOT archived AND deleted_at IS NULL FROM accounts WHERE id = ?",
                    rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, accountId);
            if (!Boolean.TRUE.equals(usable)) {
                return "An account used by this recurring rule is archived or deleted.";
            }
        }
        if (r.getCategoryId() != null) {
            Boolean ok = jdbc.query("SELECT NOT archived FROM categories WHERE id = ?",
                    rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, r.getCategoryId());
            if (!Boolean.TRUE.equals(ok)) {
                return "The category used by this recurring rule is archived or deleted.";
            }
        }
        return null;
    }

    /** The same rule and time always give the same transaction id, so a retried run never doubles up. */
    static UUID occurrenceId(UUID ruleId, Instant runAt) {
        return UUID.nameUUIDFromBytes((ruleId + "@" + runAt).getBytes(StandardCharsets.UTF_8));
    }

    private void apply(UUID userId, RecurringRule r, RecurringRequest req) {
        TransactionType type = req.type();
        if (type == TransactionType.LEND || type == TransactionType.BORROW) {
            throw ApiException.badRequest("invalid-type", "Lending and borrowing cannot repeat.");
        }
        boolean needsSource = type != TransactionType.INCOME;
        boolean needsDestination = type != TransactionType.EXPENSE;
        if (needsSource != (req.sourceAccountId() != null) || needsDestination != (req.destinationAccountId() != null)) {
            throw ApiException.badRequest("invalid-accounts", switch (type) {
                case INCOME -> "Recurring income needs a destination account and no source.";
                case EXPENSE -> "A recurring expense needs a source account and no destination.";
                case TRANSFER -> "A recurring transfer needs a source and a destination account.";
                case LEND, BORROW -> "Lending and borrowing cannot repeat.";
            });
        }
        Account src = needsSource ? accounts.usable(userId, req.sourceAccountId(), "source") : null;
        Account dst = needsDestination ? accounts.usable(userId, req.destinationAccountId(), "destination") : null;
        if (src != null && dst != null && src.getId().equals(dst.getId())) {
            throw ApiException.badRequest("same-account", "A transfer needs two different accounts.");
        }
        if (req.categoryId() != null) {
            categories.usable(userId, req.categoryId(), type.categoryType());
        }
        if (req.endAt() != null && req.startAt() != null && req.endAt().isBefore(req.startAt())) {
            throw ApiException.badRequest("invalid-range", "The end must be after the start.");
        }
        r.setType(type);
        r.setAmount(req.amount());
        r.setCurrency(src != null ? src.getCurrency() : dst.getCurrency());
        r.setSourceAccountId(req.sourceAccountId());
        r.setDestinationAccountId(req.destinationAccountId());
        r.setCategoryId(req.categoryId());
        r.setPayee(req.payee());
        r.setNote(req.note());
        r.setFrequency(req.frequency());
        r.setIntervalCount(req.interval() == null ? 1 : req.interval());
        r.setEndAt(req.endAt());
        if (req.active() != null) {
            r.setActive(req.active());
        }
    }

    private RecurringRule owned(UUID userId, UUID id) {
        return rules.findOwned(id, userId).orElseThrow(() -> new NotFoundException("Recurring rule", id));
    }

    private ZoneId zone(UUID userId) {
        return ZoneId.of(jdbc.queryForObject("SELECT timezone FROM users WHERE id = ?", String.class, userId));
    }
}
