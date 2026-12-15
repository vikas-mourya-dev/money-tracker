package com.vbm.money.tracker.core.network

import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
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

    @GET("api/v1/me")
    suspend fun me(): MeDto

    @PATCH("api/v1/me")
    suspend fun updateMe(@Body body: UpdateMeRequest): MeDto

    @PUT("api/v1/me/password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): AuthResponseDto

    @GET("api/v1/me/preferences")
    suspend fun preferences(): PreferencesDto

    @PUT("api/v1/me/preferences")
    suspend fun updatePreferences(@Body body: UpdatePreferencesRequest): PreferencesDto

    /** Everything the account holds, as one JSON file. */
    @GET("api/v1/me/export")
    suspend fun export(): ResponseBody

    @HTTP(method = "DELETE", path = "api/v1/me", hasBody = true)
    suspend fun deleteAccount(@Body body: DeleteAccountRequest)

    @GET("api/v1/notifications")
    suspend fun notifications(@Query("page") page: Int = 0, @Query("size") size: Int = 30): NotificationPage

    @POST("api/v1/notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String)

    @POST("api/v1/support/tickets")
    suspend fun createTicket(@Body body: SupportTicketRequest): SupportTicketDto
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
