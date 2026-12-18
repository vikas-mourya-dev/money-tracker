package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.AlertSettings
import com.vbm.money.tracker.core.model.ServerAlert
import com.vbm.money.tracker.core.model.SummaryEmails
import com.vbm.money.tracker.core.model.TicketKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private object TestDefaults : BuildDefaults {
    override val defaultServerAddress = ""
    override val googleWebClientId = ""
    override val deviceName = "Pixel Test"
    override val appVersion = "1.0.0 (10)"
    override val deviceDescription = "Pixel Test, Android 16 (API 36)"
}

private class RecordingPresenter(var allowed: Boolean = true) : AlertPresenter {
    val shown = mutableListOf<ServerAlert>()
    override fun canShow() = allowed
    override fun show(alerts: List<ServerAlert>) {
        shown += alerts
    }
}

private fun authJson(access: String) = """
    {"accessToken":"$access","refreshToken":"refresh-2","tokenType":"Bearer",
     "user":{"id":"00000000-0000-0001-0000-000000000001","email":"asha@example.com","fullName":"Asha","emailVerified":true,"roles":["USER"]}}
""".trimIndent()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AccountFeaturesTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private lateinit var sessions: SessionRepository
    private lateinit var settings: AccountSettingsRepository
    private val env = FakeEnvironment()

    @Before
    fun setUp() = runTest {
        db = inMemoryDb()
        kit = SyncTestKit()
        kit.sessions.save(TEST_SESSION)
        val local = LocalDataRepository(db, kit.prefs)
        sessions = SessionRepository(kit.authApi, kit.sessions, kit.prefs, local, TestDefaults, { error("no sync in this test") }, { AccountCurrency.None }, kit.scope)
        settings = AccountSettingsRepository(kit.api, sessions, TestDefaults)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    private fun alertsPage(vararg items: String) = """{"items":[${items.joinToString(",")}],"page":0,"size":30,"totalItems":${items.size},"totalPages":1}"""

    private fun alert(id: String, createdAt: String, readAt: String? = null) =
        """{"id":"$id","type":"BUDGET_ALERT","data":{"budgetName":"Food","percent":82,"spent":"4100","limit":"5000"},"createdAt":"$createdAt","readAt":${readAt?.let { "\"$it\"" }}}"""

    @Test
    fun alertsShowOnceAndOnlyNewUnreadOnes() = runTest {
        val presenter = RecordingPresenter()
        val alerts = ServerAlerts(kit.api, kit.prefs, presenter)

        // First check after sign-in: remember where the list is, show nothing old.
        kit.replyRaw(alertsPage(alert("a1", "2026-12-14T10:00:00Z")))
        assertEquals(0, alerts.check())

        kit.replyRaw(
            alertsPage(
                alert("a3", "2026-12-15T09:00:00Z"),
                alert("a2", "2026-12-15T08:00:00Z", readAt = "2026-12-15T08:05:00Z"),
                alert("a1", "2026-12-14T10:00:00Z"),
            ),
        )
        assertEquals(1, alerts.check())
        assertEquals(listOf("a3"), presenter.shown.map { it.id })
        assertEquals("Food", presenter.shown.single().data["budgetName"])
        assertEquals("82", presenter.shown.single().data["percent"])

        // Nothing new: nothing shown again.
        kit.replyRaw(alertsPage(alert("a3", "2026-12-15T09:00:00Z")))
        assertEquals(0, alerts.check())
        assertEquals(1, presenter.shown.size)
    }

    @Test
    fun alertsStayQuietWhenTurnedOffOrNotAllowed() = runTest {
        val presenter = RecordingPresenter(allowed = false)
        val alerts = ServerAlerts(kit.api, kit.prefs, presenter)
        kit.prefs.setLastAlertSeen("2026-12-01T00:00:00Z")
        kit.replyRaw(alertsPage(alert("a1", "2026-12-15T09:00:00Z")))
        assertEquals(0, alerts.check())

        presenter.allowed = true
        kit.prefs.setPhoneNotifications(false)
        kit.replyRaw(alertsPage(alert("a2", "2026-12-15T10:00:00Z")))
        assertEquals(0, alerts.check())
        assertTrue(presenter.shown.isEmpty())
        // Still moves the marker, so turning notifications on later doesn't replay old alerts.
        assertEquals("2026-12-15T10:00:00Z", kit.prefs.lastAlertSeen.first())
    }

    @Test
    fun changingThePasswordKeepsTheNewTokens() = runTest {
        kit.replyRaw(authJson("access-2"))

        settings.changePassword("old-secret", "new-secret-1")

        val body = Json.parseToJsonElement(kit.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("old-secret", body["currentPassword"]!!.jsonPrimitive.content)
        assertEquals("new-secret-1", body["newPassword"]!!.jsonPrimitive.content)
        assertEquals("access-2", kit.sessions.current()!!.accessToken)
        assertEquals("refresh-2", kit.sessions.current()!!.refreshToken)
    }

    @Test
    fun deletingTheAccountClearsThePhone() = runTest {
        AccountRepository(db, env, FakeAccountMode(guest = false)).create("Cash", AccountType.CASH, 0)
        kit.replyRaw("", code = 204)

        settings.deleteAccount(password = "secret-pass", confirm = null)

        val request = kit.server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/money-tracker/api/v1/me", request.target)
        assertNull(kit.sessions.current())
        assertEquals(0, db.syncDao().countAccounts())
        assertTrue(!kit.prefs.onboardingDone.first())
    }

    @Test
    fun alertSettingsTravelInRupees() = runTest {
        kit.replyRaw(
            """{"notifyBudgetAlerts":false,"notifyLargeTransactionAbove":5000.50,"notifyLowBalance":false,"notifyNewDeviceLogin":true,"summaryEmailFrequency":"WEEKLY"}""",
        )
        val read = settings.alerts()
        assertEquals(AlertSettings(budgetAlerts = false, largeTransactionAbove = 500_050, newDeviceSignIn = true, summaryEmails = SummaryEmails.WEEKLY), read)

        kit.replyRaw("""{"notifyBudgetAlerts":true,"notifyLargeTransactionAbove":null,"summaryEmailFrequency":"MONTHLY"}""")
        settings.updateAlerts(read.copy(budgetAlerts = true, largeTransactionAbove = 1_000_000, summaryEmails = SummaryEmails.MONTHLY))
        kit.server.takeRequest()
        val body = Json.parseToJsonElement(kit.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("10000.0", body["notifyLargeTransactionAbove"]!!.jsonPrimitive.content)
        assertEquals("MONTHLY", body["summaryEmailFrequency"]!!.jsonPrimitive.content)
    }

    @Test
    fun supportTicketsCarryDiagnosticsOnlyWhenAsked() = runTest {
        val accounts = AccountRepository(db, env, FakeAccountMode(guest = false))
        val engine = SyncEngine(db, kit.api, kit.sessions, env, accounts, kit.prefs)
        val support = SupportRepository(kit.api, TestDefaults, engine)
        kit.replyRaw("""{"id":"7f1c2a90-0000-0000-0000-000000000000","createdAt":"2026-12-15T09:00:00Z"}""", code = 201)
        kit.replyRaw("""{"id":"8f1c2a90-0000-0000-0000-000000000000","createdAt":"2026-12-15T09:01:00Z"}""", code = 201)

        assertEquals("7f1c2a90-0000-0000-0000-000000000000", support.send(TicketKind.BUG, " Crash ", "It closes when I add a source", true))
        support.send(TicketKind.QUESTION, "Hi", "How do transfers work?", false)

        val first = kit.server.takeRequest()
        assertEquals("/money-tracker/api/v1/support/tickets", first.target)
        val withLogs = Json.parseToJsonElement(first.body!!.utf8()).jsonObject
        val without = Json.parseToJsonElement(kit.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(kotlinx.serialization.json.JsonNull, without["logs"])
        assertEquals("BUG", withLogs["kind"]!!.jsonPrimitive.content)
        assertEquals("Crash", withLogs["subject"]!!.jsonPrimitive.content)
        assertEquals("1.0.0 (10)", withLogs["appVersion"]!!.jsonPrimitive.content)
        assertTrue(withLogs["logs"]!!.jsonPrimitive.content.contains("pendingChanges="))
    }
}
