package com.vbm.money.tracker

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vbm.money.tracker.core.data.ApplicationScope
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.AppLockSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides when the app is locked: at a cold start, and after it sat in the background longer
 * than the person chose. Turning the lock on doesn't lock the app straight away.
 */
@Singleton
class AppLock @Inject constructor(
    private val prefs: UserPreferencesRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    private val state = MutableStateFlow<Boolean?>(null)

    /** Null until the saved setting is read; the splash screen stays up until then. */
    val locked: StateFlow<Boolean?> = state

    @Volatile private var settings = AppLockSettings()

    private var backgroundedAt: Long? = null

    /** True while the system's own fingerprint or PIN screen is up, which also sends the app to the background. */
    @Volatile var authenticating = false

    fun start() {
        scope.launch {
            settings = prefs.appLock.first()
            state.value = settings.enabled
            prefs.appLock.collect { now ->
                settings = now
                if (!now.enabled) state.value = false
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        if (!authenticating) backgroundedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart(owner: LifecycleOwner) {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        if (authenticating || !settings.enabled) return
        if (SystemClock.elapsedRealtime() - since >= settings.afterSeconds * 1000L) state.value = true
    }

    fun unlock() {
        authenticating = false
        state.value = false
    }
}
