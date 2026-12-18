package com.vbm.money.tracker.core.data

/** A save the rules refuse. The UI shows [reason] as a message next to the form. */
class ValidationException(val reason: Reason) : IllegalArgumentException(reason.name) {
    enum class Reason {
        AMOUNT_NOT_POSITIVE,
        SOURCE_REQUIRED,
        DESTINATION_REQUIRED,
        SAME_SOURCE_AND_DESTINATION,
        UNEXPECTED_ACCOUNT,
        CATEGORY_TYPE_MISMATCH,
        CATEGORY_NOT_ALLOWED_ON_TRANSFER,
        UNKNOWN_SOURCE,
        UNKNOWN_CATEGORY,
        NAME_BLANK,
        NAME_TAKEN,
        SYSTEM_CATEGORY_READ_ONLY,
        DEBT_REQUIRED,
        PERSON_BLANK,
    }
}
