package com.vbm.money.tracker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vbm.money.tracker.core.data.ApplicationScope
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.NoSpendRepository
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the quick-add notification and the daily reminder in step with the settings. The reminder
 * is one-time work that queues the next day's run when it finishes, so a late run or a time zone
 * change never makes it drift, and a process start after the hour never moves a run still due.
 */
@Singleton
class EngagementScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val prefs: UserPreferencesRepository,
    private val notifier: EngagementNotifier,
    private val noSpend: NoSpendRepository,
    private val db: MoneyDatabase,
    private val env: Environment,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val work get() = WorkManager.getInstance(context)

    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            prefs.engagement.collect { s ->
                if (s.quickAdd) notifier.showQuickAdd() else notifier.cancelQuickAdd()
                if (s.dailyReminder) ensureScheduled(s.reminderHour) else cancel()
            }
        }
        // An expense noted in the app or by a sync answers the reminder: take it down.
        scope.launch {
            db.transactionDao().observeCount().drop(1).debounce(1_000).collect {
                if (noSpend.hasExpense(noSpend.today())) notifier.cancelReminder()
            }
        }
    }

    /** Puts the quick-add notification back, for example after it was swiped away or the permission was granted. */
    fun refresh() {
        scope.launch { if (prefs.engagement.first().quickAdd) notifier.showQuickAdd() }
    }

    /** Queues the reminder unless one for this hour is already waiting (KEEP leaves a due run alone). */
    private suspend fun ensureScheduled(hour: Int) {
        val changed = prefs.reminderScheduledHour.first() != hour
        enqueue(hour, if (changed) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP)
        if (changed) prefs.setReminderScheduledHour(hour)
    }

    /** Called by the job when it finishes: queue tomorrow's run after this one. */
    fun scheduleNext(hour: Int) = enqueue(hour, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(hour: Int, policy: ExistingWorkPolicy) {
        val delay = NoSpendRepository.delayUntilNext(ZonedDateTime.now(env.clock), hour)
        val request = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(REMINDER, policy, request)
    }

    private suspend fun cancel() {
        work.cancelUniqueWork(REMINDER)
        prefs.setReminderScheduledHour(null)
    }

    private companion object {
        const val REMINDER = "daily-reminder"
    }
}

/**
 * Runs once a day at the reminder time: asks "did you miss an expense?" when nothing is noted for
 * today and the person hasn't said it was a no-spend day. Works offline and for guests. Also puts
 * the quick-add notification back if it was swiped away, then queues tomorrow's run.
 */
@HiltWorker
class DailyReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val prefs: UserPreferencesRepository,
    private val noSpend: NoSpendRepository,
    private val notifier: EngagementNotifier,
    private val scheduler: EngagementScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = prefs.engagement.first()
        if (!settings.dailyReminder) return Result.success()
        try {
            if (settings.quickAdd) notifier.showQuickAdd()
            val today = noSpend.today()
            if (prefs.onboardingDone.first() && noSpend.needsReminder(today)) notifier.showReminder(today)
        } finally {
            scheduler.scheduleNext(settings.reminderHour)
        }
        return Result.success()
    }
}
