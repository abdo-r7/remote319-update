package com.noor.launcher.feature.home

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.data.controls.Torch
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.data.system.DefaultHomeManager
import com.noor.launcher.core.data.system.GestureService
import com.noor.launcher.core.data.system.SystemAction
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.designsystem.wallpaper.SkyPhase
import com.noor.launcher.core.designsystem.wallpaper.SkyPhases
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.HomeItem
import com.noor.launcher.core.model.ItemContainer
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject

/** Something on a home surface: an app or a folder. */
@Immutable
sealed interface HomeEntry {
    val itemId: Long

    data class App(override val itemId: Long, val app: LauncherApp) : HomeEntry
    data class Folder(override val itemId: Long, val title: String, val apps: List<LauncherApp>) : HomeEntry
}

@Immutable
data class SkyState(
    val phase: SkyPhase = SkyPhase.NIGHT,
    val moonIllumination: Float = 0f,
    val moonWaxing: Boolean = true,
)

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val now: ZonedDateTime? = null,
    val hijri: HijriDate? = null,
    val prayer: PrayerState = PrayerState.NeedsLocation,
    /** Stored home pages in order; the UI re-flows each into pages of the current grid size. */
    val pages: List<List<HomeEntry>> = emptyList(),
    val dock: List<HomeEntry.App> = emptyList(),
    val suggestions: List<LauncherApp> = emptyList(),
    val settings: NoorSettings = NoorSettings(),
    val sky: SkyState = SkyState(),
    val isDefaultHome: Boolean = true,
)

/** What came of a gesture action that needs NOOR's gesture service. */
enum class SystemActionResult { DONE, SERVICE_OFF, FAILED }

sealed interface HomeEvent {
    data object DockFull : HomeEvent
    data class LaunchFailed(val label: String) : HomeEvent
    data class AddedToHome(val label: String) : HomeEvent
    data class AddedToDock(val label: String) : HomeEvent
    data class Hidden(val label: String) : HomeEvent

    /** The app chosen for a gesture is no longer installed. */
    data object GestureAppMissing : HomeEvent

