package com.noor.launcher.feature.home

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.system.SystemAction
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeShortcutsRepository
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeGestureService
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeHomeLayoutRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeTorch
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.testing.testShortcut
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
    private val shortcuts = FakeShortcutsRepository()
    private val gestureService = FakeGestureService()

    private fun viewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        dockPackages: List<String> = listOf(phone, messages, browser, camera).map(LauncherApp::packageName),
        torch: FakeTorch = FakeTorch(),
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
        shortcuts = shortcuts,
        gestureService = gestureService,
        torch = torch,
    )

    @Test
    fun `actions that need the gesture service ask for it while it is off`() = runTest {
        val vm = viewModel()
        assertThat(vm.performSystemAction(GestureAction.OpenNotifications)).isEqualTo(SystemActionResult.SERVICE_OFF)
        assertThat(gestureService.performed).isEmpty()

        gestureService.on = true
        assertThat(vm.performSystemAction(GestureAction.OpenNotifications)).isEqualTo(SystemActionResult.DONE)
        assertThat(vm.performSystemAction(GestureAction.OpenQuickSettings)).isEqualTo(SystemActionResult.DONE)
        assertThat(vm.performSystemAction(GestureAction.LockScreen)).isEqualTo(SystemActionResult.DONE)
        assertThat(gestureService.performed)
            .containsExactly(SystemAction.NOTIFICATIONS, SystemAction.QUICK_SETTINGS, SystemAction.LOCK_SCREEN).inOrder()
        // Anything else is not the service's to do.
        assertThat(vm.performSystemAction(GestureAction.OpenSearch)).isEqualTo(SystemActionResult.FAILED)
        assertThat(gestureService.performed).hasSize(3)
    }

    @Test
    fun `the flashlight gesture switches it, and says why when it cannot`() = runTest {
        val torch = FakeTorch()
        val vm = viewModel(torch = torch)
        vm.homeEvents.test {
            // viewModelScope runs on the unconfined test dispatcher: each toggle is done on return.
            vm.toggleFlashlight()
            assertThat(torch.torch.value.on).isTrue()
            vm.toggleFlashlight()
            assertThat(torch.torch.value.on).isFalse()

            // Another app holds the camera.
            torch.torch.value = TorchState(present = true, available = false)
            vm.toggleFlashlight()
            assertThat(awaitItem()).isEqualTo(HomeEvent.FlashlightUnavailable(present = true))

            // The phone has no flashlight at all.
            torch.torch.value = TorchState()
            vm.toggleFlashlight()
            assertThat(awaitItem()).isEqualTo(HomeEvent.FlashlightUnavailable(present = false))
        }
    }

    @Test
    fun `a gesture opens its app, and says so when the app is gone`() = runTest {
        val vm = viewModel()
        vm.homeEvents.test {
            vm.launchFromGesture(quran.key)
            assertThat(actions.launched).containsExactly(quran.key)
            vm.launchFromGesture(AppKey("com.removed.app", "com.removed.app.Main", 0))
            assertThat(awaitItem()).isEqualTo(HomeEvent.GestureAppMissing)
            assertThat(actions.launched).containsExactly(quran.key)
        }
    }

    @Test
    fun `deleting a page takes its apps off the home screen only`() = runTest {
        val vm = viewModel()
        vm.setPageCapacity(2)
        listOf(quran, whatsapp, workMail).forEach { vm.addToHome(it) }
        vm.uiState.test {
            val state = awaitUntil { it.pages.flatten().size == 3 }
            vm.removeItems(state.pages.first().map { it.itemId })
            val after = awaitUntil { it.pages.flatten().size == 1 }
            assertThat(after.pages.map { page -> page.map { (it as HomeEntry.App).app } }).containsExactly(listOf(workMail))
            assertThat(after.dock).hasSize(4)
            cancelAndIgnoreRemainingEvents()
        }
        // Still installed, so still in the App Library.
        assertThat(apps.catalog.value.apps).containsAtLeast(quran, whatsapp)
    }

    @Test
    fun `an app's menu offers its shortcuts, and a failed start is reported`() = runTest {
        val newChat = testShortcut(whatsapp, "new", "محادثة جديدة")
        shortcuts.shortcuts = listOf(newChat)
        val vm = viewModel()
        assertThat(vm.shortcutsFor(whatsapp)).containsExactly(newChat)
        assertThat(vm.shortcutsFor(quran)).isEmpty()
        vm.homeEvents.test {
            shortcuts.launchSucceeds = false
            vm.launchShortcut(newChat)
            assertThat(awaitItem()).isEqualTo(HomeEvent.LaunchFailed("محادثة جديدة"))
        }
        shortcuts.available = false
        assertThat(vm.shortcutsFor(whatsapp)).isEmpty()
    }

    @Test
    fun `first run fills the dock with the phone's default apps, once`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val state = awaitUntil { it.dock.size == 4 }
            assertThat(state.dock.map { it.app }).containsExactly(phone, messages, browser, camera).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(layout.firstRunDone).isTrue()
    }

    @Test
    fun `an emptied layout is never re-seeded`() = runTest {
        layout.firstRunDone = true
        val vm = viewModel()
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

    @Test
    fun `a drag's arrangement, folders and renames reach the home state`() = runTest {
        val vm = viewModel(dockPackages = emptyList())
        listOf(quran, whatsapp, browser).forEach { layout.addToHome(it.key, pageCapacity = 24) }
        vm.uiState.test {
            val start = awaitUntil { it.pages.flatten().size == 3 }
            val (q, w, b) = start.pages.single().map { it.itemId }

            vm.arrange(Arrangement(pages = listOf(listOf(b, q), listOf(w)), dock = emptyList()))
            val arranged = awaitUntil { it.pages.size == 2 }
            assertThat(arranged.pages.map { page -> page.map { (it as HomeEntry.App).app } })
                .containsExactly(listOf(browser, quran), listOf(whatsapp)).inOrder()

            vm.merge(draggedId = w, targetId = q, title = "Daily")
            val folder = awaitUntil { state -> state.pages.flatten().any { it is HomeEntry.Folder } }
                .pages.flatten().filterIsInstance<HomeEntry.Folder>().single()
            assertThat(folder.title).isEqualTo("Daily")
            assertThat(folder.apps).containsExactly(quran, whatsapp).inOrder()

            vm.renameFolder(folder.itemId, "  Quran & chats  ")
            assertThat(
                awaitUntil { state -> state.pages.flatten().any { it is HomeEntry.Folder && it.title == "Quran & chats" } },
            ).isNotNull()

            // Moving one app out leaves one inside: the folder turns back into that app.
            vm.moveOutOfFolder(folder.itemId, whatsapp)
            val unwrapped = awaitUntil { state -> state.pages.flatten().none { it is HomeEntry.Folder } }
            assertThat(unwrapped.pages.flatten().map { (it as HomeEntry.App).app }).containsExactly(browser, quran, whatsapp)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
