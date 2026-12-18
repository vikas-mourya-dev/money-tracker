package com.vbm.money.tracker.core.network

import kotlinx.serialization.Serializable

/*
 * Shapes of the backend's JSON (see backend/docs/sync-contract.md and AuthDtos.java). Money is in
 * minor units and times are epoch millis UTC, except the token expiry times, which are ISO-8601.
 */

@Serializable
data class LoginRequest(val email: String, val password: String, val deviceName: String?)

@Serializable
data class SignupRequest(val email: String, val password: String, val fullName: String, val deviceName: String?)

@Serializable
data class GoogleLoginRequest(val idToken: String, val deviceName: String?)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class EmailRequest(val email: String)

/** The 6-digit code from the reset email, for the account with that email. */
@Serializable
data class ResetPasswordRequest(val email: String, val code: String, val newPassword: String)

@Serializable
data class AuthUserDto(
    val id: String,
    val email: String,
    val fullName: String? = null,
    val emailVerified: Boolean = false,
    val roles: Set<String> = emptySet(),
)

@Serializable
data class AuthResponseDto(
    val accessToken: String,
    val accessTokenExpiresAt: String? = null,
    val refreshToken: String,
    val refreshTokenExpiresAt: String? = null,
    val tokenType: String? = null,
    val user: AuthUserDto,
)

@Serializable
data class MessageDto(val message: String)

/** Spring's ProblemDetail, with the backend's extra "code" field. */
@Serializable
data class ProblemDto(
    val title: String? = null,
    val detail: String? = null,
    val status: Int? = null,
    val code: String? = null,
)

