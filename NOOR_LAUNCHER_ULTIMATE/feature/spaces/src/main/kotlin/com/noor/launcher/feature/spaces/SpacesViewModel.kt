package com.noor.launcher.feature.spaces

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.DrivingSettings
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.model.NoorTask
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject

/** The apps driving mode opens, one per tile. */
enum class DrivingSlot { NAVIGATION, MEDIA, CAR }

/** An app a driving tile opens: the user's own pick, or NOOR's suggestion until they pick one. */
data class SlotApp(val app: LauncherApp, val chosen: Boolean)

/** What the phone suggests before the user picks: read once, off the main thread. */
internal data class PhoneDefaults(
    val navigationPackage: String? = null,
    val musicPackage: String? = null,
    val hasVoiceAssistant: Boolean = false,
)

data class SpacesUiState(
    val loaded: Boolean = false,
    val settings: NoorSettings = NoorSettings(),
    val now: ZonedDateTime? = null,
    val prayer: PrayerState? = null,
    /** The apps NOOR shows (the hidden ones never), by name. */
    val apps: List<LauncherApp> = emptyList(),
    val navigation: SlotApp? = null,
    val media: SlotApp? = null,
    val car: SlotApp? = null,
    val nowPlaying: NowPlaying = NowPlaying(),
    val hasVoiceAssistant: Boolean = false,
    /** The user's tasks, open ones first (null until read). */
    val tasks: List<NoorTask>? = null,
    /** The task just deleted, which "Undo" puts back. */
    val deletedTask: NoorTask? = null,
) {
    val driving: DrivingSettings get() = settings.driving

    val openTasks: List<NoorTask> get() = tasks.orEmpty().filterNot { it.done }
    val doneTasks: List<NoorTask> get() = tasks.orEmpty().filter { it.done }

    fun slot(slot: DrivingSlot): SlotApp? = when (slot) {
        DrivingSlot.NAVIGATION -> navigation
        DrivingSlot.MEDIA -> media
        DrivingSlot.CAR -> car
    }

    /** The user's own apps for a space, from the categories NOOR (or the user) gave them. */
    fun appsOf(space: NoorSpace): List<LauncherApp> {
        val categories = spaceCategories[space] ?: return emptyList()
        return apps.filter { it.category in categories }
    }

    private companion object {
        val spaceCategories = mapOf(
            NoorSpace.TRAVEL to setOf(AppCategory.NAVIGATION_TRAVEL),
            NoorSpace.ENTERTAINMENT to setOf(AppCategory.ENTERTAINMENT, AppCategory.GAMES),
        )
    }
}

/**
 * NOOR's spaces. Everything a tile opens goes through [AppActions], so a locked app asks for NOOR's
 * lock first, as from the home. NOOR talks to no car itself: the car tile opens the car maker's
 * official app (or Android Auto) that the user picked.
 */
