package com.vbm.money.tracker.core.model

import java.util.UUID

data class SignedInUser(
    val id: UUID,
    val email: String,
    val fullName: String?,
    val emailVerified: Boolean,
)

/** A signed-in person and their tokens. Only kept on the phone, encrypted. */
data class Session(
    val user: SignedInUser,
    val accessToken: String,
    val accessExpiresAt: Long?,
    val refreshToken: String,
    val refreshExpiresAt: Long?,
)