@Serializable
data class AccountDto(
    val id: String,
    val version: Int = 0,
    val name: String,
    val type: String,
    val currency: String,
    val openingBalance: Long,
    val currentBalance: Long? = null,
    val icon: String? = null,
    val color: String? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class CategoryDto(
    val id: String,
    val version: Int = 0,
    val name: String,
    val type: String,
    val parentId: String? = null,
    val icon: String? = null,
    val color: String? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class TransactionDto(
    val id: String,
    val version: Int = 0,
    val type: String,
    val amount: Long,
    val currency: String,
    val sourceAccountId: String? = null,
    val destinationAccountId: String? = null,
    val categoryId: String? = null,
    val occurredAt: Long,
    val payee: String? = null,
    val note: String? = null,
    val debtId: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class DebtDto(
    val id: String,
    val version: Int = 0,
    val person: String,
    val direction: String,
    val amount: Long,
    val currency: String = "INR",
    val categoryId: String? = null,
    val occurredAt: Long,
    val dueDate: String? = null,
    val note: String? = null,
    val settledAt: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class CategoryPrefDto(
    val categoryId: String,
    val version: Int = 0,
    val pinned: Boolean = false,
    val pinOrder: Int = 0,
    val hidden: Boolean = false,
    val updatedAt: Long = 0,
)

@Serializable
data class SyncBatch(
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val debts: List<DebtDto> = emptyList(),
    val categoryPrefs: List<CategoryPrefDto> = emptyList(),
)

@Serializable
data class ItemResult<T>(
    val id: String,
    val status: String,
    val code: String? = null,
    val message: String? = null,
    val server: T? = null,
) {
    companion object {
        const val ACCEPTED = "ACCEPTED"
        const val CONFLICT = "CONFLICT"
        const val REJECTED = "REJECTED"
        const val IMPORTED = "IMPORTED"
        const val EXISTING = "EXISTING"
        const val SKIPPED = "SKIPPED"
    }
}

@Serializable
data class BatchResult(
    val accounts: List<ItemResult<AccountDto>> = emptyList(),
    val categories: List<ItemResult<CategoryDto>> = emptyList(),
    val transactions: List<ItemResult<TransactionDto>> = emptyList(),
    val debts: List<ItemResult<DebtDto>> = emptyList(),
    val categoryPrefs: List<ItemResult<CategoryPrefDto>> = emptyList(),
)

@Serializable
data class PullResponse(
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val debts: List<DebtDto> = emptyList(),
    val categoryPrefs: List<CategoryPrefDto> = emptyList(),
    val deletedCategoryIds: List<String> = emptyList(),
    val cursor: String? = null,
    val hasMore: Boolean = false,
)

// ---- Profile, settings and support (M4) ----

@Serializable
data class ChangeCurrencyRequest(val currency: String)

@Serializable
data class MeDto(
    val id: String,
    val email: String,
    val fullName: String? = null,
    val emailVerified: Boolean = false,
    val baseCurrency: String? = null,
    val timezone: String? = null,
    val hasPassword: Boolean = true,
    val linkedProviders: List<String> = emptyList(),
)

@Serializable
data class UpdateMeRequest(val fullName: String? = null)

@Serializable
data class ChangePasswordRequest(val currentPassword: String?, val newPassword: String, val deviceName: String?)

/** Notification switches kept by the backend. Money amounts come as decimal rupees. */
@Serializable
data class PreferencesDto(
    val notifyBudgetAlerts: Boolean = true,
    val notifyLargeTransactionAbove: Double? = null,
    val notifyLowBalance: Boolean = false,
    val notifyNewDeviceLogin: Boolean = true,
    val summaryEmailFrequency: String = "NONE",
)

@Serializable
data class UpdatePreferencesRequest(
    val notifyBudgetAlerts: Boolean? = null,
    val notifyLargeTransactionAbove: Double? = null,
    val notifyLowBalance: Boolean? = null,
    val notifyNewDeviceLogin: Boolean? = null,
    val summaryEmailFrequency: String? = null,
)

@Serializable
data class DeleteAccountRequest(val password: String? = null, val confirm: String? = null)

@Serializable
data class NotificationDto(
    val id: String,
    val type: String,
    val data: kotlinx.serialization.json.JsonObject? = null,
    val createdAt: String,
    val readAt: String? = null,
)

@Serializable
data class NotificationPage(val items: List<NotificationDto> = emptyList(), val totalItems: Long = 0)

@Serializable
data class SupportTicketRequest(
    val kind: String,
    val subject: String,
    val message: String,
    val appVersion: String,
    val device: String,
    val logs: String? = null,
)

@Serializable
data class SupportTicketDto(val id: String, val createdAt: String? = null)

// ---- Budgets and recurring rules (M4). Amounts are decimal rupees, times ISO-8601. ----

@Serializable
data class BudgetDto(
    val id: String,
    val categoryId: String? = null,
    val categoryName: String? = null,
    val period: String,
    val amount: Double,
    val currency: String = "INR",
    val alertThresholdPct: Int = 80,
    val active: Boolean = true,
)

@Serializable
data class BudgetRequest(
    val id: String? = null,
    val categoryId: String?,
    val period: String,
    val amount: Double,
    val alertThresholdPct: Int,
    val active: Boolean = true,
)

@Serializable
data class RecurringDto(
    val id: String,
    val type: String,
    val amount: Double,
    val currency: String = "INR",
    val sourceAccountId: String? = null,
    val destinationAccountId: String? = null,
    val categoryId: String? = null,
    val payee: String? = null,
    val note: String? = null,
    val frequency: String,
    val interval: Int = 1,
    val nextRunAt: String? = null,
    val endAt: String? = null,
    val active: Boolean = true,
)

@Serializable
data class RecurringRequest(
    val id: String? = null,
    val type: String,
    val amount: Double,
    val sourceAccountId: String?,
    val destinationAccountId: String?,
    val categoryId: String?,
    val payee: String?,
    val note: String?,
    val frequency: String,
    val interval: Int,
    val startAt: String?,
    val endAt: String? = null,
    val active: Boolean,
)

@Serializable
data class UpcomingDto(
    val ruleId: String,
    val runAt: String,
    val type: String,
    val amount: Double,
    val currency: String = "INR",
    val payee: String? = null,
)