@HiltViewModel
class SpacesViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    apps: AppsRepository,
    hidden: HiddenAppsRepository,
    prayers: PrayerRepository,
    time: TimeSource,
    private val media: MediaControls,
    private val defaults: DefaultAppsResolver,
    private val appActions: AppActions,
    private val tasksRepository: TasksRepository,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val phone = MutableStateFlow(PhoneDefaults())
    /** The task just deleted, kept for "Undo". */
    private val deleted = MutableStateFlow<NoorTask?>(null)

    init {
        viewModelScope.launch(io) {
            phone.value = PhoneDefaults(defaults.navigationPackage(), defaults.musicPackage(), defaults.hasVoiceAssistant())
        }
    }

    private val visibleApps = combine(apps.catalog, hidden.hidden) { catalog, hiddenKeys ->
        catalog.isLoaded to catalog.apps.filter { it.key !in hiddenKeys }.sortedBy { it.label.lowercase() }
    }

    private val clock = combine(time.minuteTicks, prayers.state) { now, prayer -> now to prayer }

    private data class Extras(val playing: NowPlaying, val tasks: List<NoorTask>, val deleted: NoorTask?, val phone: PhoneDefaults)

    private val extras = combine(media.nowPlaying, tasksRepository.tasks, deleted, phone) { playing, tasks, gone, defaults ->
        Extras(playing, tasks, gone, defaults)
    }

    val uiState: StateFlow<SpacesUiState> = combine(
        settingsRepository.settings, visibleApps, clock, extras,
    ) { settings, (loaded, shown), (now, prayer), (playing, tasks, deletedTask, defaults) ->
        val d = settings.driving
        SpacesUiState(
            loaded = loaded,
            settings = settings,
            now = now,
            prayer = prayer,
            apps = shown,
            navigation = slotApp(d.navigationApp, defaults.navigationPackage, shown),
            media = slotApp(d.mediaApp, playing.appPackage ?: defaults.musicPackage, shown),
            car = slotApp(d.carApp, null, shown),
            nowPlaying = playing,
            hasVoiceAssistant = defaults.hasVoiceAssistant,
            tasks = tasks,
            deletedTask = deletedTask,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpacesUiState())

    /** Opens an app as from the home: behind NOOR's lock when it is locked. */
    fun open(app: LauncherApp): Boolean = appActions.launch(app.key)

    /** The phone's dialer, to call without looking for it. */
    fun openDialer(): Boolean = appActions.open(Intent(Intent.ACTION_DIAL))

    /** The phone's voice assistant, hands free. */
    fun openVoiceAssistant(): Boolean = appActions.open(Intent(Intent.ACTION_VOICE_COMMAND))

    fun sendMedia(command: MediaCommand): Boolean = media.send(command)

    /** The app that plays now, or else the media tile's app. */
    fun openPlayer(): Boolean {
        val player = media.playerIntent()
        if (player != null && appActions.open(player)) return true
        val app = uiState.value.media?.app ?: return false
        return open(app)
    }

    /** Sets (or, with null, clears) the app of a driving tile. */
    fun choose(slot: DrivingSlot, app: LauncherApp?) {
        val key = app?.key
        viewModelScope.launch {
            settingsRepository.update {
                val d = it.driving
                it.copy(
                    driving = when (slot) {
                        DrivingSlot.NAVIGATION -> d.copy(navigationApp = key)
                        DrivingSlot.MEDIA -> d.copy(mediaApp = key)
                        DrivingSlot.CAR -> d.copy(carApp = key)
                    },
                )
            }
        }
    }

    fun setKeepScreenOn(on: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(driving = it.driving.copy(keepScreenOn = on)) } }
    }

    /** Adds a task; false (and nothing added) when [title] has no words. */
    fun addTask(title: String): Boolean {
        if (title.isBlank()) return false
        viewModelScope.launch { tasksRepository.add(title) }
        return true
    }

    fun setTaskDone(id: Long, done: Boolean) {
        viewModelScope.launch { tasksRepository.setDone(id, done) }
    }

    /** Deletes a task and keeps it for "Undo" until the next delete or [forgetDeleted]. */
    fun deleteTask(task: NoorTask) {
        deleted.value = task
        viewModelScope.launch { tasksRepository.delete(task.id) }
    }

    /** Puts the task just deleted back where it was. */
    fun undoDelete() {
        val task = deleted.value ?: return
        deleted.value = null
        viewModelScope.launch { tasksRepository.restore(task) }
    }

    fun forgetDeleted() {
        deleted.value = null
    }

    fun clearCompleted() {
        viewModelScope.launch { tasksRepository.clearCompleted() }
    }

    private companion object {
        /**
         * The user's pick while it is installed and shown; otherwise the phone's suggestion (by
         * package), so a removed or hidden app never sits on a tile.
         */
        fun slotApp(chosen: AppKey?, suggested: String?, shown: List<LauncherApp>): SlotApp? {
            if (chosen != null) shown.firstOrNull { it.key == chosen }?.let { return SlotApp(it, chosen = true) }
            if (suggested == null) return null
            return shown.firstOrNull { it.key.packageName == suggested && !it.isWorkProfile }?.let { SlotApp(it, chosen = false) }
        }
    }
}
