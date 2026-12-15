package com.vbm.money.tracker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.vbm.money.tracker.core.data.AlertPresenter
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.model.ServerAlert
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the server's alerts as Android notifications, one channel per kind so each can be muted. */
@Singleton
class SystemAlertPresenter @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AlertPresenter {
    private val manager = NotificationManagerCompat.from(context)

    override fun canShow(): Boolean {
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && manager.areNotificationsEnabled()
    }

    override fun show(alerts: List<ServerAlert>) {
        if (!canShow()) return
        createChannels()
        alerts.forEach { alert ->
            val (title, text) = describe(alert) ?: return@forEach
            val open = PendingIntent.getActivity(
                context,
                alert.id.hashCode(),
                Intent(context, MainActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_ALERT_ID, alert.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, channelFor(alert.type))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(if (alert.type == ServerAlert.NEW_DEVICE) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_REMINDER)
                .build()
            try {
                manager.notify(alert.id.hashCode(), notification)
            } catch (e: SecurityException) {
                // Permission was taken away between the check and now; nothing to show.
            }
        }
    }

    /** Title and text for an alert, or null for a kind this version of the app doesn't know. */
    private fun describe(alert: ServerAlert): Pair<String, String>? {
        val d = alert.data
        return when (alert.type) {
            ServerAlert.BUDGET -> {
                val name = d["budgetName"] ?: context.getString(R.string.alert_budget_overall)
                val percent = d["percent"]?.toBigDecimalOrNull()?.toInt() ?: 0
                context.getString(R.string.alert_budget_title, name, percent) to
                    context.getString(R.string.alert_budget_text, money(d["spent"]), money(d["limit"]), d["period"].orEmpty())
            }
            ServerAlert.RECURRING_REMINDER ->
                context.getString(R.string.alert_recurring_title, d["title"].orEmpty()) to
                    context.getString(R.string.alert_recurring_text, money(d["amount"]), d["date"].orEmpty())
            ServerAlert.RECURRING_PAUSED ->
                context.getString(R.string.alert_paused_title, d["payee"] ?: context.getString(R.string.alert_paused_rule)) to
                    (d["reason"] ?: context.getString(R.string.alert_paused_text))
            ServerAlert.NEW_DEVICE ->
                context.getString(R.string.alert_device_title) to
                    context.getString(R.string.alert_device_text, d["device"] ?: context.getString(R.string.alert_device_unknown))
            else -> null
        }
    }

    private fun money(rupees: String?): String =
        rupees?.toBigDecimalOrNull()?.let { formatMoney(it.movePointRight(2).toLong()) } ?: rupees.orEmpty()

    private fun channelFor(type: String) = when (type) {
        ServerAlert.BUDGET -> CHANNEL_BUDGETS
        ServerAlert.RECURRING_REMINDER, ServerAlert.RECURRING_PAUSED -> CHANNEL_BILLS
        else -> CHANNEL_SECURITY
    }

    private fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(CHANNEL_BUDGETS, context.getString(R.string.channel_budgets), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_BILLS, context.getString(R.string.channel_bills), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_SECURITY, context.getString(R.string.channel_security), NotificationManager.IMPORTANCE_HIGH),
        ).forEach(system::createNotificationChannel)
    }

    companion object {
        const val EXTRA_ALERT_ID = "alert_id"
        private const val CHANNEL_BUDGETS = "budgets"
        private const val CHANNEL_BILLS = "bills"
        private const val CHANNEL_SECURITY = "security"
    }
}

