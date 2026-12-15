package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.network.ServerAddress
import com.vbm.money.tracker.core.network.normalizeServerAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import javax.inject.Inject
import javax.inject.Singleton

/** The person's server address if they set one, otherwise the build's default. */
@Singleton
class ServerAddressSource @Inject constructor(
    private val prefs: UserPreferencesRepository,
    private val defaults: BuildDefaults,
    @ApplicationScope scope: CoroutineScope,
) : ServerAddress {
    /** What the person typed, or null when they use the default. */
    val custom: Flow<String?> = prefs.serverAddress

    val address: StateFlow<HttpUrl?> = prefs.serverAddress
        .map { resolve(it) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private fun resolve(custom: String?): HttpUrl? =
        normalizeServerAddress(custom ?: "") ?: normalizeServerAddress(defaults.defaultServerAddress)

    // OkHttp calls this on its own threads, so blocking for the first read is fine.
    override fun current(): HttpUrl? = address.value ?: runBlocking { resolve(prefs.serverAddress.first()) }

    /** Saves a typed address. Returns false when it isn't a valid http or https address. */
    suspend fun set(text: String?): Boolean {
        if (text.isNullOrBlank()) {
            prefs.setServerAddress(null)
            return true
        }
        val url = normalizeServerAddress(text) ?: return false
        prefs.setServerAddress(url.toString())
        return true
    }
}
