@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.DrivingSettings
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeMediaControls
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.feature.spaces.SpacesRoute
import com.noor.launcher.feature.spaces.SpacesViewModel
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * NOOR's spaces from the real view model: the sample apps (neutral tiles, no real brands), the
 * prayer times NOOR computes for Cairo, and what plays as a test sets it (a drawn cover, no real
 * one). The car app is a sample too: NOOR talks to no car itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class SpacesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val hijri = JavaTimeHijriConverter()
    private val withCairo = NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN))
    private val carArabic = testApp("sample.car", "سيارتي", AppCategory.NAVIGATION_TRAVEL)
    private val carEnglish = testApp("sample.car", "My Car", AppCategory.NAVIGATION_TRAVEL)

    private fun viewModel(
        settings: NoorSettings = withCairo,
        apps: List<LauncherApp> = Shots.sample + carArabic,
        media: FakeMediaControls = FakeMediaControls(),
        defaults: FakeDefaultAppsResolver = FakeDefaultAppsResolver(navigation = "sample.maps", music = "sample.music", voiceAssistant = true),
        hour: Int = 16,
        minute: Int = 22,
        tasks: FakeTasksRepository = FakeTasksRepository(sampleTasks()),
    ): SpacesViewModel {
        val repository = FakeSettingsRepository(settings)
        val time = FakeTimeSource(cairoTime(hour, minute))
        return SpacesViewModel(
            settingsRepository = repository,
            apps = FakeAppsRepository(apps),
            hidden = FakeHiddenAppsRepository(),
            prayers = PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri),
            time = time,
            media = media,
            defaults = defaults,
            appActions = FakeAppActions(),
            tasksRepository = tasks,
            io = Dispatchers.Unconfined,
        )
    }

    /** Everyday tasks, three open and two done (sample text, as the user might write it). */
    private fun sampleTasks(english: Boolean = false): List<NoorTask> {
        val titles = if (english) {
            listOf("Buy bread and milk", "Call Mum", "Pay the electricity bill", "Review the fiqh lesson", "Book the car service")
        } else {
            listOf("شراء الخبز والحليب", "الاتصال بالوالدة", "دفع فاتورة الكهرباء", "مراجعة درس الفقه", "حجز صيانة السيارة")
        }
        return titles.mapIndexed { i, title -> NoorTask(i + 1L, title, done = i >= 3, createdAt = i + 1L) }
    }

    private fun show(start: String?, vm: SpacesViewModel, settings: NoorSettings = withCairo) {
        compose.setContent {
            Themed(settings) {
                SpacesRoute(start = start, onFinish = {}, onOpenIslamic = {}, onOpenSettings = {}, viewModel = vm)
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

    private fun playing(title: String, artist: String) = FakeMediaControls(
        NowPlaying(detailed = true, playing = true, title = title, artist = artist, appPackage = "sample.music", art = artwork()),
        access = true,
    )

    /** The spaces: driving first, then travel, entertainment, the tasks and the night screen. */
    @Test
    fun spaces_hub() {
        show(null, viewModel())
        shot("spaces_hub_ar")
    }

    /** Driving mode as it is used: the phone's maps, the car's app the user picked, a recitation playing. */
    @Test
    fun driving() {
        val settings = withCairo.copy(driving = DrivingSettings(carApp = carArabic.key))
        show("driving", viewModel(settings = settings, media = playing("سورة الكهف", "تلاوة مرتّلة")), settings)
        shot("driving_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun driving_english() {
        val settings = withCairo.copy(driving = DrivingSettings(carApp = carEnglish.key))
        val vm = viewModel(settings = settings, apps = Shots.sampleEnglish + carEnglish, media = playing("Surat Al-Kahf", "Recitation"))
        show("driving", vm, settings)
        shot("driving_en")
    }

    /**
     * A phone with no maps app, no car app picked and no assistant: the buttons ask the user to
     * choose instead of doing nothing, and there is no assistant button at all.
     */
    @Test
    fun driving_first_run() {
        show("driving", viewModel(defaults = FakeDefaultAppsResolver(), apps = Shots.sample.filterNot { it.category == AppCategory.NAVIGATION_TRAVEL }))
        shot("driving_first_run_ar")
    }

    @Test
    fun driving_setup() {
        val settings = withCairo.copy(driving = DrivingSettings(carApp = carArabic.key))
        show("driving_setup", viewModel(settings = settings), settings)
        shot("driving_setup_ar")
    }

    /** Choosing the maps app: the likely ones first, then every app NOOR shows, with a search. */
    @Test
    fun driving_pick_maps() {
        show("pick/navigation", viewModel())
        shot("driving_pick_ar")
    }

    @Test
    fun travel() {
        show("travel", viewModel(hour = 10, minute = 22))
        shot("travel_ar")
    }

    /** Without notification access NOOR can't see what plays: it says so and offers to show it. */
    @Test
    fun entertainment() {
        show("entertainment", viewModel())
        shot("entertainment_ar")
    }

    /** The tasks: how far along the day is, the line for a new one, the open ones, then the done ones. */
    @Test
    fun tasks() {
        show("tasks", viewModel())
        shot("tasks_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun tasks_english() {
        show("tasks", viewModel(apps = Shots.sampleEnglish + carEnglish, tasks = FakeTasksRepository(sampleTasks(english = true))))
        shot("tasks_en")
    }

    /** No tasks yet: the page says what it is for and waits on the new-task line. */
    @Test
    fun tasks_empty() {
        show("tasks", viewModel(tasks = FakeTasksRepository()))
        shot("tasks_empty_ar")
    }

    /**
     * A task just deleted: the bar that puts it back, for a few seconds. The clock is held so the
     * bar's own timeout doesn't run out before the shot.
     */
    @Test
    fun tasks_undo() {
        val vm = viewModel()
        vm.deleteTask(sampleTasks()[1])
        compose.mainClock.autoAdvance = false
        show("tasks", vm)
        compose.mainClock.advanceTimeBy(1_000)
        shot("tasks_undo_ar")
    }
}
