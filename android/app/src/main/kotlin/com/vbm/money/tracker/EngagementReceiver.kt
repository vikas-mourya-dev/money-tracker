package com.vbm.money.tracker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vbm.money.tracker.core.data.ApplicationScope
import com.vbm.money.tracker.core.data.NoSpendRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** "No expense today" from the reminder, and putting quick add back after the phone restarts. */
@AndroidEntryPoint
class EngagementReceiver : BroadcastReceiver() {
    @Inject lateinit var noSpend: NoSpendRepository

    @Inject lateinit var notifier: EngagementNotifier

    @Inject lateinit var scheduler: EngagementScheduler

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_NO_SPEND -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        notifier.showPraise(noSpend.markNoSpend())
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> scheduler.refresh()
        }
    }

    companion object {
        const val ACTION_NO_SPEND = "com.vbm.money.tracker.NO_SPEND_TODAY"
    }
}
