package com.noor.launcher.feature.home

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.HomeSettings
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeHomeLayoutRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val phone = testApp("com.android.dialer", "الهاتف", isSystem = true)
    private val messages = testApp("com.google.android.apps.messaging", "الرسائل", isSystem = true)
    private val browser = testApp("com.android.chrome", "Chrome", isSystem = true)
    private val camera = testApp("com.android.camera", "الكاميرا", isSystem = true)
    private val quran = testApp("com.quran.labs.androidquran", "القرآن")
    private val whatsapp = testApp("com.whatsapp", "واتساب")
    private val workMail = testApp("com.google.android.gm", "Gmail", userSerial = 10)
    private val all = listOf(phone, messages, browser, camera, quran, whatsapp, workMail)

    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val time = FakeTimeSource()
    private val hijri = JavaTimeHijriConverter()
    private val apps = FakeAppsRepository(all)
    private val layout = FakeHomeLayoutRepository()
    private val hidden = FakeHiddenAppsRepository()
    private val usage = FakeUsageRepository()
    private val actions = FakeAppActions()

    private fun viewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        dockPackages: List<String> = listOf(phone, messages, browser, camera).map(LauncherApp::packageName),
    ) = HomeViewModel(
        settingsRepository = settings,
        apps = apps,
        layout = layout,
        hidden = hidden,
        usage = usage,
        prayerRepository = PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri),
        time = time,
        hijri = hijri,
        defaultApps = FakeDefaultAppsResolver(dockPackages),
        defaultHome = FakeDefaultHomeManager(),
        appActions = actions,
        grid = HomeGrid(),
    )

    @Test
    fun `first run fills the dock with the phone's default apps, once`() = runTest {
        val settings = FakeSettingsRepository()
        val vm = viewModel(settings)
        vm.uiState.test {
            val state = awaitUntil { it.dock.size == 4 }
            assertThat(state.dock.map { it.app }).containsExactly(phone, messages, browser, camera).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(settings.current.home.layoutSeeded).isTrue()
    }

    @Test
    fun `an emptied layout is never re-seeded`() = runTest {
        val settings = FakeSettingsRepository(NoorSettings(home = HomeSettings(layoutSeeded = true)))
        val vm = viewModel(settings)
        vm.uiState.test {
            val state = awaitUntil { !it.isLoading }
            assertThat(state.dock).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(layout.snapshot).isEmpty()
    }

    @Test
    fun `work profile copies are not used for the default dock`() = runTest {
        val vm = viewModel(dockPackages = listOf(workMail.packageName, phone.packageName))
        vm.uiState.test {
            val state = awaitUntil { it.dock.isNotEmpty() }
            assertThat(state.dock.map { it.app }).containsExactly(phone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `apps added to home flow into pages of the measured capacity`() = runTest {
        val vm = viewModel()
        vm.setPageCapacity(2)
        listOf(quran, whatsapp, workMail).forEach { vm.addToHome(it) }
        vm.uiState.test {
            val state = awaitUntil { it.pages.flatten().size == 3 }
            assertThat(state.pages.map { page -> page.map { (it as HomeEntry.App).app } })
                .containsExactly(listOf(quran, whatsapp), listOf(workMail)).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `hidden apps disappear from dock and pages`() = runTest {
        val vm = viewModel()
        vm.addToHome(quran)
        vm.hide(phone)
        vm.hide(quran)
        vm.uiState.test {
            val state = awaitUntil { it.dock.size == 3 }
            assertThat(state.dock.map { it.app }).doesNotContain(phone)
            assertThat(state.pages).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a full dock and a failed launch are reported`() = runTest {
        val vm = viewModel()
        vm.homeEvents.test {
            vm.uiState.test {
                awaitUntil { it.dock.size == 4 }
                cancelAndIgnoreRemainingEvents()
            }
            vm.addToDock(quran)
            assertThat(awaitItem()).isEqualTo(HomeEvent.DockFull)

            actions.launchSucceeds = false
            vm.launch(whatsapp, null, null)
            assertThat(awaitItem()).isEqualTo(HomeEvent.LaunchFailed(whatsapp.label))
        }
    }

    @Test
    fun `suggestions respect the privacy switch and skip dock apps`() = runTest {
        usage.setSuggestions(listOf(phone.key, quran.key, whatsapp.key))
        val on = viewModel()
        on.uiState.test {
            val state = awaitUntil { it.dock.size == 4 && it.suggestions.isNotEmpty() }
            assertThat(state.suggestions).containsExactly(quran, whatsapp).inOrder()
            cancelAndIgnoreRemainingEvents()
        }

        val off = viewModel(FakeSettingsRepository(NoorSettings(privacy = PrivacySettings(recordUsageForSuggestions = false))))
        off.uiState.test {
            val state = awaitUntil { !it.isLoading }
            assertThat(state.suggestions).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `prayer card asks for a location, then shows real times`() = runTest {
        val settings = FakeSettingsRepository()
        val vm = viewModel(settings)
        vm.uiState.test {
            assertThat(awaitUntil { !it.isLoading }.prayer).isEqualTo(PrayerState.NeedsLocation)
            settings.update { it.copy(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)) }
            val ready = awaitUntil { it.prayer is PrayerState.Ready }.prayer as PrayerState.Ready
            assertThat(ready.next.prayer).isEqualTo(Prayer.DHUHR)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the Hijri date is shown even before a location is set`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val hijri = awaitUntil { !it.isLoading }.hijri!!
            assertThat(hijri.year).isEqualTo(1448)
            assertThat(hijri.month).isEqualTo(6)
            assertThat(hijri.day).isEqualTo(23)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
