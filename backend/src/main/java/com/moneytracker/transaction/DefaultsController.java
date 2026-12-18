package com.moneytracker.transaction;

import java.util.UUID;

import com.moneytracker.account.AccountService;
import com.moneytracker.category.CategoryService;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.transaction.TransactionDtos.DefaultsRequest;
import com.moneytracker.transaction.TransactionDtos.DefaultsView;
import com.moneytracker.user.UserPreferences;
import com.moneytracker.user.UserPreferencesRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The default source, destination and categories that pre-fill new transactions. */
@RestController
@RequestMapping("/api/v1/me/defaults")
@Tag(name = "Me")
@SecurityRequirement(name = "bearer")
class DefaultsController {

    private final UserPreferencesRepository preferences;
    private final AccountService accounts;
    private final CategoryService categories;

    DefaultsController(UserPreferencesRepository preferences, AccountService accounts, CategoryService categories) {
        this.preferences = preferences;
        this.accounts = accounts;
        this.categories = categories;
    }

    @GetMapping
    @Transactional
    @Operation(summary = "Your default source and destination accounts and categories")
    public DefaultsView get() {
        return view(prefs(CurrentUser.id()));
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Set defaults; send null to clear one")
    public DefaultsView put(@RequestBody DefaultsRequest req) {
        UUID userId = CurrentUser.id();
        UserPreferences p = prefs(userId);
        if (req.defaultSourceAccountId() != null) {
            accounts.usable(userId, req.defaultSourceAccountId(), "source");
        }
        if (req.defaultDestinationAccountId() != null) {
            accounts.usable(userId, req.defaultDestinationAccountId(), "destination");
        }
        if (req.defaultExpenseCategoryId() != null) {
            categories.usable(userId, req.defaultExpenseCategoryId(), CategoryType.EXPENSE);
        }
        if (req.defaultIncomeCategoryId() != null) {
            categories.usable(userId, req.defaultIncomeCategoryId(), CategoryType.INCOME);
        }
        p.setDefaultSourceAccountId(req.defaultSourceAccountId());
        p.setDefaultDestinationAccountId(req.defaultDestinationAccountId());
        p.setDefaultExpenseCategoryId(req.defaultExpenseCategoryId());
        p.setDefaultIncomeCategoryId(req.defaultIncomeCategoryId());
        return view(preferences.saveAndFlush(p));
    }

    private UserPreferences prefs(UUID userId) {
        return preferences.findById(userId).orElseGet(() -> preferences.save(new UserPreferences(userId)));
    }

    private static DefaultsView view(UserPreferences p) {
        return new DefaultsView(p.getDefaultSourceAccountId(), p.getDefaultDestinationAccountId(),
                p.getDefaultExpenseCategoryId(), p.getDefaultIncomeCategoryId());
    }
}
