package com.vbm.money.tracker.core.model

/** App lock: on or off, and how long the app may sit in the background before it locks again. */
data class AppLockSettings(
    val enabled: Boolean = false,
    val afterSeconds: Int = DEFAULT_AFTER_SECONDS,
) {
    companion object {
        const val DEFAULT_AFTER_SECONDS = 60
        val CHOICES = listOf(0, 60, 300)
    }
}

/** The account's profile as the server knows it. */
data class Profile(
    val email: String,
    val fullName: String?,
    val emailVerified: Boolean,
    /** False for accounts made with Google that never set a password. */
    val hasPassword: Boolean,
)

enum class SummaryEmails { NONE, WEEKLY, MONTHLY }

/** Notification switches the server keeps for the account. Amounts are in paise. */
data class AlertSettings(
    val budgetAlerts: Boolean = true,
    val largeTransactionAbove: Long? = null,
    val lowBalance: Boolean = false,
    val newDeviceSignIn: Boolean = true,
    val summaryEmails: SummaryEmails = SummaryEmails.NONE,
)

/** One alert from the server, ready to be shown as a phone notification. */
data class ServerAlert(
    val id: String,
    val type: String,
    val data: Map<String, String>,
    val createdAt: String,
) {
    companion object {
        const val BUDGET = "BUDGET_ALERT"
        const val RECURRING_REMINDER = "RECURRING_REMINDER"
        const val RECURRING_PAUSED = "RECURRING_PAUSED"
        const val NEW_DEVICE = "NEW_DEVICE_LOGIN"
    }
}

enum class TicketKind { QUESTION, BUG, FEATURE }
