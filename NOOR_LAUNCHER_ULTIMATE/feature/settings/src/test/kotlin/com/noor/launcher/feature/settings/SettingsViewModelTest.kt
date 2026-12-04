package com.noor.launcher.feature.settings

import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.ThemeMode
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val quran = testApp("com.quran", "القرآن")
    private val apps = FakeAppsRepository(listOf(quran))
    private val hidden = FakeHiddenAppsRepository()
    private val usage = FakeUsageRepository()
    private val history = FakeSearchHistoryRepository()

    private fun viewModel() = SettingsViewModel(
        settingsRepository = settings,
        locationRepository = LocationRepository(ApplicationProvider.getApplicationContext(), Dispatchers.Unconfined),
        apps = apps,
        hidden = hidden,
        usage = usage,
        searchHistory = history,
        defaultHome = FakeDefaultHomeManager(isDefault = true),
    )

    @Test
    fun `manual coordinates typed in Arabic digits are saved`() = runTest {
        val vm = viewModel()
        vm.settingsEvents.test {
            vm.saveManual("مكة", "٢١٫٤٢٢٥", "39.8262", "Asia/Riyadh")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.LocationSaved("مكة"))
        }
        val location = settings.current.prayer.location!!
        assertThat(location.latitude).isWithin(1e-9).of(21.4225)
        assertThat(location.longitude).isWithin(1e-9).of(39.8262)
        assertThat(location.zoneId).isEqualTo("Asia/Riyadh")
        assertThat(location.source).isEqualTo(LocationSource.MANUAL)
    }

    @Test
    fun `out of range or unknown zone is refused and nothing is saved`() = runTest {
        val vm = viewModel()
        vm.settingsEvents.test {
            vm.saveManual("x", "91", "10", "Asia/Riyadh")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.InvalidInput)
            vm.saveManual("x", "10", "10", "Mars/Olympus")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.InvalidInput)
        }
        assertThat(settings.current.prayer.location).isNull()
    }

    @Test
    fun `cities are searchable and choosing one sets the location and recommends a method`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.loadCities(Locale.ENGLISH)
            vm.onCityQuery("cairo")
            val state = awaitUntil { it.cityQuery == "cairo" && it.cities.isNotEmpty() }
            val cairo = state.cities.first { it.zoneId == "Africa/Cairo" }
            vm.chooseCity(cairo)
            val saved = awaitUntil { it.settings.prayer.location != null }
            assertThat(saved.settings.prayer.location!!.source).isEqualTo(LocationSource.CITY_LIST)
            assertThat(saved.recommendedMethod).isEqualTo(PrayerMethod.EGYPTIAN)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hidden apps can be shown again and histories cleared`() = runTest {
        hidden.hide(quran.key)
        usage.recordLaunch(quran.key)
        history.record("قرآن")
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitUntil { it.hiddenApps.isNotEmpty() }.hiddenApps).containsExactly(quran)
            vm.unhide(quran)
            assertThat(awaitUntil { it.hiddenApps.isEmpty() }.hiddenApps).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
        vm.clearUsage()
        vm.clearSearchHistory()
        assertThat(usage.recentApps(5).first()).isEmpty()
        assertThat(history.recent(5).first()).isEmpty()
    }

    @Test
    fun `settings changes are persisted through the repository`() = runTest {
        val vm = viewModel()
        vm.update { it.copy(appearance = it.appearance.copy(themeMode = ThemeMode.LIGHT)) }
        assertThat(settings.current.appearance.themeMode).isEqualTo(ThemeMode.LIGHT)
        assertThat(settings.current).isNotEqualTo(NoorSettings())
    }
}
