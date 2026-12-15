package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.ServerAlert
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.NotificationDto
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Shows alerts on the phone. The app module draws them as system notifications. */
interface AlertPresenter {
    /** False when the person hasn't allowed notifications for the app. */
    fun canShow(): Boolean

    fun show(alerts: List<ServerAlert>)
}

/**
 * Turns the server's in-app alerts into phone notifications after each sync, so no push
 * service is needed. Each alert shows once; the very first check only remembers where it is,
 * so signing in doesn't replay old alerts.
 */
@Singleton
class ServerAlerts @Inject constructor(
    private val api: MoneyApi,
    private val prefs: UserPreferencesRepository,
    private val presenter: AlertPresenter,
) {
    /** Returns how many alerts were shown. */
    suspend fun check(): Int {
        val page = apiCall { api.notifications(page = 0, size = PAGE) }.items
        val newest = page.maxByOrNull { it.createdInstant() } ?: return 0
        val seen = prefs.lastAlertSeen.first()?.let { runCatching { Instant.parse(it) }.getOrNull() }
        prefs.setLastAlertSeen(newest.createdAt)
        if (seen == null) return 0
        if (!prefs.phoneNotifications.first() || !presenter.canShow()) return 0
        val fresh = page
            .filter { it.readAt == null && it.createdInstant().isAfter(seen) }
            .sortedBy { it.createdInstant() }
            .map { it.toModel() }
        if (fresh.isNotEmpty()) presenter.show(fresh)
        return fresh.size
    }

    /** Called when the person opens a notification, so the server's list shows it as read too. */
    suspend fun markRead(id: String) = runCatching { apiCall { api.markNotificationRead(id) } }

    private companion object {
        const val PAGE = 30
    }
}

private fun NotificationDto.createdInstant(): Instant = runCatching { Instant.parse(createdAt) }.getOrDefault(Instant.EPOCH)

internal fun NotificationDto.toModel() = ServerAlert(
    id = id,
    type = type,
    data = data.orEmpty().mapValues { (_, v) -> (v as? JsonPrimitive)?.content ?: v.toString() },
    createdAt = createdAt,
)
