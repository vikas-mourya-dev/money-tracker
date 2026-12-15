package com.moneytracker.account;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.moneytracker.account.AccountDtos.AccountView;
import com.moneytracker.account.AccountDtos.BalancePoint;
import com.moneytracker.account.AccountDtos.CreateAccountRequest;
import com.moneytracker.account.AccountDtos.UpdateAccountRequest;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts", description = "Money sources and destinations")
@SecurityRequirement(name = "bearer")
class AccountController {

    private final AccountService service;

    AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('account:read')")
    @Operation(summary = "List your accounts with current balances")
    List<AccountView> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(CurrentUser.id(), includeArchived);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('account:read')")
    AccountView get(@PathVariable UUID id) {
        return service.get(CurrentUser.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('account:write')")
    @Operation(summary = "Create an account; currency defaults to your base currency")
    AccountView create(@Valid @RequestBody CreateAccountRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('account:write')")
    @Operation(summary = "Rename, restyle, archive, or correct the opening balance")
    AccountView update(@PathVariable UUID id, @Valid @RequestBody UpdateAccountRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('account:write')")
    @Operation(summary = "Delete an unused account; one with transactions is archived instead (200 with the account)")
    ResponseEntity<?> delete(@PathVariable UUID id) {
        UUID userId = CurrentUser.id();
        boolean deleted = service.delete(userId, id);
        return deleted ? ResponseEntity.noContent().build() : ResponseEntity.ok(service.get(userId, id));
    }

    @GetMapping("/{id}/balance-history")
    @PreAuthorize("hasAuthority('account:read')")
    @Operation(summary = "End-of-day balances between two dates (in your timezone)")
    List<BalancePoint> balanceHistory(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from) || from.plusYears(5).isBefore(to)) {
            throw ApiException.badRequest("invalid-range", "Use a range of at most five years, with from before to.");
        }
        return service.balanceHistory(CurrentUser.id(), id, from, to);
    }
}
