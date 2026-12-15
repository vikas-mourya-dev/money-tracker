package com.moneytracker.budget;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.budget.BudgetDtos.BudgetStatus;
import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import com.moneytracker.transaction.TransactionChangedEvent;
import com.moneytracker.transaction.TransactionType;
import com.moneytracker.user.UserPreferences;
import com.moneytracker.user.UserPreferencesRepository;
import com.moneytracker.user.UserRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * After an expense is added or changed in the current period, checks the budgets it counts toward and alerts once
 * per budget, period and level (the alert threshold, then 100%): always in the app, and by email if the user wants it.
 */
@Component
class BudgetAlertListener {

    static final String TYPE = "BUDGET_ALERT";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final BudgetRepository budgets;
    private final BudgetService service;
    private final NotificationService notifications;
    private final UserPreferencesRepository preferences;
    private final UserRepository users;

    BudgetAlertListener(BudgetRepository budgets, BudgetService service, NotificationService notifications,
            UserPreferencesRepository preferences, UserRepository users) {
        this.budgets = budgets;
        this.service = service;
        this.notifications = notifications;
        this.preferences = preferences;
        this.users = users;
    }

    @EventListener
    void on(TransactionChangedEvent event) {
        var t = event.after();
        if (t == null || t.type() != TransactionType.EXPENSE) {
            return;
        }
        UUID userId = event.userId();
        ZoneId zone = service.zone(userId);
        LocalDate day = LocalDate.ofInstant(t.occurredAt(), zone);
        LocalDate today = LocalDate.now(zone);
        for (Budget b : budgets.findActive(userId)) {
            if (!service.covers(b, t.categoryId()) || !b.getPeriod().startOf(day).equals(b.getPeriod().startOf(today))) {
                continue;
            }
            BudgetStatus s = service.status(userId, b, today);
            if (s.percentUsed() >= 100) {
                alert(userId, b, s, 100);
            } else if (s.overThreshold()) {
                alert(userId, b, s, b.getAlertThresholdPct());
            }
        }
    }

    private void alert(UUID userId, Budget b, BudgetStatus s, int level) {
        String key = b.getId() + ":" + s.periodStart() + ":" + level;
        if (notifications.alreadySent(userId, TYPE, key)) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dedupeKey", key);
        data.put("budgetId", b.getId().toString());
        data.put("budgetName", s.budget().categoryName());
        data.put("level", level);
        data.put("percent", s.percentUsed());
        data.put("spent", s.spent().stripTrailingZeros().toPlainString());
        data.put("limit", b.getAmount().stripTrailingZeros().toPlainString());
        data.put("currency", b.getCurrency());
        data.put("period", s.periodStart().format(DAY) + " to " + s.periodEnd().format(DAY));
        notifications.addInApp(userId, TYPE, data);

        boolean wantsEmail = preferences.findById(userId).map(UserPreferences::isNotifyBudgetAlerts).orElse(true);
        if (wantsEmail && notifications.canEmail(userId)) {
            Map<String, Object> vars = new LinkedHashMap<>(data);
            vars.put("name", users.findById(userId).orElseThrow().getFullName());
            notifications.queueEmail(userId, notifications.emailOf(userId), EmailType.BUDGET_ALERT, vars, key);
        }
    }
}
