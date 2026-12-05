@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.homeState
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.BrightnessCurve
import com.noor.launcher.core.data.controls.Connectivity
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.Switches
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.controls.Volume
import com.noor.launcher.core.data.controls.WifiState
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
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
import com.noor.launcher.feature.controlcenter.ControlCenterRoute
import com.noor.launcher.feature.controlcenter.ControlCenterViewModel
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.settings.ControlCenterAppsPage
import com.noor.launcher.feature.settings.ControlCenterSettingsPage
import com.noor.launcher.feature.settings.ControlCenterSettingsViewModel
import com.noor.launcher.feature.settings.R as SettingsR
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Control Center over the home screen, from the real view model: the phone's switches as a
 * test sets them (no real device state), the next prayer NOOR computes for Cairo, and the sample
 * apps. Media artwork is a drawn gradient, never a real cover.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class ControlCenterScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val hijri = JavaTimeHijriConverter()
    private val time = FakeTimeSource(cairoTime(10, 22))
    private val settings = NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN))
    private val defaults = listOf("sample.camera", "sample.calc", "sample.calendar")

    private val everyday = FakeDeviceControls(
        connectivity = Connectivity(wifi = WifiState.CONNECTED, mobileData = true, bluetooth = false),
        switches = Switches(location = true),
        brightness = Brightness(level = BrightnessCurve.level(0.62f), canWrite = true),
        volume = Volume(index = 7, max = 15),
    )

    private fun viewModel(
        controls: FakeDeviceControls = everyday,
        media: FakeMediaControls = FakeMediaControls(),
        torch: FakeTorch = FakeTorch(),
        apps: List<LauncherApp> = Shots.sample,
        noor: NoorSettings = settings,
        serviceOn: Boolean = false,
    ): ControlCenterViewModel {
        val repository = FakeSettingsRepository(noor)
        return ControlCenterViewModel(
            controls = controls,
            torch = torch,
            media = media,
            prayers = PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri),
            apps = FakeAppsRepository(apps),
            hidden = FakeHiddenAppsRepository(),
            settings = repository,
            defaultApps = FakeDefaultAppsResolver(controlCenter = defaults),
            appActions = FakeAppActions(),
            gestureService = FakeGestureService(serviceOn),
            io = Dispatchers.Unconfined,
        )
    }

    private fun show(vm: ControlCenterViewModel, apps: List<LauncherApp> = Shots.sample) {
        val home = homeState(cairoTime(10, 22), withLocation = true, apps = apps)
        compose.setContent {
            Themed(settings) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(home, callbacks, 0, covered = true)
                    ControlCenterRoute(open = true, onClose = {}, onOpenSettings = {}, onOpenIslamic = {}, viewModel = vm)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
        compose.assertAccessible(name)
    }

    /** A drawn cover: NOOR's blues, no picture. */
    private fun artwork(): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { bitmap ->
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, 256f, 256f, 0xFF1677FF.toInt(), 0xFF36D9FF.toInt(), Shader.TileMode.CLAMP) }
        Canvas(bitmap).drawRect(0f, 0f, 256f, 256f, paint)
    }

    /** As it first opens: Wi-Fi joined, the next prayer, NOOR's choice of three apps and room for one. */
    @Test
    fun control_center() {
        show(viewModel())
        shot("control_center_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun control_center_english() {
        show(viewModel(apps = Shots.sampleEnglish), apps = Shots.sampleEnglish)
        shot("control_center_en")
    }

    /**
     * With notification access: what plays, its artwork and app; the flashlight, dark theme and
     * rotation lock on; four chosen apps; and, with the gesture service on, Android's own Quick
     * Settings a tap away.
     */
    @Test
    fun control_center_playing() {
        val media = FakeMediaControls(
            NowPlaying(detailed = true, playing = true, title = "سورة الكهف", artist = "تلاوة مرتّلة", appPackage = "sample.music", art = artwork()),
            access = true,
        )
        val controls = FakeDeviceControls(
            connectivity = Connectivity(wifi = WifiState.ON, mobileData = true, bluetooth = true),
            switches = Switches(location = true, darkTheme = true, rotationLocked = true, batterySaver = true),
            brightness = Brightness(level = BrightnessCurve.level(0.35f), auto = true, canWrite = true),
            volume = Volume(index = 11, max = 15),
        )
        val chosen = listOf("camera", "quran", "calc", "notes").map { Shots.app(it).key }
        val vm = viewModel(
            controls = controls,
            media = media,
            torch = FakeTorch(TorchState(present = true, available = true, on = true)),
            noor = settings.copy(controlCenter = ControlCenterSettings(quickApps = chosen)),
            serviceOn = true,
        )
        show(vm)
        shot("control_center_playing_ar")
    }

    /**
     * What NOOR may not do it says: brightness waits for "Modify system settings" (a lock on its
     * slider), the volume is fixed, there is no SIM, and another app holds the camera.
     */
    @Test
    fun control_center_locked() {
        val controls = FakeDeviceControls(
            connectivity = Connectivity(airplane = true, wifi = WifiState.OFF, mobileData = null, bluetooth = false),
            brightness = Brightness(level = BrightnessCurve.level(0.5f), canWrite = false),
            volume = Volume(index = 15, max = 15, fixed = true),
        )
        show(viewModel(controls = controls, torch = FakeTorch(TorchState(present = true, available = false))))
        shot("control_center_locked_ar")
    }

    private fun settingsViewModel(noor: NoorSettings = settings, mediaAccess: Boolean = false) = ControlCenterSettingsViewModel(
        settingsRepository = FakeSettingsRepository(noor),
        apps = FakeAppsRepository(Shots.sample),
        hidden = FakeHiddenAppsRepository(),
        defaultApps = FakeDefaultAppsResolver(controlCenter = defaults),
        controls = FakeDeviceControls(brightness = Brightness(canWrite = false)),
        media = FakeMediaControls(access = mediaAccess),
        io = Dispatchers.Unconfined,
    )

    @Test
    fun settings_page() {
        val vm = settingsViewModel()
        compose.setContent {
            Themed(settings) {
                Column(Modifier.fillMaxSize().background(Noor.colors.background)) {
                    NoorTopBar(context.getString(SettingsR.string.settings_control_center), onBack = {}, backLabel = "رجوع")
                    ControlCenterSettingsPage(onChooseApps = {}, onGestures = {}, viewModel = vm)
                }
            }
        }
        shot("settings_control_center_ar")
    }

    @Test
    fun settings_quick_apps() {
        val chosen = listOf("camera", "quran").map { Shots.app(it).key }
        val vm = settingsViewModel(noor = settings.copy(controlCenter = ControlCenterSettings(quickApps = chosen)))
        compose.setContent {
            Themed(settings) {
                Column(Modifier.fillMaxSize().background(Noor.colors.background)) {
                    NoorTopBar(context.getString(SettingsR.string.cc_settings_quick_apps), onBack = {}, backLabel = "رجوع")
                    ControlCenterAppsPage(viewModel = vm)
                }
            }
        }
        shot("settings_control_center_apps_ar")
    }
}
