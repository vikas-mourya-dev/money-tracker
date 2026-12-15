package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.model.TicketKind
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.SupportTicketRequest
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** The contact form: questions, bug reports and feature requests go to the server as tickets. */
@Singleton
class SupportRepository @Inject constructor(
    private val api: MoneyApi,
    private val defaults: BuildDefaults,
    private val sync: SyncEngine,
) {
    /**
     * Sends a ticket. With [includeDiagnostics], adds the sync state and last error, which
     * hold no money data, names or amounts.
     */
    suspend fun send(kind: TicketKind, subject: String, message: String, includeDiagnostics: Boolean): String {
        val logs = if (includeDiagnostics) diagnostics() else null
        val ticket = apiCall {
            api.createTicket(
                SupportTicketRequest(
                    kind = kind.name,
                    subject = subject.trim().take(MAX_SUBJECT),
                    message = message.trim().take(MAX_MESSAGE),
                    appVersion = defaults.appVersion.take(40),
                    device = defaults.deviceDescription.take(120),
                    logs = logs,
                ),
            )
        }
        return ticket.id
    }

    /** What "include diagnostics" sends, shown to the person before they agree. */
    suspend fun diagnostics(): String {
        val s = sync.status.first()
        return buildString {
            appendLine("app=${defaults.appVersion}")
            appendLine("device=${defaults.deviceDescription}")
            appendLine("signedIn=${s.signedIn}")
            appendLine("lastSyncedAt=${s.lastSyncedAt?.let { java.time.Instant.ofEpochMilli(it) }}")
            appendLine("pendingChanges=${s.pending}")
            appendLine("syncProblems=${s.problems}")
            appendLine("lastError=${s.lastError}")
        }.take(MAX_LOGS)
    }

    companion object {
        const val MAX_SUBJECT = 120
        const val MAX_MESSAGE = 4000
        const val MAX_LOGS = 20_000
    }
}
