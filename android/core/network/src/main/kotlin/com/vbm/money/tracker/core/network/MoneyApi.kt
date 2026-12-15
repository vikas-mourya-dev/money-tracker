package com.vbm.money.tracker.core.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Calls that need the signed-in person's token. Paths are relative, so they hang off whatever
 * server address the person set.
 */
interface MoneyApi {
    @POST("api/v1/sync/push")
    suspend fun push(@Body body: SyncBatch): BatchResult

    @GET("api/v1/sync/pull")
    suspend fun pull(@Query("cursor") cursor: String?, @Query("limit") limit: Int): PullResponse

    @POST("api/v1/import/guest")
    suspend fun importGuest(@Body body: SyncBatch): BatchResult
}

/** Sign-in calls. They carry no access token, so the session can use them to get one. */
interface AuthApi {
    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponseDto

    @POST("api/v1/auth/signup")
    suspend fun signup(@Body body: SignupRequest): AuthResponseDto

    @POST("api/v1/auth/google")
    suspend fun google(@Body body: GoogleLoginRequest): AuthResponseDto

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): AuthResponseDto

    @POST("api/v1/auth/forgot-password")
    suspend fun forgotPassword(@Body body: EmailRequest): MessageDto

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: RefreshRequest)
}
