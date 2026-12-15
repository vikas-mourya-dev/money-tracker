package com.vbm.money.tracker.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val testScope = TestScope(UnconfinedTestDispatcher())

    private fun repository() = AppearanceRepository(
        PreferenceDataStoreFactory.create(scope = testScope.backgroundScope) {
            java.io.File(tmp.root, "settings.preferences_pb")
        },
    )

    @Test
    fun defaultsWhenNothingSaved() = testScope.runTest {
        repository().appearance.test {
            assertEquals(Appearance(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun savesChoices() = testScope.runTest {
        val repo = repository()
        repo.setDynamicColor(true)
        repo.setThemeMode(ThemeMode.DARK)
        repo.setColorTheme(ColorTheme.SUNSET)
        repo.setAmoledBlack(true)
        repo.appearance.test {
            assertEquals(
                Appearance(ThemeMode.DARK, ColorTheme.SUNSET, useDynamicColor = false, amoledBlack = true),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }
}
