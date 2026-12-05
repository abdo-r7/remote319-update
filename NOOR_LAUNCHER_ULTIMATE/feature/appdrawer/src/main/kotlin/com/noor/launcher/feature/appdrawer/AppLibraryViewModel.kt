package com.noor.launcher.feature.appdrawer

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppCategoryOverrides
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.search.SearchEngine
import com.noor.launcher.core.search.SearchSection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import javax.inject.Inject

enum class LibraryMode { CATEGORIES, ALPHABETICAL }

@Immutable
data class AppLibraryUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val mode: LibraryMode = LibraryMode.CATEGORIES,
    val expandedCategory: AppCategory? = null,
    val categories: List<CategoryGroup> = emptyList(),
    val letters: List<LetterGroup> = emptyList(),
    val recents: List<LauncherApp> = emptyList(),
    /** Apps matching the query, best first. */
    val results: List<LauncherApp> = emptyList(),
    /** Everything the query found, apps and other sources, in the order shown. */
    val searchBlocks: List<SearchBlock> = emptyList(),
    val newApps: Set<AppKey> = emptySet(),
    val history: List<String> = emptyList(),
    val columns: Int = 4,
    val showLabels: Boolean = true,
)

sealed interface LibraryEvent {
    data object DockFull : LibraryEvent
    data class LaunchFailed(val label: String) : LibraryEvent
    data class AddedToHome(val label: String) : LibraryEvent
    data class AddedToDock(val label: String) : LibraryEvent
    data class Hidden(val label: String) : LibraryEvent
    data class CategoryChanged(val label: String, val category: AppCategory) : LibraryEvent
}

