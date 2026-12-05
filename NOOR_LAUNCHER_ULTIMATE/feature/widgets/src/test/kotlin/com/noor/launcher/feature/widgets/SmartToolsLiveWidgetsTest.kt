package com.noor.launcher.feature.widgets

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeMediaControls
import com.noor.launcher.core.testing.FakeNextAlarm
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tasks and music widgets from the view model: their sources are read only while a widget
 * shows them, a task ticked on the widget is done a moment later (even when Smart Tools closes
 * meanwhile), the music buttons reach the phone's media session, and a tap opens the app that
 * plays, or else the phone's music app, through NOOR's own actions (so a locked app asks first).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartToolsLiveWidgetsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val tasksWidget = SmartWidget.Noor(1, NoorWidgetKind.TASKS, WidgetSize.MEDIUM)
    private val musicWidget = SmartWidget.Noor(2, NoorWidgetKind.MUSIC, WidgetSize.MEDIUM)
    private val clockWidget = SmartWidget.Noor(3, NoorWidgetKind.CLOCK, WidgetSize.SMALL)
    private val music = testApp("com.example.music", "Music")
    private val workMusic = testApp("com.example.music", "Music", userSerial = 10)
    private val actions = FakeAppActions()
    private val hijri = JavaTimeHijriConverter()

    private fun viewModel(
        widgets: List<SmartWidget>,
        tasks: FakeTasksRepository = FakeTasksRepository(),
        media: FakeMediaControls = FakeMediaControls(),
        defaults: FakeDefaultAppsResolver = FakeDefaultAppsResolver(),
        appScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    ): SmartToolsViewModel {
        val settings = FakeSettingsRepository()
        val time = FakeTimeSource()
        return SmartToolsViewModel(
            tools = FakeSmartToolsRepository(widgets),
            host = FakeWidgetHost(),
            settingsRepository = settings,
            prayerRepository = PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri),
            quran = NoQuran,
            tasbih = NoTasbih,
            hijri = hijri,
            time = time,
            battery = FakeBatteryStatus(),
            alarms = FakeNextAlarm(),
            apps = FakeAppsRepository(listOf(workMusic, music)),
            appActions = actions,
            lock = FakeAppLock(),
            tasksRepository = tasks,
            media = media,
            defaults = defaults,
            appScope = appScope,
            io = Dispatchers.Unconfined,
        )
    }

    @Test
    fun `tasks and what plays are read only while their widget shows`() = runTest {
        val tasks = FakeTasksRepository(listOf(NoorTask(1, "شراء الخبز", done = false, createdAt = 1)))
        val media = FakeMediaControls(NowPlaying(detailed = true, playing = true, title = "نسيم"), access = true)
        val vm = viewModel(listOf(clockWidget), tasks = tasks, media = media)
        vm.uiState.test {
            val state = awaitUntil { it.loaded }
            assertThat(state.tasks).isNull()
            assertThat(state.media).isNull()
            cancelAndIgnoreRemainingEvents()
        }

        val shown = viewModel(listOf(tasksWidget, musicWidget), tasks = tasks, media = media)
        shown.uiState.test {
            val state = awaitUntil { it.tasks != null && it.media != null }
            assertThat(state.tasks!!.map { it.title }).containsExactly("شراء الخبز")
            assertThat(state.media!!.title).isEqualTo("نسيم")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a task ticked on the widget is done a moment later, even after Smart Tools closes`() = runTest {
        val tasks = FakeTasksRepository(listOf(NoorTask(1, "شراء الخبز", done = false, createdAt = 1)))
        val appScope = CoroutineScope(main.dispatcher)
        val vm = viewModel(listOf(tasksWidget), tasks = tasks, appScope = appScope)

        vm.completeTask(1)
        runCurrent()
        // The circle fills first; the task stays on the widget for that moment.
        assertThat(tasks.current.single().done).isFalse()

        advanceTimeBy(SmartToolsViewModel.TICK_MILLIS + 1)
        assertThat(tasks.current.single().done).isTrue()
        appScope.cancel()
    }

    @Test
    fun `the music buttons reach the phone's media session`() = runTest {
        val media = FakeMediaControls(NowPlaying(detailed = true, playing = true, title = "نسيم"), access = true)
        val vm = viewModel(listOf(musicWidget), media = media)

        assertThat(vm.sendMedia(MediaCommand.PLAY_PAUSE)).isTrue()
        vm.sendMedia(MediaCommand.NEXT)

        assertThat(media.sent).containsExactly(MediaCommand.PLAY_PAUSE, MediaCommand.NEXT).inOrder()
    }

    @Test
    fun `a tap opens the app that plays`() = runTest {
        val media = FakeMediaControls(NowPlaying(detailed = true, playing = true, title = "نسيم", appPackage = "com.example.player"), access = true)
        val vm = viewModel(listOf(musicWidget), media = media, defaults = FakeDefaultAppsResolver(music = music.packageName))

        vm.openPlayer()
        runCurrent()

        assertThat(actions.opened.single().`package`).isEqualTo("com.example.player")
        assertThat(actions.launched).isEmpty()
    }

    @Test
    fun `with nothing playing, a tap opens the phone's music app through NOOR's lock, the personal one`() = runTest {
        val vm = viewModel(listOf(musicWidget), defaults = FakeDefaultAppsResolver(music = music.packageName))

        vm.openPlayer()
        runCurrent()

        assertThat(actions.opened).isEmpty()
        assertThat(actions.launched).containsExactly(music.key)
    }

    @Test
    fun `a phone without a music app opens nothing`() = runTest {
        val vm = viewModel(listOf(musicWidget))

        vm.openPlayer()
        runCurrent()

        assertThat(actions.opened).isEmpty()
        assertThat(actions.launched).isEmpty()
    }
}
