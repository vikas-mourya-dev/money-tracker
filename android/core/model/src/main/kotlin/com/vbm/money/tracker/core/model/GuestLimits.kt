package com.vbm.money.tracker.core.model

/**
 * What a guest (not signed in) can do. Signing in lifts these limits.
 * Values come from the Android plan; they can move to remote config later.
 */
object GuestLimits {
    const val MAX_SOURCES = 3
    const val MAX_CUSTOM_CATEGORIES = 5
    const val REPORT_HISTORY_DAYS = 90

    /** One budget on all spending; per-category budgets and recurring rules need an account. */
    const val MAX_BUDGETS = 1
}

/** Thrown when a guest tries to go past a [GuestLimits] value. The UI turns it into the sign-in sheet. */
class GuestLimitReachedException(val limit: Limit) : RuntimeException("Guest limit reached: $limit") {
    enum class Limit { SOURCES, CUSTOM_CATEGORIES, BUDGETS }
}