@HiltViewModel
class AppLibraryViewModel @Inject constructor(
    apps: AppsRepository,
    private val hidden: HiddenAppsRepository,
    usage: UsageRepository,
    settingsRepository: SettingsRepository,
    private val layout: HomeLayoutRepository,
    private val appActions: AppActions,
    private val history: SearchHistoryRepository,
    private val time: TimeSource,
    private val grid: HomeGrid,
    private val categoryOverrides: AppCategoryOverrides,
    private val shortcuts: ShortcutsRepository,
    private val engine: SearchEngine,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val mode = MutableStateFlow(LibraryMode.CATEGORIES)
    private val expanded = MutableStateFlow<AppCategory?>(null)
    private val events = Channel<LibraryEvent>(Channel.BUFFERED)
    val libraryEvents: Flow<LibraryEvent> = events.receiveAsFlow()

    private val visibleApps: Flow<Pair<List<LauncherApp>, Boolean>> =
        combine(apps.catalog, hidden.hidden) { catalog, hiddenSet -> catalog.apps.filter { it.key !in hiddenSet } to catalog.isLoaded }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recents: Flow<List<AppKey>> = settingsRepository.settings
        .map { it.privacy.recordUsageForSuggestions }
        .flatMapLatest { enabled -> if (enabled) usage.recentApps(RECENTS) else flowOf(emptyList()) }

    private data class Controls(val query: String, val mode: LibraryMode, val expanded: AppCategory?)

    /** What the other sources found, and for which query: they answer a moment after the apps. */
    private data class Found(val query: String, val sections: List<SearchSection>)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val found: StateFlow<Found> = query
        .mapLatest { q -> Found(q, engine.search(q)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Found("", emptyList()))

    private class Base(val state: AppLibraryUiState, val matches: List<AppMatch>)

    private val base: Flow<Base> = combine(
        visibleApps,
        combine(query, mode, expanded) { q, m, e -> Controls(q, m, e) },
        recents,
        history.recent(HISTORY),
        settingsRepository.settings,
    ) { (list, loaded), controls, recentKeys, historyList, settings ->
        val byKey = list.associateBy { it.key }
        val newSince = time.now().minus(NEW_APP_WINDOW).toInstant().toEpochMilli()
        val matches = AppSearch.rankedSearch(list, controls.query)
        val state = AppLibraryUiState(
            isLoading = !loaded,
            query = controls.query,
            mode = controls.mode,
            expandedCategory = controls.expanded,
            categories = AppSearch.categoryGroups(list),
            letters = AppSearch.letterGroups(list),
            recents = recentKeys.mapNotNull(byKey::get),
            results = matches.map { it.app },
            newApps = list.filter { it.firstInstallTime >= newSince && it.lastUpdateTime == it.firstInstallTime }.map { it.key }.toSet(),
            history = historyList,
            columns = settings.home.gridColumns,
            showLabels = settings.appearance.showLabels,
        )
        Base(state, matches)
    }

    // While the other sources catch up with a new letter, their previous results stay on screen
    // rather than flickering away; "go" waits for the current ones (see topHit).
    val uiState: StateFlow<AppLibraryUiState> = combine(base, found) { b, f ->
        val sections = if (b.state.query.isBlank()) emptyList() else f.sections
        b.state.copy(searchBlocks = SearchLayout.arrange(b.matches, sections).blocks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLibraryUiState())

    /** Reads ahead for the sources that need it (contacts, files), as the library opens. */
    fun onOpen() {
        viewModelScope.launch { engine.prepare() }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun setMode(value: LibraryMode) {
        mode.value = value
        expanded.value = null
    }

    fun expand(category: AppCategory?) {
        expanded.value = category
    }

    /** Resets transient state when the library closes. */
    fun reset() {
        query.value = ""
        expanded.value = null
    }

    fun launch(app: LauncherApp, bounds: Rect?, options: Bundle?) {
        if (query.value.isNotBlank()) viewModelScope.launch { history.record(query.value) }
        if (!appActions.launch(app.key, bounds, options)) events.trySend(LibraryEvent.LaunchFailed(app.label))
    }

    /** The shortcuts on [app]'s icon; none while NOOR is not the default home app. */
    suspend fun shortcutsFor(app: LauncherApp): List<AppShortcut> = shortcuts.shortcutsFor(app.key)

    fun launchShortcut(shortcut: AppShortcut) {
        if (query.value.isNotBlank()) viewModelScope.launch { history.record(query.value) }
        if (!shortcuts.launch(shortcut)) events.trySend(LibraryEvent.LaunchFailed(shortcut.menuLabel))
    }

    /**
     * What "go" opens for the current query: the first thing shown once every source has
     * answered. A source slower than [GO_WAIT_MS] is left out rather than keeping the user waiting.
     */
    suspend fun topHit(): TopHit? {
        val q = query.value
        if (q.isBlank()) return null
        val sections = withTimeoutOrNull(GO_WAIT_MS) { found.first { it.query == q } }?.sections.orEmpty()
        val (list, _) = visibleApps.first()
        return SearchLayout.arrange(AppSearch.rankedSearch(list, q), sections).topHit
    }

    fun recordQuery() = viewModelScope.launch { history.record(query.value) }
    fun deleteHistory(entry: String) = viewModelScope.launch { history.delete(entry) }

    fun addToHome(app: LauncherApp) = viewModelScope.launch {
        layout.addToHome(app.key, grid.pageCapacity)
        events.send(LibraryEvent.AddedToHome(app.label))
    }

    fun addToDock(app: LauncherApp) = viewModelScope.launch {
        events.send(if (layout.addToDock(app.key)) LibraryEvent.AddedToDock(app.label) else LibraryEvent.DockFull)
    }

    fun hide(app: LauncherApp) = viewModelScope.launch {
        hidden.hide(app.key)
        events.send(LibraryEvent.Hidden(app.label))
    }

    /**
     * Moves the app (every activity of its package) to [category]. `null`, or NOOR's own
     * category, removes the user's choice, so later improvements to the automatic one apply.
     */
    fun setCategory(app: LauncherApp, category: AppCategory?) = viewModelScope.launch {
        val chosen = category?.takeIf { it != app.automaticCategory }
        categoryOverrides.set(app.packageName, chosen)
        events.send(LibraryEvent.CategoryChanged(app.label, chosen ?: app.automaticCategory))
    }

    fun openAppInfo(app: LauncherApp) {
        appActions.openAppInfo(app.key)
    }

    /** Opens a result in another app (a contact, a file, a phone setting), behind NOOR's lock if that app is locked. */
    fun open(intent: Intent): Boolean = appActions.open(intent)

    fun canUninstall(app: LauncherApp) = appActions.canUninstall(app)
    fun uninstallIntent(app: LauncherApp): Intent? = appActions.uninstallIntent(app.key)

    companion object {
        const val RECENTS = 8
        const val HISTORY = 6
        const val GO_WAIT_MS = 400L
        val NEW_APP_WINDOW: Duration = Duration.ofDays(7)
    }
}
