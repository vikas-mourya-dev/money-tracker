package com.vbm.money.tracker

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.designsystem.theme.isDark
import com.vbm.money.tracker.ui.MoneyTrackerApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash only until saved appearance is read, so the first frame has the right theme.
        splash.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading }
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val ready = state as? MainUiState.Ready ?: return@setContent
            val appearance = ready.appearance
            val dark = appearance.isDark()
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose {}
            }
            MoneyTrackerTheme(appearance = appearance, darkTheme = dark) {
                // Read once: finishing onboarding navigates on its own, it must not rebuild the graph.
                val startOnboarding = remember { ready.showOnboarding }
                val startGuestChoice = remember { ready.showGuestDataChoice }
                MoneyTrackerApp(
                    startWithOnboarding = startOnboarding,
                    startWithGuestDataChoice = startGuestChoice,
                    googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
                )
            }
        }
    }
}
