package com.vbm.money.tracker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vbm.money.tracker.core.data.ApplicationScope
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.NoSpendRepository
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the quick-add notification and the daily reminder job in step with the settings. */
@Singleton
class EngagementScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val prefs: UserPreferencesRepository,
    private val notifier: EngagementNotifier,
    private val env: Environment,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val work get() = WorkManager.getInstance(context)
    private var scheduledHour: Int? = null

    fun start() {
        scope.launch {
            prefs.engagement.collect { s ->
                if (s.quickAdd) notifier.showQuickAdd() else notifier.cancelQuickAdd()
                if (s.dailyReminder) schedule(s.reminderHour) else cancel()
            }
        }
    }

    /** Puts the quick-add notification back, for example after it was swiped away or the permission was granted. */
    fun refresh() {
        scope.launch { if (prefs.engagement.first().quickAdd) notifier.showQuickAdd() }
    }

    private fun schedule(hour: Int) {
        if (scheduledHour == hour) return
        val now = ZonedDateTime.now(env.clock)
        var next = now.toLocalDate().atTime(hour, 0).atZone(env.zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        // CANCEL_AND_REENQUEUE: a new hour must restart the timing, which UPDATE would keep.
        work.enqueueUniquePeriodicWork(REMINDER, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
        scheduledHour = hour
    }

    private fun cancel() {
        work.cancelUniqueWork(REMINDER)
        scheduledHour = null
    }

    private companion object {
        const val REMINDER = "daily-reminder"
    }
}

/**
 * Runs once a day at the reminder time: asks "did you miss an expense?" when nothing is noted for
 * today and the person hasn't said it was a no-spend day. Works offline and for guests. Also puts
 * the quick-add notification back if it was swiped away.
 */
@HiltWorker
class DailyReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val prefs: UserPreferencesRepository,
    private val noSpend: NoSpendRepository,
    private val notifier: EngagementNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = prefs.engagement.first()
        if (settings.quickAdd) notifier.showQuickAdd()
        if (settings.dailyReminder && prefs.onboardingDone.first() && noSpend.needsReminder()) notifier.showReminder()
        return Result.success()
    }
}
