package com.moneytracker.user;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.UUID;

import com.moneytracker.common.error.ApiException;
import com.moneytracker.user.UserDtos.MeResponse;
import com.moneytracker.user.UserDtos.PreferencesResponse;
import com.moneytracker.user.UserDtos.UpdateMeRequest;
import com.moneytracker.user.UserDtos.UpdatePreferencesRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MeService {

    private final UserRepository users;
    private final UserIdentityRepository identities;
    private final UserPreferencesRepository preferences;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;

    public MeService(UserRepository users, UserIdentityRepository identities, UserPreferencesRepository preferences,
            org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc) {
        this.users = users;
        this.identities = identities;
        this.preferences = preferences;
        this.jdbc = jdbc;
    }

    /** Currencies the app offers: two decimal places, so stored amounts keep their meaning. */
    static boolean supported(String code) {
        try {
            return Currency.getInstance(code).getDefaultFractionDigits() == 2;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Switches the whole account to another currency. The app keeps one currency, so every source,
     * transaction, debt, budget, goal and recurring rule is relabelled. Amounts stay the same numbers:
     * there is no exchange-rate conversion. Phones pick the change up on their next pull.
     */
    @Transactional
    public MeResponse changeCurrency(UUID userId, String code) {
        if (!supported(code)) {
            throw ApiException.badRequest("invalid-currency", "Currency " + code + " is not supported.");
        }
        User u = users.findActiveById(userId).orElseThrow();
        u.setBaseCurrency(code);
        users.flush();
        var p = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("user", userId).addValue("c", code);
        for (String table : java.util.List.of("accounts", "transactions", "debts", "budgets", "savings_goals", "recurring_rules")) {
            jdbc.update("UPDATE " + table + " SET currency = :c WHERE user_id = :user AND currency <> :c", p);
        }
        return get(userId);
    }

    @Transactional(readOnly = true)
    public MeResponse get(UUID userId) {
        User u = users.findActiveById(userId).orElseThrow();
        return new MeResponse(u.getId(), u.getEmail(), u.getFullName(), u.isEmailVerified(), u.getBaseCurrency(),
                u.getTimezone(), u.getPasswordHash() != null,
                identities.findByUserId(userId).stream().map(UserIdentity::getProvider).toList(),
                u.roleNames(), u.permissionNames(), u.getCreatedAt());
    }

    @Transactional
    public MeResponse update(UUID userId, UpdateMeRequest req) {
        User u = users.findActiveById(userId).orElseThrow();
        if (req.fullName() != null) {
            u.setFullName(req.fullName().trim());
        }
        if (req.baseCurrency() != null) {
            try {
                Currency.getInstance(req.baseCurrency());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("invalid-currency", "Unknown currency " + req.baseCurrency() + ".");
            }
            u.setBaseCurrency(req.baseCurrency());
        }
        if (req.timezone() != null) {
            try {
                ZoneId.of(req.timezone());
            } catch (DateTimeException e) {
                throw ApiException.badRequest("invalid-timezone", "Unknown timezone " + req.timezone() + ".");
            }
            u.setTimezone(req.timezone());
        }
        users.flush();
        return get(userId);
    }

    @Transactional
    public PreferencesResponse preferences(UUID userId) {
        return PreferencesResponse.of(preferencesFor(userId));
    }

    @Transactional
    public PreferencesResponse updatePreferences(UUID userId, UpdatePreferencesRequest req) {
        UserPreferences p = preferencesFor(userId);
        if (req.notifyBudgetAlerts() != null) {
            p.setNotifyBudgetAlerts(req.notifyBudgetAlerts());
        }
        if (req.notifyLargeTransactionAbove() != null) {
            p.setNotifyLargeTransactionAbove(req.notifyLargeTransactionAbove().signum() == 0
                    ? null : req.notifyLargeTransactionAbove());
        }
        if (req.notifyLowBalance() != null) {
            p.setNotifyLowBalance(req.notifyLowBalance());
        }
        if (req.notifyNewDeviceLogin() != null) {
            p.setNotifyNewDeviceLogin(req.notifyNewDeviceLogin());
        }
        if (req.summaryEmailFrequency() != null) {
            p.setSummaryEmailFrequency(req.summaryEmailFrequency());
        }
        return PreferencesResponse.of(preferences.saveAndFlush(p));
    }

    private UserPreferences preferencesFor(UUID userId) {
        return preferences.findById(userId).orElseGet(() -> preferences.save(new UserPreferences(userId)));
    }
}
