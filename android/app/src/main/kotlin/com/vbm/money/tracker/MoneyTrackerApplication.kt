package com.vbm.money.tracker

import android.app.Application
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.vbm.money.tracker.core.data.AlertPresenter
import com.vbm.money.tracker.core.data.BuildDefaults
import com.vbm.money.tracker.core.data.SyncScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

@HiltAndroidApp
class MoneyTrackerApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var syncScheduler: SyncScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var appLock: AppLock

    @Inject lateinit var engagement: EngagementScheduler

    override fun onCreate() {
        super.onCreate()
        syncScheduler.start()
        appLock.start()
        engagement.start()
    }
}

/** Build-time settings; set moneytracker.serverAddress and moneytracker.googleWebClientId in local.properties. */
@Singleton
class AppBuildDefaults @Inject constructor() : BuildDefaults {
    override val defaultServerAddress: String = BuildConfig.SERVER_ADDRESS
    override val googleWebClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID
    override val deviceName: String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .replaceFirstChar { it.uppercase() }
        .take(120)
    override val appVersion: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    override val deviceDescription: String = "$deviceName, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun buildDefaults(impl: AppBuildDefaults): BuildDefaults

    @Binds abstract fun alertPresenter(impl: SystemAlertPresenter): AlertPresenter
}
