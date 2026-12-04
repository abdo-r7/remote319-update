package com.noor.launcher.feature.appdrawer

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
    val results: List<LauncherApp> = emptyList(),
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

    val uiState: StateFlow<AppLibraryUiState> = combine(
        visibleApps,
        combine(query, mode, expanded) { q, m, e -> Controls(q, m, e) },
        recents,
        history.recent(HISTORY),
        settingsRepository.settings,
    ) { (list, loaded), controls, recentKeys, historyList, settings ->
        val byKey = list.associateBy { it.key }
        val newSince = time.now().minus(NEW_APP_WINDOW).toInstant().toEpochMilli()
        AppLibraryUiState(
            isLoading = !loaded,
            query = controls.query,
            mode = controls.mode,
            expandedCategory = controls.expanded,
            categories = AppSearch.categoryGroups(list),
            letters = AppSearch.letterGroups(list),
            recents = recentKeys.mapNotNull(byKey::get),
            results = AppSearch.search(list, controls.query),
            newApps = list.filter { it.firstInstallTime >= newSince && it.lastUpdateTime == it.firstInstallTime }.map { it.key }.toSet(),
            history = historyList,
            columns = settings.home.gridColumns,
            showLabels = settings.appearance.showLabels,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLibraryUiState())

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

    /** IME "go": opens the best match, if any. */
    fun launchTopResult(options: Bundle?): Boolean {
        val top = uiState.value.results.firstOrNull() ?: return false
        launch(top, null, options)
        return true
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

    fun openAppInfo(app: LauncherApp) {
        appActions.openAppInfo(app.key)
    }

    fun canUninstall(app: LauncherApp) = appActions.canUninstall(app)
    fun uninstallIntent(app: LauncherApp): Intent? = appActions.uninstallIntent(app.key)

    companion object {
        const val RECENTS = 8
        const val HISTORY = 6
        val NEW_APP_WINDOW: Duration = Duration.ofDays(7)
    }
}
