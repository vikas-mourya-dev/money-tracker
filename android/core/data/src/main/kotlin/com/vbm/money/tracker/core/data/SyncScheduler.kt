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
import com.vbm.money.tracker.core.network.ApiError
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps WorkManager in step with the session: while signed in, a sync runs a few seconds after
 * each change and once an hour to pick up other devices' changes. Guests never sync.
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
            combine(sessions.session, prefs.guestDataChoicePending, db.outboxDao().observePendingCount()) { s, choosing, pending ->
                Triple(s != null, choosing, pending)
            }
                .distinctUntilChanged()
                .debounce(CHANGE_DELAY_MS)
                .collect { (signedIn, choosing, pending) ->
                    when {
                        !signedIn -> {
                            work.cancelUniqueWork(NOW)
                            work.cancelUniqueWork(PERIODIC)
                        }
                        // Nothing goes up until the person decides what to do with their guest data.
                        choosing -> Unit
                        else -> {
                            schedulePeriodic()
                            if (pending > 0) syncNow(expedited = false)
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

    private fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(connected).build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private companion object {
        const val NOW = "sync-now"
        const val PERIODIC = "sync-hourly"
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
