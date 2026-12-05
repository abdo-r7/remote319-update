package com.noor.launcher.feature.spaces

import android.content.Intent
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeMediaControls
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * NOOR's spaces open only the user's own apps, through NOOR's own actions (so a locked app asks
 * for NOOR's lock), never a hidden one, and never a button that would open nothing.
 */
@RunWith(RobolectricTestRunner::class)
class SpacesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val maps = testApp("com.example.maps", "Maps", AppCategory.NAVIGATION_TRAVEL)
    private val workMaps = testApp("com.example.maps", "Maps", AppCategory.NAVIGATION_TRAVEL, userSerial = 10)
    private val music = testApp("com.example.music", "Music", AppCategory.ENTERTAINMENT)
    private val podcasts = testApp("com.example.podcasts", "Podcasts", AppCategory.ENTERTAINMENT)
    private val game = testApp("com.example.game", "Game", AppCategory.GAMES)
    private val car = testApp("com.carmaker.app", "My Car")
    private val secret = testApp("com.example.secret", "Secret", AppCategory.NAVIGATION_TRAVEL)

    private val settings = FakeSettingsRepository()
    private val hidden = FakeHiddenAppsRepository()
    private val media = FakeMediaControls()
    private val actions = FakeAppActions()
    private val hijri = JavaTimeHijriConverter()

    private fun viewModel(
        defaults: FakeDefaultAppsResolver = FakeDefaultAppsResolver(navigation = maps.packageName, music = music.packageName, voiceAssistant = true),
        tasks: FakeTasksRepository = FakeTasksRepository(),
    ) = SpacesViewModel(
        settingsRepository = settings,
        apps = FakeAppsRepository(listOf(workMaps, maps, music, podcasts, game, car, secret)),
        hidden = hidden,
        prayers = PrayerRepository(settings, FakeTimeSource(), PrayerTimesCalculator(hijri), hijri),
        time = FakeTimeSource(),
        media = media,
        defaults = defaults,
        appActions = actions,
        tasksRepository = tasks,
        io = Dispatchers.Unconfined,
    )

    @Test
    fun `driving mode suggests the phone's own maps and music until the user picks, and asks for a car app`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val state = awaitUntil { it.loaded && it.navigation != null }
            // The phone's maps from the main profile, not the work copy of it.
            assertThat(state.navigation).isEqualTo(SlotApp(maps, chosen = false))
            assertThat(state.media).isEqualTo(SlotApp(music, chosen = false))
            // NOOR guesses no car app: the button asks the user to choose one.
            assertThat(state.car).isNull()
            assertThat(state.hasVoiceAssistant).isTrue()
            assertThat(state.prayer).isEqualTo(PrayerState.NeedsLocation)

            vm.choose(DrivingSlot.CAR, car)
            assertThat(awaitUntil { it.car != null }.car).isEqualTo(SlotApp(car, chosen = true))
            assertThat(settings.current.driving.carApp).isEqualTo(car.key)
        }
    }

    @Test
    fun `a pick that is hidden or uninstalled never sits on a button, the suggestion comes back`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.choose(DrivingSlot.NAVIGATION, secret)
            assertThat(awaitUntil { it.navigation?.chosen == true }.navigation?.app).isEqualTo(secret)

            hidden.hide(secret.key)
            val state = awaitUntil { it.navigation?.app == maps }
            assertThat(state.navigation?.chosen).isFalse()
            assertThat(state.apps).doesNotContain(secret)
            // The choice itself is kept: unhiding the app puts it back.
            hidden.unhide(secret.key)
            assertThat(awaitUntil { it.navigation?.chosen == true }.navigation?.app).isEqualTo(secret)

            vm.choose(DrivingSlot.NAVIGATION, null)
            assertThat(awaitUntil { it.navigation?.chosen == false }.navigation?.app).isEqualTo(maps)
            assertThat(settings.current.driving.navigationApp).isNull()
        }
    }

    @Test
    fun `the audio button follows what plays, then the user's own pick`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.media?.app == music }
            media.now.value = NowPlaying(detailed = true, playing = true, title = "Episode", appPackage = podcasts.packageName)
            assertThat(awaitUntil { it.media?.app == podcasts }.nowPlaying.title).isEqualTo("Episode")

            vm.choose(DrivingSlot.MEDIA, music)
            assertThat(awaitUntil { it.media?.chosen == true }.media?.app).isEqualTo(music)
        }
    }

    @Test
    fun `a phone without a maps app, music app or assistant shows no button for them`() = runTest {
        val vm = viewModel(FakeDefaultAppsResolver())
        vm.uiState.test {
            val state = awaitUntil { it.loaded }
            assertThat(state.navigation).isNull()
            assertThat(state.media).isNull()
            assertThat(state.hasVoiceAssistant).isFalse()
        }
    }

    @Test
    fun `every button opens through NOOR's own actions, so a locked app asks for the lock first`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.media != null }
            assertThat(vm.open(maps)).isTrue()
            assertThat(actions.launched).containsExactly(maps.key)

            assertThat(vm.openDialer()).isTrue()
            assertThat(vm.openVoiceAssistant()).isTrue()
            assertThat(actions.opened.map { it.action }).containsExactly(Intent.ACTION_DIAL, Intent.ACTION_VOICE_COMMAND).inOrder()

            assertThat(vm.sendMedia(MediaCommand.PLAY_PAUSE)).isTrue()
            assertThat(media.sent).containsExactly(MediaCommand.PLAY_PAUSE)

            // Nothing known to play: the player is the audio button's app.
            assertThat(vm.openPlayer()).isTrue()
            assertThat(actions.launched.last()).isEqualTo(music.key)
            // Something plays: its own app opens.
            media.now.value = NowPlaying(detailed = true, playing = true, appPackage = podcasts.packageName)
            awaitUntil { it.media?.app == podcasts }
            assertThat(vm.openPlayer()).isTrue()
            assertThat(actions.opened.last().`package`).isEqualTo(podcasts.packageName)
        }
    }

    @Test
    fun `a space lists the user's own apps of its kind, the hidden ones never`() = runTest {
        hidden.hide(game.key)
        hidden.hide(secret.key)
        val vm = viewModel()
        vm.uiState.test {
            val state = awaitUntil { it.loaded && it.apps.isNotEmpty() }
            assertThat(state.appsOf(NoorSpace.TRAVEL)).containsExactly(maps, workMaps)
            assertThat(state.appsOf(NoorSpace.ENTERTAINMENT)).containsExactly(music, podcasts).inOrder()
            assertThat(state.appsOf(NoorSpace.DRIVING)).isEmpty()
        }
    }

    @Test
    fun `keeping the screen on is the user's choice, and it is kept`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitUntil { it.loaded }.driving.keepScreenOn).isTrue()
            vm.setKeepScreenOn(false)
            awaitUntil { !it.driving.keepScreenOn }
            assertThat(settings.current.driving.keepScreenOn).isFalse()
        }
    }

    @Test
    fun `a task is added trimmed, a blank line adds nothing, and a ticked task joins the done ones`() = runTest {
        val tasks = FakeTasksRepository()
        val vm = viewModel(tasks = tasks)
        vm.uiState.test {
            assertThat(awaitUntil { it.tasks != null }.tasks).isEmpty()
            assertThat(vm.addTask("   ")).isFalse()
            assertThat(vm.addTask("  شراء الخبز  ")).isTrue()
            assertThat(vm.addTask("الاتصال بالوالدة")).isTrue()
            val added = awaitUntil { it.openTasks.size == 2 }
            assertThat(added.openTasks.map { it.title }).containsExactly("شراء الخبز", "الاتصال بالوالدة").inOrder()
            assertThat(added.doneTasks).isEmpty()

            vm.setTaskDone(added.openTasks.first().id, true)
            val ticked = awaitUntil { it.doneTasks.size == 1 }
            assertThat(ticked.openTasks.map { it.title }).containsExactly("الاتصال بالوالدة")
            assertThat(ticked.doneTasks.map { it.title }).containsExactly("شراء الخبز")

            vm.setTaskDone(added.openTasks.first().id, false)
            assertThat(awaitUntil { it.doneTasks.isEmpty() }.openTasks).hasSize(2)
        }
    }

    @Test
    fun `undo puts a deleted task back where it was, and only the last one deleted`() = runTest {
        val first = NoorTask(1, "شراء الخبز", done = false, createdAt = 1)
        val second = NoorTask(2, "الاتصال بالوالدة", done = false, createdAt = 2)
        val third = NoorTask(3, "دفع الفاتورة", done = false, createdAt = 3)
        val tasks = FakeTasksRepository(listOf(first, second, third))
        val vm = viewModel(tasks = tasks)
        vm.uiState.test {
            awaitUntil { it.openTasks.size == 3 }
            vm.deleteTask(second)
            val gone = awaitUntil { it.openTasks.size == 2 }
            assertThat(gone.deletedTask).isEqualTo(second)

            vm.undoDelete()
            val back = awaitUntil { it.openTasks.size == 3 && it.deletedTask == null }
            assertThat(back.openTasks).containsExactly(first, second, third).inOrder()

            // A second delete replaces the first in Undo; once the bar goes, nothing comes back.
            vm.deleteTask(first)
            vm.deleteTask(third)
            assertThat(awaitUntil { it.openTasks.size == 1 }.deletedTask).isEqualTo(third)
            vm.forgetDeleted()
            awaitUntil { it.deletedTask == null }
            vm.undoDelete()
            assertThat(tasks.current).containsExactly(second)
        }
    }

    @Test
    fun `clearing the done tasks keeps every open one`() = runTest {
        val tasks = FakeTasksRepository(
            listOf(
                NoorTask(1, "شراء الخبز", done = true, createdAt = 1),
                NoorTask(2, "الاتصال بالوالدة", done = false, createdAt = 2),
                NoorTask(3, "دفع الفاتورة", done = true, createdAt = 3),
            ),
        )
        val vm = viewModel(tasks = tasks)
        vm.uiState.test {
            assertThat(awaitUntil { it.tasks?.size == 3 }.doneTasks).hasSize(2)
            vm.clearCompleted()
            val cleared = awaitUntil { it.doneTasks.isEmpty() }
            assertThat(cleared.openTasks.map { it.title }).containsExactly("الاتصال بالوالدة")
        }
    }

    @Test
    fun `every page has an id that opens it again, and an unknown id opens the hub`() {
        val screens = listOf(
            SpacesScreen.Hub, SpacesScreen.Driving, SpacesScreen.DrivingSetup, SpacesScreen.Travel, SpacesScreen.Entertainment,
            SpacesScreen.Tasks(), SpacesScreen.Tasks(adding = true),
        ) + DrivingSlot.entries.map { SpacesScreen.Picker(it) }
        screens.forEach { assertThat(SpacesDestinations.parse(SpacesDestinations.idOf(it))).isEqualTo(it) }
        assertThat(SpacesDestinations.parse(NoorSpace.DRIVING.id)).isEqualTo(SpacesScreen.Driving)
        assertThat(SpacesDestinations.parse(NoorSpace.TASKS.id)).isEqualTo(SpacesScreen.Tasks())
        assertThat(SpacesDestinations.parse(SpacesDestinations.TASKS_NEW)).isEqualTo(SpacesScreen.Tasks(adding = true))
        assertThat(SpacesDestinations.parse(null)).isEqualTo(SpacesScreen.Hub)
        assertThat(SpacesDestinations.parse("maps_radar")).isEqualTo(SpacesScreen.Hub)
        assertThat(SpacesDestinations.parse("pick/nothing")).isEqualTo(SpacesScreen.DrivingSetup)
    }
}
