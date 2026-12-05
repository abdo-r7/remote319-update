package com.noor.launcher.feature.controlcenter

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.BrightnessCurve
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.Switches
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.controls.Volume
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.system.SystemAction
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeDeviceControls
import com.noor.launcher.core.testing.FakeGestureService
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeMediaControls
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeTorch
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ControlCenterViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val camera = testApp("com.phone.camera", "Camera")
    private val calculator = testApp("com.phone.calculator", "Calculator")
    private val music = testApp("com.example.music", "Music")

    private val controls = FakeDeviceControls()
    private val torch = FakeTorch()
    private val media = FakeMediaControls()
    private val apps = FakeAppsRepository(listOf(camera, calculator, music))
    private val hidden = FakeHiddenAppsRepository()
    private val actions = FakeAppActions()
    private val gestureService = FakeGestureService()
    private val hijri = JavaTimeHijriConverter()

    private fun viewModel(settings: FakeSettingsRepository = FakeSettingsRepository()) = ControlCenterViewModel(
        controls = controls,
        torch = torch,
        media = media,
        prayers = PrayerRepository(settings, FakeTimeSource(), PrayerTimesCalculator(hijri), hijri),
        apps = apps,
        hidden = hidden,
        settings = settings,
        defaultApps = FakeDefaultAppsResolver(controlCenter = listOf(camera.packageName, calculator.packageName)),
        appActions = actions,
        gestureService = gestureService,
        io = Dispatchers.Unconfined,
    )

    @Test
    fun `the panel shows the phone's state, read afresh each time it opens`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.onShown()
            val state = awaitUntil { it.quickApps.isNotEmpty() }
            assertThat(state.volume).isEqualTo(Volume(index = 7, max = 15))
            assertThat(state.torch.available).isTrue()
            assertThat(state.prayer).isEqualTo(PrayerState.NeedsLocation)
            assertThat(state.quickApps).containsExactly(camera, calculator).inOrder()
            assertThat(controls.refreshes).isEqualTo(1)

            controls.switchesState.value = Switches(location = true, batterySaver = true)
            assertThat(awaitUntil { it.switches.location }.switches.batterySaver).isTrue()
        }
    }

    @Test
    fun `brightness follows the slider on Android's curve, only with access`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.brightness.canWrite }
            assertThat(vm.setBrightness(0.5f)).isTrue()
            assertThat(awaitUntil { it.brightness.level == BrightnessCurve.level(0.5f) }.brightness.level).isEqualTo(22)

            controls.brightnessState.value = Brightness(level = 100, canWrite = false)
            awaitUntil { !it.brightness.canWrite }
            assertThat(vm.setBrightness(1f)).isFalse()
            assertThat(controls.brightnessState.value.level).isEqualTo(100)
        }
    }

    @Test
    fun `volume follows the slider within the stream's range, unless it is fixed`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.volume.max == 15 }
            assertThat(vm.setVolume(1f)).isTrue()
            awaitUntil { it.volume.index == 15 }
            assertThat(vm.setVolume(0.2f)).isTrue()
            awaitUntil { it.volume.index == 3 }

            controls.volumeState.value = Volume(index = 10, max = 15, fixed = true)
            awaitUntil { it.volume.fixed }
            assertThat(vm.setVolume(0f)).isFalse()
            assertThat(controls.volumeState.value.index).isEqualTo(10)
        }
    }

    @Test
    fun `the flashlight switches, and says no when the camera is busy`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.torch.available }
            assertThat(vm.toggleTorch()).isTrue()
            awaitUntil { it.torch.on }
            assertThat(vm.toggleTorch()).isTrue()
            awaitUntil { !it.torch.on }

            torch.torch.value = TorchState(present = true, available = false)
            awaitUntil { !it.torch.available }
            assertThat(vm.toggleTorch()).isFalse()
        }
    }

    @Test
    fun `rotation lock and dark theme switch where Android lets them, and say so where not`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.brightness.canWrite }
            assertThat(vm.toggleRotationLock()).isTrue()
            awaitUntil { it.switches.rotationLocked }

            // The fake's dark theme is Android's to switch, as on most phones: the caller opens its page.
            assertThat(vm.toggleDarkTheme()).isFalse()
            controls.darkThemeSwitchable = true
            assertThat(vm.toggleDarkTheme()).isTrue()
            awaitUntil { it.switches.darkTheme }

            controls.brightnessState.value = Brightness(canWrite = false)
            awaitUntil { !it.brightness.canWrite }
            assertThat(vm.toggleRotationLock()).isFalse()
        }
    }

    @Test
    fun `media buttons reach the player, and the playing app is named`() = runTest {
        media.now.value = NowPlaying(detailed = true, playing = false, title = "Surah Al-Mulk", appPackage = music.packageName)
        val vm = viewModel()
        vm.uiState.test {
            vm.onShown()
            assertThat(awaitUntil { it.mediaApp != null }.mediaApp).isEqualTo("Music")
            vm.media(MediaCommand.PLAY_PAUSE)
            awaitUntil { it.media.playing }
            vm.media(MediaCommand.NEXT)
            assertThat(media.sent).containsExactly(MediaCommand.PLAY_PAUSE, MediaCommand.NEXT).inOrder()
        }
    }

    @Test
    fun `the player opens as its app, so a locked player asks first`() = runTest {
        media.now.value = NowPlaying(detailed = true, playing = true, title = "Surah Al-Mulk", appPackage = music.packageName)
        val vm = viewModel()
        vm.uiState.test {
            vm.onShown()
            awaitUntil { it.mediaAppKey != null }
            // Through NOOR's app launcher, where the lock stands; never the player's own intent.
            assertThat(vm.launchPlayer(null, null)).isTrue()
            assertThat(actions.launched).containsExactly(music.key)

            // A player that isn't one of NOOR's apps can't be locked: the caller opens its intent.
            media.now.value = NowPlaying(detailed = true, playing = true, title = "Radio", appPackage = "sample.not.installed")
            awaitUntil { it.media.title == "Radio" && it.mediaAppKey == null }
            assertThat(vm.launchPlayer(null, null)).isNull()
        }
    }

    @Test
    fun `quick apps are the user's own once chosen, and open from the panel`() = runTest {
        val settings = FakeSettingsRepository(NoorSettings(controlCenter = ControlCenterSettings(quickApps = listOf(music.key))))
        val vm = viewModel(settings)
        vm.uiState.test {
            vm.onShown()
            assertThat(awaitUntil { it.quickApps.isNotEmpty() }.quickApps).containsExactly(music)
            assertThat(vm.launch(music, null, null)).isTrue()
            assertThat(actions.launched).containsExactly(music.key)

            hidden.hide(music.key)
            awaitUntil { it.quickApps.isEmpty() }
        }
    }

    @Test
    fun `Android's own Quick Settings are offered only with the gesture service on`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitItem().gestureServiceOn).isFalse()
            assertThat(vm.openSystemQuickSettings()).isFalse()
            gestureService.on = true
            awaitUntil { it.gestureServiceOn }
            assertThat(vm.openSystemQuickSettings()).isTrue()
            assertThat(gestureService.performed).containsExactly(SystemAction.QUICK_SETTINGS)
        }
    }
}
