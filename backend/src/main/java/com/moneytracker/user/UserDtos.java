package com.moneytracker.user;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** Request and response bodies for /api/v1/me and /api/v1/admin. */
public final class UserDtos {

    private UserDtos() {
    }

    public record MeResponse(
            UUID id,
            String email,
            String fullName,
            boolean emailVerified,
            String baseCurrency,
            String timezone,
            boolean hasPassword,
            List<String> linkedProviders,
            Set<String> roles,
            Set<String> permissions,
            Instant createdAt) {
    }

    public record UpdateMeRequest(
            @Size(min = 1, max = 150) String fullName,
            @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO currency code") String baseCurrency,
            @Size(max = 64) String timezone) {
    }

    public record ChangePasswordRequest(
            String currentPassword,
            @javax.validation.constraints.NotBlank
            @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String newPassword,
            @Size(max = 120) String deviceName) {
    }

    public record PreferencesResponse(
            UUID defaultSourceAccountId,
            UUID defaultDestinationAccountId,
            UUID defaultExpenseCategoryId,
            UUID defaultIncomeCategoryId,
            boolean notifyBudgetAlerts,
            BigDecimal notifyLargeTransactionAbove,
            boolean notifyLowBalance,
            boolean notifyNewDeviceLogin,
            String summaryEmailFrequency) {

        static PreferencesResponse of(UserPreferences p) {
            return new PreferencesResponse(p.getDefaultSourceAccountId(), p.getDefaultDestinationAccountId(),
                    p.getDefaultExpenseCategoryId(), p.getDefaultIncomeCategoryId(), p.isNotifyBudgetAlerts(),
                    p.getNotifyLargeTransactionAbove(), p.isNotifyLowBalance(), p.isNotifyNewDeviceLogin(),
                    p.getSummaryEmailFrequency());
        }
    }

    /** Notification settings. Default accounts and categories are set through their own endpoints in phase 3. */
    public record UpdatePreferencesRequest(
            Boolean notifyBudgetAlerts,
            @DecimalMin("0") BigDecimal notifyLargeTransactionAbove,
            Boolean notifyLowBalance,
            Boolean notifyNewDeviceLogin,
            @Pattern(regexp = "NONE|WEEKLY|MONTHLY") String summaryEmailFrequency) {
    }

    public record AdminUserView(
            UUID id,
            String email,
            String fullName,
            String status,
            boolean emailVerified,
            Set<String> roles,
            Instant lockedUntil,
            Instant lastLoginAt,
            Instant createdAt) {

        static AdminUserView of(User u) {
            return new AdminUserView(u.getId(), u.getEmail(), u.getFullName(), u.getStatus().name(),
                    u.isEmailVerified(), u.roleNames(), u.getLockedUntil(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    public record AdminUpdateUserRequest(
            @Pattern(regexp = "ACTIVE|DISABLED") String status,
            Set<String> roles,
            Boolean unlock) {
    }

    public record RoleView(String name, String description, Set<String> permissions) {
    }

    public record AuditEntry(long id, UUID actorId, String action, String entity, String entityId, String details,
            String ip, Instant createdAt) {
    }

    public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
    }

    public record ChangeCurrencyRequest(
            @javax.validation.constraints.NotBlank
            @javax.validation.constraints.Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO currency code")
            String currency) {
    }
}
