package com.vbm.money.tracker.core.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.SessionStore
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.SyncFrequency
import com.vbm.money.tracker.core.network.ApiError
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps WorkManager in step with the session and the person's sync setting ([SyncFrequency]).
 * Real time: a sync runs a few seconds after each change and once an hour for other phones'
 * changes. A timer setting: background work at that interval (at least 15 minutes, Android's
 * floor) and, while the app is open, an exact timer for 5 and 10 minutes. Manual: only "Sync now".
 * Guests never sync.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionStore,
    private val prefs: UserPreferencesRepository,
    private val db: MoneyDatabase,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val work get() = WorkManager.getInstance(context)

    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            // Phones from before the setting had an hourly job under another name.
            work.cancelUniqueWork(OLD_PERIODIC)
            combine(
                sessions.session, prefs.guestDataChoicePending, db.outboxDao().observePendingCount(), prefs.syncFrequency,
            ) { s, choosing, pending, frequency -> State(s != null, choosing, pending, frequency) }
                .distinctUntilChanged()
                .debounce(CHANGE_DELAY_MS)
                .collect { state ->
                    when {
                        !state.signedIn -> {
                            work.cancelUniqueWork(NOW)
                            cancelPeriodic()
                        }
                        // Nothing goes up until the person decides what to do with their guest data.
                        state.choosing -> Unit
                        state.frequency == SyncFrequency.MANUAL -> cancelPeriodic()
                        else -> {
                            schedulePeriodic(state.frequency)
                            if (state.frequency == SyncFrequency.REAL_TIME && state.pending > 0) syncNow(expedited = false)
                        }
                    }
                }
        }
    }

    fun syncNow(expedited: Boolean = true) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .apply { if (expedited) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
            .build()
        work.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * While the app is open: for 5 and 10 minutes, which background work can't do, sync on an
     * exact timer. Call from the activity while it is started; it returns when cancelled.
     */
    suspend fun runWhileOpen() {
        prefs.syncFrequency.collectLatest { frequency ->
            if (frequency.minutes in 1 until MIN_BACKGROUND_MINUTES) {
                while (true) {
                    delay(frequency.minutes * 60_000)
                    if (sessions.current() != null && !prefs.guestDataChoicePending.first()) syncNow(expedited = false)
                }
            }
        }
    }

    private fun schedulePeriodic(frequency: SyncFrequency) {
        val minutes = if (frequency == SyncFrequency.REAL_TIME) 60 else maxOf(frequency.minutes, MIN_BACKGROUND_MINUTES)
        val request = PeriodicWorkRequestBuilder<SyncWorker>(minutes, TimeUnit.MINUTES)
            .setInitialDelay(minutes, TimeUnit.MINUTES)
            .setConstraints(connected)
            .build()
        // UPDATE takes a new interval without losing the job; the same interval keeps its timing.
        if (scheduledMinutes != minutes) {
            work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
            scheduledMinutes = minutes
        }
    }

    private var scheduledMinutes: Long? = null

    private fun cancelPeriodic() {
        work.cancelUniqueWork(PERIODIC)
        scheduledMinutes = null
    }

    private data class State(val signedIn: Boolean, val choosing: Boolean, val pending: Int, val frequency: SyncFrequency)

    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private companion object {
        const val NOW = "sync-now"
        const val OLD_PERIODIC = "sync-hourly"
        const val PERIODIC = "sync-periodic"
        const val MIN_BACKGROUND_MINUTES = 15L
        const val CHANGE_DELAY_MS = 3_000L
    }
}

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val engine: SyncEngine,
    private val prefs: UserPreferencesRepository,
    private val alerts: ServerAlerts,
    private val budgets: BudgetRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (prefs.guestDataChoicePending.first()) return Result.success()
        return try {
            val report = engine.sync()
            // Alerts are a bonus on top of sync: a failure here never fails the sync.
            if (report != null) {
                runCatching { budgets.refresh() }
                runCatching { alerts.check() }
            }
            Result.success()
        } catch (e: ApiError.Unreachable) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        } catch (e: ApiError) {
            Result.failure()
        }
    }
}
