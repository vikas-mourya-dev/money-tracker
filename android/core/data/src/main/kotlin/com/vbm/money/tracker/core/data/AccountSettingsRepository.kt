package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.model.AlertSettings
import com.vbm.money.tracker.core.model.Profile
import com.vbm.money.tracker.core.model.SummaryEmails
import com.vbm.money.tracker.core.network.ChangePasswordRequest
import com.vbm.money.tracker.core.network.DeleteAccountRequest
import com.vbm.money.tracker.core.network.MeDto
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.PreferencesDto
import com.vbm.money.tracker.core.network.UpdateMeRequest
import com.vbm.money.tracker.core.network.UpdatePreferencesRequest
import com.vbm.money.tracker.core.network.apiCall
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

/** Settings that live on the server: profile, password, alert switches, export and account deletion. */
@Singleton
class AccountSettingsRepository @Inject constructor(
    private val api: MoneyApi,
    private val sessions: SessionRepository,
    private val defaults: BuildDefaults,
) {
    suspend fun profile(): Profile = apiCall { api.me() }.toProfile()

    suspend fun rename(fullName: String): Profile = apiCall { api.updateMe(UpdateMeRequest(fullName.trim())) }.toProfile()

    /**
     * Changes the password, or sets a first one for a Google account ([current] null). The server
     * signs out other devices and sends this phone fresh tokens.
     */
    suspend fun changePassword(current: String?, new: String) {
        val response = apiCall { api.changePassword(ChangePasswordRequest(current, new, defaults.deviceName)) }
        sessions.adopt(response)
    }

    suspend fun alerts(): AlertSettings = apiCall { api.preferences() }.toModel()

    suspend fun updateAlerts(settings: AlertSettings): AlertSettings = apiCall {
        api.updatePreferences(
            UpdatePreferencesRequest(
                notifyBudgetAlerts = settings.budgetAlerts,
                notifyLargeTransactionAbove = settings.largeTransactionAbove?.let { paiseToRupees(it) },
                notifyLowBalance = settings.lowBalance,
                notifyNewDeviceLogin = settings.newDeviceSignIn,
                summaryEmailFrequency = settings.summaryEmails.name,
            ),
        )
    }.toModel()

    /** The whole account as the server's JSON export. */
    suspend fun exportJson(): String = apiCall { api.export().use { it.string() } }

    /**
     * Deletes the account on the server for good, then clears this phone. Send the password,
     * or for an account without one, [confirm] = "DELETE".
     */
    suspend fun deleteAccount(password: String?, confirm: String?) {
        apiCall { api.deleteAccount(DeleteAccountRequest(password, confirm)) }
        sessions.endLocally()
    }

    companion object {
        const val DELETE_WORD = "DELETE"
    }
}

private fun MeDto.toProfile() = Profile(email, fullName, emailVerified, hasPassword)

private fun PreferencesDto.toModel() = AlertSettings(
    budgetAlerts = notifyBudgetAlerts,
    largeTransactionAbove = notifyLargeTransactionAbove?.let { BigDecimal.valueOf(it).movePointRight(2).toLong() },
    lowBalance = notifyLowBalance,
    newDeviceSignIn = notifyNewDeviceLogin,
    summaryEmails = runCatching { SummaryEmails.valueOf(summaryEmailFrequency) }.getOrDefault(SummaryEmails.NONE),
)

private fun paiseToRupees(paise: Long): Double = BigDecimal.valueOf(paise).movePointLeft(2).toDouble()
