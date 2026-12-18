package com.moneytracker.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

public final class AccountDtos {

    private AccountDtos() {
    }

    /**
     * @param id optional id chosen by the app (for offline creation); creating twice with the same id is safe
     */
    public record CreateAccountRequest(
            UUID id,
            @NotBlank @Size(max = 100) String name,
            @NotNull AccountType type,
            @Pattern(regexp = "[A-Z]{3}") String currency,
            @Digits(integer = 15, fraction = 4) BigDecimal openingBalance,
            @Size(max = 50) String icon,
            @Pattern(regexp = "#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?") String color) {
    }

    public record UpdateAccountRequest(
            @Size(min = 1, max = 100) String name,
            AccountType type,
            @Digits(integer = 15, fraction = 4) BigDecimal openingBalance,
            @Size(max = 50) String icon,
            @Pattern(regexp = "#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?") String color,
            Boolean archived) {
    }

    public record AccountView(
            UUID id,
            String name,
            AccountType type,
            String currency,
            BigDecimal openingBalance,
            BigDecimal currentBalance,
            String icon,
            String color,
            boolean archived,
            Instant createdAt,
            Instant updatedAt) {

        public static AccountView of(Account a) {
            return new AccountView(a.getId(), a.getName(), a.getType(), a.getCurrency(), a.getOpeningBalance(),
                    a.getCurrentBalance(), a.getIcon(), a.getColor(), a.isArchived(), a.getCreatedAt(),
                    a.getUpdatedAt());
        }
    }

    public record BalancePoint(LocalDate date, BigDecimal balance) {
    }
}
