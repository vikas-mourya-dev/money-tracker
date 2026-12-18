package com.vbm.money.tracker

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.ui.KeepQuickAddDialog
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.vbm.money.tracker.core.data.SyncScheduler
import kotlinx.coroutines.launch
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.designsystem.theme.isDark
import com.vbm.money.tracker.ui.LockScreen
import com.vbm.money.tracker.ui.MoneyTrackerApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// A FragmentActivity because the fingerprint prompt (BiometricPrompt) is shown as a fragment.
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val viewModel: MainActivityViewModel by viewModels()

    @Inject lateinit var appLock: AppLock

    @Inject lateinit var syncScheduler: SyncScheduler

    @Inject lateinit var engagement: EngagementScheduler

    @Inject lateinit var notifier: EngagementNotifier

    /** + Expense or + Income tapped in a notification; opens the add form once the app is unlocked. */
    private var quickAdd by mutableStateOf<TransactionType?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { engagement.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash until saved appearance and the lock state are read, so the first frame is right.
        splash.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading || appLock.locked.value == null }
        enableEdgeToEdge()
        handleAlertTap(intent)
        handleQuickAdd(intent)
        // Exact 5 and 10 minute syncs while the app is on screen; background work can't go below 15.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { syncScheduler.runWhileOpen() } }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val locked by appLock.locked.collectAsStateWithLifecycle()
            val ready = state as? MainUiState.Ready ?: return@setContent
            val appearance = ready.appearance
            val dark = appearance.isDark()
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose {}
            }
            // With the app lock on, hide the app's content in recent apps and screenshots.
            DisposableEffect(ready.appLockOn) {
                if (ready.appLockOn) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose {}
            }
            MoneyTrackerTheme(appearance = appearance, darkTheme = dark) {
                // Read once: finishing onboarding navigates on its own, it must not rebuild the graph.
                val startOnboarding = remember { ready.showOnboarding }
                val startGuestChoice = remember { ready.showGuestDataChoice }
                val isLocked = locked == true
                Box {
                    // The app stays composed under the lock so it comes back where the person left it.
                    Box(if (isLocked) Modifier.clearAndSetSemantics {} else Modifier) {
                        MoneyTrackerApp(
                            startWithOnboarding = startOnboarding,
                            startWithGuestDataChoice = startGuestChoice,
                            googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
                            quickAdd = quickAdd.takeIf { !isLocked },
                            onQuickAddHandled = { quickAdd = null },
                        )
                    }
                    if (ready.askQuickAdd && !ready.showOnboarding && !isLocked) {
                        KeepQuickAddDialog(
                            onKeep = {
                                viewModel.keepQuickAdd(true)
                                if (Build.VERSION.SDK_INT >= 33 && !notifier.canPost()) {
                                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onNo = { viewModel.keepQuickAdd(false) },
                        )
                    }
                    if (isLocked) {
                        LockScreen(onUnlock = ::authenticate)
                        LaunchedEffect(Unit) { authenticate() }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Android 14 lets people swipe the quick-add notification away; opening the app brings it back.
        engagement.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAlertTap(intent)
        handleQuickAdd(intent)
    }

    private fun handleQuickAdd(intent: Intent?) {
        if (intent?.getBooleanExtra(EngagementNotifier.EXTRA_FROM_REMINDER, false) == true) {
            intent.removeExtra(EngagementNotifier.EXTRA_FROM_REMINDER)
            notifier.cancelReminder()
        }
        val type = intent?.getStringExtra(EngagementNotifier.EXTRA_QUICK_ADD) ?: return
        intent.removeExtra(EngagementNotifier.EXTRA_QUICK_ADD)
        quickAdd = TransactionType.entries.firstOrNull { it.name == type }
    }

    private fun handleAlertTap(intent: Intent?) {
        val id = intent?.getStringExtra(SystemAlertPresenter.EXTRA_ALERT_ID) ?: return
        intent.removeExtra(SystemAlertPresenter.EXTRA_ALERT_ID)
        viewModel.alertOpened(id)
    }

    private fun authenticate() {
        if (appLock.authenticating) return
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        // The screen lock was removed since the app lock was turned on: there is nothing to check against.
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            appLock.unlock()
            return
        }
        appLock.authenticating = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = appLock.unlock()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Cancelled or too many tries: stay locked; the Unlock button asks again.
                    appLock.authenticating = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_prompt_title))
                .setAllowedAuthenticators(allowed)
                .build(),
        )
    }
}
