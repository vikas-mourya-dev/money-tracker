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

/**
 * How often a signed-in phone syncs with the server. [REAL_TIME] syncs a few seconds after each
 * change (and hourly for other phones' changes); the others sync on a timer only; [MANUAL] syncs
 * only when the person taps "Sync now". Android runs background work at most every 15 minutes, so
 * 5 and 10 minutes are exact only while the app is open.
 */
enum class SyncFrequency(val minutes: Long) {
    REAL_TIME(0),
    MINUTES_5(5),
    MINUTES_10(10),
    MINUTES_30(30),
    HOURS_1(60),
    HOURS_5(5 * 60),
    HOURS_10(10 * 60),
    DAYS_1(24 * 60),
    DAYS_2(2 * 24 * 60),
    WEEKS_1(7 * 24 * 60),
    WEEKS_2(14 * 24 * 60),
    MONTH_1(30 * 24 * 60),
    MANUAL(-1),
    ;

    /** Waiting a day or more means new entries live only on this phone for that long. */
    val isLongGap: Boolean get() = this == MANUAL || minutes >= 24 * 60

    companion object {
        val DEFAULT = REAL_TIME

        fun fromName(name: String?): SyncFrequency = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * The quick-add notification (+ Expense, + Income, always in the notification area) and the daily
 * "did you miss an expense?" reminder. Both are on by default; [quickAddAsked] is set once the
 * person has answered the "keep it?" question.
 */
data class EngagementSettings(
    val quickAdd: Boolean = true,
    val quickAddAsked: Boolean = false,
    val dailyReminder: Boolean = true,
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
) {
    companion object {
        const val DEFAULT_REMINDER_HOUR = 21
        val REMINDER_HOURS = listOf(20, 21, 22)
    }
}
