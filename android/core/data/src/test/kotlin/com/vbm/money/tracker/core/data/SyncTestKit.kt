package com.vbm.money.tracker.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vbm.money.tracker.core.datastore.SecretCipher
import com.vbm.money.tracker.core.datastore.SessionStore
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Session
import com.vbm.money.tracker.core.model.SignedInUser
import com.vbm.money.tracker.core.network.BatchResult
import com.vbm.money.tracker.core.network.NetworkModule
import com.vbm.money.tracker.core.network.PullResponse
import com.vbm.money.tracker.core.network.ServerAddress
import com.vbm.money.tracker.core.network.SyncBatch
import com.vbm.money.tracker.core.network.TokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Stores secrets as they are; the Android Keystore isn't available on the JVM. */
class PlainCipher : SecretCipher {
    override fun encrypt(plain: String) = plain
    override fun decrypt(sealed: String) = sealed
}

val TEST_SESSION = Session(
    user = SignedInUser(UUID(1, 1), "asha@example.com", "Asha", emailVerified = true),
    accessToken = "access-1",
    accessExpiresAt = null,
    refreshToken = "refresh-1",
    refreshExpiresAt = null,
)

/** DataStores in a temp folder, a mock backend and the JSON helpers the sync tests share. */
class SyncTestKit {
    val dir: File = Files.createTempDirectory("sync-test").toFile()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val sessions = SessionStore(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "session.preferences_pb") }, PlainCipher())
    val prefs = UserPreferencesRepository(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") })
    val server = MockWebServer().apply { start() }
    val address = object : ServerAddress { override fun current() = server.url("/money-tracker/") }
    val tokens = object : TokenSource {
        override fun accessToken() = "access-1"
        override suspend fun refreshAfter(failed: String): String? = null
    }
    val api = NetworkModule.moneyApi(address, tokens)
    val authApi = NetworkModule.authApi(address)
    private val json = NetworkModule.json

    fun reply(result: BatchResult) = server.enqueue(ok(json.encodeToString(BatchResult.serializer(), result)))

    fun reply(page: PullResponse) = server.enqueue(ok(json.encodeToString(PullResponse.serializer(), page)))

    fun replyRaw(body: String, code: Int = 200) = server.enqueue(ok(body, code))

    fun RecordedRequest.batch(): SyncBatch = json.decodeFromString(SyncBatch.serializer(), body!!.utf8())

    private fun ok(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    fun close() {
        server.close()
        scope.cancel()
        dir.deleteRecursively()
    }
}