    /** The flashlight gesture could not switch it: the phone has none ([present] false), or the camera is busy. */
    data class FlashlightUnavailable(val present: Boolean) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val apps: AppsRepository,
    private val layout: HomeLayoutRepository,
    private val hidden: HiddenAppsRepository,
    private val usage: UsageRepository,
    prayerRepository: PrayerRepository,
    private val time: TimeSource,
    private val hijri: HijriConverter,
    private val defaultApps: DefaultAppsResolver,
    private val defaultHome: DefaultHomeManager,
    private val appActions: AppActions,
    private val grid: HomeGrid,
    private val shortcuts: ShortcutsRepository,
    private val gestureService: GestureService,
    private val torch: Torch,
) : ViewModel() {

    private val events = Channel<HomeEvent>(Channel.BUFFERED)
    val homeEvents: Flow<HomeEvent> = events.receiveAsFlow()

    private val isDefaultHome = MutableStateFlow(true)

    private data class Visible(val catalog: AppCatalog, val hidden: Set<AppKey>) {
        fun app(key: AppKey): LauncherApp? = if (key in hidden) null else catalog[key]
    }

    private data class Base(
        val settings: NoorSettings,
        val visible: Visible,
        val items: List<HomeItem>,
        val prayer: PrayerState,
        val now: ZonedDateTime,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val suggestionKeys: Flow<List<AppKey>> = settingsRepository.settings
        .map { it.home.smartSuggestions && it.privacy.recordUsageForSuggestions }
        .distinctUntilChanged()
        .flatMapLatest { enabled -> if (enabled) usage.suggestions(SUGGESTIONS * 3) else flowOf(emptyList()) }

    private val base: Flow<Base> = combine(
        settingsRepository.settings,
        combine(apps.catalog, hidden.hidden) { catalog, hiddenSet -> Visible(catalog, hiddenSet) },
        layout.items,
        prayerRepository.state,
        time.minuteTicks,
    ) { settings, visible, items, prayer, now -> Base(settings, visible, items, prayer, now) }

    val uiState: StateFlow<HomeUiState> = combine(base, suggestionKeys, isDefaultHome) { b, s, d -> build(b, s, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch { seedFirstRunDock() }
    }

    private suspend fun seedFirstRunDock() = layout.seedFirstRunDock {
        val catalog = apps.catalog.first { it.isLoaded }
        defaultApps.dockPackages().mapNotNull { pkg ->
            catalog.apps.firstOrNull { it.packageName == pkg && !it.isWorkProfile }?.key
        }
    }

    private fun build(base: Base, suggestionKeys: List<AppKey>, isDefault: Boolean): HomeUiState {
        val visible = base.visible
        fun entry(item: HomeItem): HomeEntry? = when (item) {
            is HomeItem.App -> visible.app(item.appKey)?.let { HomeEntry.App(item.id, it) }
            is HomeItem.Folder -> item.apps.mapNotNull(visible::app)
                .takeIf { it.isNotEmpty() }
                ?.let { HomeEntry.Folder(item.id, item.title, it) }
        }
        val dock = base.items.filter { it.container == ItemContainer.Dock }
            .sortedBy { it.position }
            .mapNotNull { entry(it) as? HomeEntry.App }
        val pages = base.items.filter { it.container is ItemContainer.Page }
            .groupBy { (it.container as ItemContainer.Page).page }
            .toSortedMap()
            .values
            .map { list -> list.sortedBy { it.position }.mapNotNull(::entry) }
            .filter { it.isNotEmpty() }
        val dockKeys = dock.map { it.app.key }.toSet()
        val suggestions = suggestionKeys.mapNotNull(visible::app).filter { it.key !in dockKeys }.take(SUGGESTIONS)
        val prayerDay = (base.prayer as? PrayerState.Ready)?.today
        val instant = base.now.toInstant()
        val phase = prayerDay?.let { day ->
            val times = Prayer.entries.associateWith { day[it] }
            if (times.values.any { it == null }) null else SkyPhases.from(
                base.now, times[Prayer.FAJR]!!, times[Prayer.SUNRISE]!!, times[Prayer.ASR]!!, times[Prayer.MAGHRIB]!!, times[Prayer.ISHA]!!,
            )
        } ?: SkyPhases.fromHour(base.now.hour)
        return HomeUiState(
            isLoading = !visible.catalog.isLoaded,
            now = base.now,
            hijri = hijri.toHijri(base.now.toLocalDate(), base.settings.prayer.hijriAdjustmentDays),
            prayer = base.prayer,
            pages = pages,
            dock = dock,
            suggestions = suggestions,
            settings = base.settings,
            sky = SkyState(phase, MoonPhase.illumination(instant).toFloat(), MoonPhase.isWaxing(instant)),
            isDefaultHome = isDefault,
        )
    }

    /** Called on every resume: the user may have changed the default home app in Settings. */
    fun refreshDefaultHome() {
        isDefaultHome.value = defaultHome.isDefaultHome()
    }

    fun defaultHomeRequestIntent(): Intent? = defaultHome.requestRoleIntent()
    fun homeSettingsIntent(): Intent = defaultHome.homeSettingsIntent()

    fun setPageCapacity(capacity: Int) {
        grid.pageCapacity = capacity
    }

    fun launch(app: LauncherApp, bounds: Rect?, options: Bundle?) {
        if (!appActions.launch(app.key, bounds, options)) events.trySend(HomeEvent.LaunchFailed(app.label))
    }

    /** The shortcuts on [app]'s icon; none while NOOR is not the default home app. */
    suspend fun shortcutsFor(app: LauncherApp): List<AppShortcut> = shortcuts.shortcutsFor(app.key)

    fun launchShortcut(shortcut: AppShortcut) {
        if (!shortcuts.launch(shortcut)) events.trySend(HomeEvent.LaunchFailed(shortcut.menuLabel))
    }

    fun openAppInfo(app: LauncherApp) {
        appActions.openAppInfo(app.key)
    }

    fun canUninstall(app: LauncherApp): Boolean = appActions.canUninstall(app)
    fun uninstallIntent(app: LauncherApp): Intent? = appActions.uninstallIntent(app.key)

    fun removeItem(itemId: Long) = viewModelScope.launch { layout.remove(itemId) }

    /** Removes a whole home page: its apps and folders leave the home screen, not the phone. */
    fun removeItems(itemIds: List<Long>) = viewModelScope.launch { layout.removeItems(itemIds) }

    /**
     * Carries out a gesture action that needs the gesture service (notifications, Quick Settings,
     * lock screen). When the service is off the screen explains it instead.
     */
    fun performSystemAction(action: GestureAction): SystemActionResult {
        val system = when (action) {
            GestureAction.OpenNotifications -> SystemAction.NOTIFICATIONS
            GestureAction.OpenQuickSettings -> SystemAction.QUICK_SETTINGS
            GestureAction.LockScreen -> SystemAction.LOCK_SCREEN
            else -> return SystemActionResult.FAILED
        }
        if (!gestureService.isOn.value) return SystemActionResult.SERVICE_OFF
        return if (gestureService.perform(system)) SystemActionResult.DONE else SystemActionResult.FAILED
    }

    fun gestureServiceSettingsIntent(): Intent = gestureService.settingsIntent()

    fun gestureServiceAppInfoIntent(): Intent = gestureService.appInfoIntent()

    /** The flashlight gesture: on if it was off, off if it was on, as Android reports it. */
    fun toggleFlashlight() {
        viewModelScope.launch {
            if (!torch.toggle()) events.send(HomeEvent.FlashlightUnavailable(present = torch.state.first().present))
        }
    }

    /** A gesture set to open an app; it may have been uninstalled since. */
    fun launchFromGesture(key: AppKey) {
        val app = apps.catalog.value[key]
        if (app == null) events.trySend(HomeEvent.GestureAppMissing) else launch(app, null, null)
    }

    /** "Move out of folder": the app goes back on the home page, right after the folder. */
    fun moveOutOfFolder(folderId: Long, app: LauncherApp) {
        viewModelScope.launch { layout.moveOutOfFolder(folderId, app.key, grid.pageCapacity) }
    }

    fun renameFolder(folderId: Long, title: String) {
        viewModelScope.launch { layout.renameFolder(folderId, title.trim().take(FOLDER_TITLE_MAX)) }
    }

    /** Saves the arrangement left by a drag. */
    fun arrange(arrangement: Arrangement) {
        viewModelScope.launch { layout.arrange(arrangement.pages, arrangement.dock, grid.pageCapacity) }
    }

    /** An app dropped onto another app (a new folder) or onto a folder (joins it). */
    fun merge(draggedId: Long, targetId: Long, title: String) {
        viewModelScope.launch { layout.mergeIntoFolder(draggedId, targetId, title) }
    }

    fun addToDock(app: LauncherApp) = viewModelScope.launch {
        events.send(if (layout.addToDock(app.key)) HomeEvent.AddedToDock(app.label) else HomeEvent.DockFull)
    }

    fun addToHome(app: LauncherApp) = viewModelScope.launch {
        layout.addToHome(app.key, grid.pageCapacity)
        events.send(HomeEvent.AddedToHome(app.label))
    }

    fun hide(app: LauncherApp) = viewModelScope.launch {
        hidden.hide(app.key)
        events.send(HomeEvent.Hidden(app.label))
    }

    fun updateSettings(transform: (NoorSettings) -> NoorSettings) = viewModelScope.launch { settingsRepository.update(transform) }

    fun completeOnboarding() = updateSettings { it.copy(onboardingCompleted = true) }

    companion object {
        const val SUGGESTIONS = 4
        const val FOLDER_TITLE_MAX = 40
    }
}
