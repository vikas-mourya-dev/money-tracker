package com.moneytracker.sync;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Wire shapes for sync. The same item shape is sent by the app and returned by the server. On push, {@code version}
 * is the server version the app last saw (0 for a row the server has never seen); {@code createdAt},
 * {@code updatedAt} and {@code currentBalance} are ignored. Money is a whole number of minor units (paise for INR);
 * times are epoch milliseconds, UTC.
 */
public final class SyncDtos {

    private SyncDtos() {
    }

    public record AccountItem(
            @NotNull UUID id,
            long version,
            String name,
            String type,
            String currency,
            Long openingBalance,
            Long currentBalance,
            String icon,
            String color,
            boolean archived,
            Long createdAt,
            Long updatedAt,
            Long deletedAt) {
    }

    public record CategoryItem(
            @NotNull UUID id,
            long version,
            String name,
            String type,
            UUID parentId,
            String icon,
            String color,
            boolean archived,
            Long createdAt,
            Long updatedAt,
            Long deletedAt) {
    }

    public record TransactionItem(
            @NotNull UUID id,
            long version,
            String type,
            Long amount,
            String currency,
            UUID sourceAccountId,
            UUID destinationAccountId,
            UUID categoryId,
            Long occurredAt,
            String payee,
            String note,
            Long createdAt,
            Long updatedAt,
            Long deletedAt,
            UUID debtId) {
    }

    /**
     * Money lent to or borrowed from a person. {@code direction} is LENT or BORROWED, {@code dueDate} is a calendar
     * date "yyyy-MM-dd". Balances move only through LEND/BORROW transactions that carry this id as {@code debtId}.
     */
    public record DebtItem(
            @NotNull UUID id,
            long version,
            String person,
            String direction,
            Long amount,
            String currency,
            UUID categoryId,
            Long occurredAt,
            String dueDate,
            String note,
            Long settledAt,
            Long createdAt,
            Long updatedAt,
            Long deletedAt) {
    }

    /** The user's own setting for one category (built-in or custom), keyed by {@code categoryId}. */
    public record CategoryPrefItem(
            @NotNull UUID categoryId,
            long version,
            boolean pinned,
            int pinOrder,
            boolean hidden,
            Long updatedAt) {
    }

    /** Up to 500 changes per list. */
    public record PushRequest(
            @Size(max = 500) List<@Valid AccountItem> accounts,
            @Size(max = 500) List<@Valid CategoryItem> categories,
            @Size(max = 500) List<@Valid TransactionItem> transactions,
            @Size(max = 500) List<@Valid DebtItem> debts,
            @Size(max = 500) List<@Valid CategoryPrefItem> categoryPrefs) {

        List<DebtItem> debtsOrEmpty() {
            return debts == null ? List.of() : debts;
        }

        List<CategoryPrefItem> categoryPrefsOrEmpty() {
            return categoryPrefs == null ? List.of() : categoryPrefs;
        }

        List<AccountItem> accountsOrEmpty() {
            return accounts == null ? List.of() : accounts;
        }

        List<CategoryItem> categoriesOrEmpty() {
            return categories == null ? List.of() : categories;
        }

        List<TransactionItem> transactionsOrEmpty() {
            return transactions == null ? List.of() : transactions;
        }
    }

    /** A guest's data, all of it new to the server. Up to 1,000 accounts, 1,000 categories, 5,000 transactions, 1,000 debts and 1,000 category settings a call: send more in several calls, accounts, categories and debts first. Safe to repeat. */
    public record GuestImportRequest(
            @Size(max = 1000) List<@Valid AccountItem> accounts,
            @Size(max = 1000) List<@Valid CategoryItem> categories,
            @Size(max = 5000) List<@Valid TransactionItem> transactions,
            @Size(max = 1000) List<@Valid DebtItem> debts,
            @Size(max = 1000) List<@Valid CategoryPrefItem> categoryPrefs) {

        PushRequest asPush() {
            return new PushRequest(accounts, categories, transactions, debts, categoryPrefs);
        }
    }

    public enum Status {
        /** Push: the change was applied. */
        ACCEPTED,
        /** Push: the server row changed since the version the app sent; {@code server} holds the current row. */
        CONFLICT,
        /** Push or import: the change breaks a rule; see code and message. Nothing was changed. */
        REJECTED,
        /** Import: created on the server. */
        IMPORTED,
        /** Import: this id was imported before; nothing changed. */
        EXISTING,
        /** Import: deleted on the phone, so not imported. */
        SKIPPED
    }

    /**
     * The outcome for one item. {@code server} is the row as the server now has it (null when the server has no such
     * row); the app should store it, including its version.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ItemResult<T>(UUID id, Status status, String code, String message, T server) {
    }

    public record PushResponse(
            List<ItemResult<AccountItem>> accounts,
            List<ItemResult<CategoryItem>> categories,
            List<ItemResult<TransactionItem>> transactions,
            List<ItemResult<DebtItem>> debts,
            List<ItemResult<CategoryPrefItem>> categoryPrefs) {
    }

    /**
     * Changes since the cursor, oldest first. Deleted accounts, transactions and debts come with {@code deletedAt} set;
     * deleted categories are listed by id. Store {@code cursor} and pull again while {@code hasMore} is true.
     */
    public record PullResponse(
            List<AccountItem> accounts,
            List<CategoryItem> categories,
            List<TransactionItem> transactions,
            List<DebtItem> debts,
            List<CategoryPrefItem> categoryPrefs,
            List<UUID> deletedCategoryIds,
            String cursor,
            boolean hasMore) {
    }
}
