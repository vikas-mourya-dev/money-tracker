package com.moneytracker.transaction;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import com.moneytracker.account.AccountRepository;
import com.moneytracker.notification.EmailType;
import com.moneytracker.notification.NotificationService;
import com.moneytracker.user.UserPreferencesRepository;
import com.moneytracker.user.UserRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Emails the user when a new expense is above their large-transaction threshold. */
@Component
class LargeTransactionAlert {

    private final UserPreferencesRepository preferences;
    private final UserRepository users;
    private final AccountRepository accounts;
    private final NotificationService notifications;

    LargeTransactionAlert(UserPreferencesRepository preferences, UserRepository users, AccountRepository accounts,
            NotificationService notifications) {
        this.preferences = preferences;
        this.users = users;
        this.accounts = accounts;
        this.notifications = notifications;
    }

    @EventListener
    void on(TransactionChangedEvent event) {
        var t = event.after();
        if (!event.isCreate() || t.type() != TransactionType.EXPENSE) {
            return;
        }
        BigDecimal threshold = preferences.findById(event.userId())
                .map(p -> p.getNotifyLargeTransactionAbove()).orElse(null);
        if (threshold == null || t.amount().compareTo(threshold) < 0 || !notifications.canEmail(event.userId())) {
            return;
        }
        var user = users.findById(event.userId()).orElseThrow();
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("name", user.getFullName());
        vars.put("amount", t.amount().stripTrailingZeros().toPlainString());
        vars.put("currency", t.currency());
        vars.put("payee", t.payee());
        vars.put("account", accounts.findById(t.sourceAccountId()).map(a -> a.getName()).orElse("your account"));
        notifications.queueEmail(event.userId(), user.getEmail(), EmailType.LARGE_TRANSACTION, vars,
                "large:" + t.id());
    }
}
