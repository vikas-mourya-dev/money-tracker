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
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class SyncBatch(
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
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
)

@Serializable
data class PullResponse(
    val accounts: List<AccountDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val deletedCategoryIds: List<String> = emptyList(),
    val cursor: String? = null,
    val hasMore: Boolean = false,
)
