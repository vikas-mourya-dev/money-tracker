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
import com.vbm.money.tracker.core.model.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The quick-add notification and the daily reminder. Neither shows an amount, so nothing private
 * appears on the lock screen; tapping opens the app, which asks for the app lock first.
 */
@Singleton
class EngagementNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun canPost(): Boolean {
        val permitted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && manager.areNotificationsEnabled()
    }

    /** Silent and pinned. Android 14 lets people swipe it away anyway; the app puts it back on its next start. */
    fun showQuickAdd() {
        if (!canPost()) return
        createChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_QUICK_ADD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.quick_add_title))
            .setContentText(context.getString(R.string.quick_add_text))
            .setContentIntent(open(REQUEST_OPEN, null))
            .addAction(0, context.getString(R.string.quick_add_expense), open(REQUEST_EXPENSE, TransactionType.EXPENSE))
            .addAction(0, context.getString(R.string.quick_add_income), open(REQUEST_INCOME, TransactionType.INCOME))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        post(ID_QUICK_ADD, notification)
    }

    fun cancelQuickAdd() = manager.cancel(ID_QUICK_ADD)

    /** Asks about [day]; the answer is saved for that day even if it comes after midnight. */
    fun showReminder(day: LocalDate) {
        if (!canPost()) return
        createChannels()
        val noSpend = PendingIntent.getBroadcast(
            context,
            REQUEST_NO_SPEND,
            Intent(context, EngagementReceiver::class.java)
                .setAction(EngagementReceiver.ACTION_NO_SPEND)
                .putExtra(EngagementReceiver.EXTRA_DAY, day.toString()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = context.getString(R.string.reminder_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(REQUEST_REMINDER_ADD, TransactionType.EXPENSE, cancelReminder = true))
            .addAction(0, context.getString(R.string.reminder_add), open(REQUEST_REMINDER_ADD, TransactionType.EXPENSE, cancelReminder = true))
            .addAction(0, context.getString(R.string.reminder_none), noSpend)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        post(ID_REMINDER, notification)
    }

    fun cancelReminder() = manager.cancel(ID_REMINDER)

    /**
     * Replaces the reminder with a little cheer for a no-spend [day]. With [streak] 0 an expense was
     * noted for that day after all, so the reminder just goes away.
     */
    fun showPraise(day: LocalDate, today: LocalDate, streak: Int) {
        if (streak <= 0) {
            cancelReminder()
            return
        }
        if (!canPost()) return
        createChannels()
        val first = if (day == today) {
            context.getString(R.string.praise_text_first)
        } else {
            context.getString(R.string.praise_text_day, day.format(DateTimeFormatter.ofPattern("EEEE d MMM")))
        }
        val text = if (streak == 1) first else "$first " + context.resources.getQuantityString(R.plurals.praise_text_streak, streak, streak)
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.praise_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(REQUEST_OPEN, null))
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(PRAISE_SHOWN_MS)
            .build()
        post(ID_REMINDER, notification)
    }

    private fun open(request: Int, type: TransactionType?, cancelReminder: Boolean = false): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (type != null) intent.putExtra(EXTRA_QUICK_ADD, type.name)
        if (cancelReminder) intent.putExtra(EXTRA_FROM_REMINDER, true)
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun post(id: Int, notification: android.app.Notification) {
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            // Permission was taken away between the check and now; nothing to show.
        }
    }

    private fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_QUICK_ADD, context.getString(R.string.channel_quick_add), NotificationManager.IMPORTANCE_LOW)
                .apply {
                    description = context.getString(R.string.channel_quick_add_text)
                    setShowBadge(false)
                },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, context.getString(R.string.channel_reminder), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    companion object {
        const val EXTRA_QUICK_ADD = "quick_add_type"
        const val EXTRA_FROM_REMINDER = "from_reminder"
        private const val CHANNEL_QUICK_ADD = "quick_add"
        private const val CHANNEL_REMINDER = "daily_reminder"
        private const val ID_QUICK_ADD = 1001
        private const val ID_REMINDER = 1002
        private const val REQUEST_OPEN = 10
        private const val REQUEST_EXPENSE = 11
        private const val REQUEST_INCOME = 12
        private const val REQUEST_REMINDER_ADD = 13
        private const val REQUEST_NO_SPEND = 14
        private const val PRAISE_SHOWN_MS = 6 * 60 * 60 * 1000L
    }
}
