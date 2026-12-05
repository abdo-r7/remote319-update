package com.noor.launcher.feature.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.controls.ControlPage
import com.noor.launcher.core.data.controls.ControlPages
import com.noor.launcher.core.data.controls.DeviceControls
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.QuickApps
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ControlCenterSettingsState(
    /** What the Control Center's quick row shows now. */
    val quickApps: List<LauncherApp> = emptyList(),
    /** Whether the user chose the quick apps; otherwise they are NOOR's choice. */
    val customQuickApps: Boolean = false,
    /** Every app that may be picked: launchable and not hidden. */
    val apps: List<LauncherApp> = emptyList(),
    /** Whether the user let NOOR follow media sessions (notification access). */
    val mediaAccess: Boolean = false,
    /** Whether the user let NOOR "Modify system settings" (brightness and rotation). */
    val canWriteSettings: Boolean = false,
    /** The home gestures that open the Control Center. */
    val openedBy: List<HomeGesture> = emptyList(),
)

/** The Control Center's settings page, and its quick apps picker. */
@HiltViewModel
class ControlCenterSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    apps: AppsRepository,
    hidden: HiddenAppsRepository,
    private val defaultApps: DefaultAppsResolver,
    private val controls: DeviceControls,
    private val media: MediaControls,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private data class Access(val media: Boolean, val writeSettings: Boolean)

    private val access = MutableStateFlow(Access(media.hasAccess(), controls.canWriteSettings()))
    private val defaultPackages = MutableStateFlow<List<String>>(emptyList())

    val uiState: StateFlow<ControlCenterSettingsState> = combine(
        settingsRepository.settings, apps.catalog, hidden.hidden, defaultPackages, access,
    ) { settings, catalog, hiddenKeys, defaults, granted ->
        val chosen = settings.controlCenter.quickApps
        ControlCenterSettingsState(
            quickApps = QuickApps.resolve(chosen, defaults, catalog, hiddenKeys),
            customQuickApps = chosen != null,
            apps = catalog.apps.filterNot { it.key in hiddenKeys },
            mediaAccess = granted.media,
            canWriteSettings = granted.writeSettings,
            openedBy = HomeGesture.entries.filter { settings.gestures.actionFor(it) == GestureAction.OpenControlCenter },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ControlCenterSettingsState())

    init {
        refresh()
    }

    /** Re-reads what the user may have changed in Android's settings, and NOOR's choice of apps. */
    fun refresh() {
        access.value = Access(media.hasAccess(), controls.canWriteSettings())
        viewModelScope.launch(io) { defaultPackages.value = defaultApps.controlCenterPackages() }
    }

    /** Adds [app] to the quick row, or takes it out; the row starts from what it shows. */
    fun toggle(app: LauncherApp) {
        val shown = uiState.value.quickApps.map { it.key }
        val next = QuickApps.toggle(shown, app.key)
        // No room for it: nothing changes, and NOOR's choice stays NOOR's.
        if (next == shown) return
        viewModelScope.launch {
            settingsRepository.update { it.copy(controlCenter = ControlCenterSettings(quickApps = next)) }
        }
    }

    fun restoreNoorChoice() {
        viewModelScope.launch { settingsRepository.update { it.copy(controlCenter = ControlCenterSettings()) } }
    }

    fun mediaAccessPages(): List<Intent> = media.accessPages()

    fun pages(page: ControlPage, packageName: String): List<Intent> = ControlPages.intents(page, packageName)
}

/**
 * The Control Center's settings: its quick apps, and what the user may allow in Android's own
 * settings for it, each with what it does. Android's pages open from here and the page reads them
 * again on return.
 */
@Composable
fun ControlCenterSettingsPage(
    onChooseApps: () -> Unit,
    onGestures: () -> Unit,
    viewModel: ControlCenterSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    ControlCenterPage(
        state = state,
        onChooseApps = onChooseApps,
        onRestoreNoorChoice = viewModel::restoreNoorChoice,
        onMediaAccess = { context.startFirst(viewModel.mediaAccessPages()) },
        onAppInfo = { context.startFirst(viewModel.pages(ControlPage.APP_INFO, context.packageName)) },
        onWriteSettings = { context.startFirst(viewModel.pages(ControlPage.WRITE_SETTINGS, context.packageName)) },
        onGestures = onGestures,
    )
}

/** The quick apps picker, on the same view model as the page that opens it. */
@Composable
fun ControlCenterAppsPage(viewModel: ControlCenterSettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    QuickAppsPickerPage(state, viewModel::toggle)
}

@Composable
internal fun ControlCenterPage(
    state: ControlCenterSettingsState,
    onChooseApps: () -> Unit,
    onRestoreNoorChoice: () -> Unit,
    onMediaAccess: () -> Unit,
    onAppInfo: () -> Unit,
    onWriteSettings: () -> Unit,
    onGestures: () -> Unit,
) = SettingsList {
    item { QuickAppsPreview(state.quickApps) }
    item { SectionHeader(stringResource(R.string.cc_settings_quick_apps)) }
    item {
        GlassGroup {
            NavigationRow(
                stringResource(R.string.cc_settings_choose_apps),
                // The apps themselves, as this phone has them: NOOR's choice skips what it lacks.
                subtitle = if (state.quickApps.isEmpty()) {
                    stringResource(R.string.cc_settings_no_apps)
                } else {
                    stringResource(
                        if (state.customQuickApps) R.string.cc_settings_your_choice else R.string.cc_settings_noor_choice,
                        state.quickApps.joinToString(stringResource(R.string.cc_settings_list_separator)) { it.label },
                    )
                },
                icon = NoorIcons.Apps,
                onClick = onChooseApps,
            )
            if (state.customQuickApps) {
                GroupDivider()
                ButtonRow(stringResource(R.string.cc_settings_restore), icon = NoorIcons.Refresh, onClick = onRestoreNoorChoice)
            }
        }
    }
    item { SectionHeader(stringResource(R.string.cc_settings_media)) }
    item {
        GlassGroup {
            NavigationRow(
                stringResource(R.string.cc_settings_media_show),
                icon = NoorIcons.Music,
                value = stringResource(if (state.mediaAccess) R.string.cc_settings_allowed else R.string.cc_settings_not_allowed),
                onClick = onMediaAccess,
            )
            if (!state.mediaAccess) {
                GroupDivider()
                ButtonRow(stringResource(R.string.cc_settings_app_info), icon = NoorIcons.Info, onClick = onAppInfo)
            }
        }
    }
    item { PageNote(stringResource(R.string.cc_settings_media_explain)) }
    if (!state.mediaAccess) item { PageNote(stringResource(UiR.string.gesture_service_restricted)) }
    item { SectionHeader(stringResource(R.string.cc_settings_system)) }
    item {
        GlassGroup {
            NavigationRow(
                stringResource(R.string.cc_settings_write),
                icon = NoorIcons.Sun,
                value = stringResource(if (state.canWriteSettings) R.string.cc_settings_allowed else R.string.cc_settings_not_allowed),
                onClick = onWriteSettings,
            )
        }
    }
    item { PageNote(stringResource(R.string.cc_settings_write_explain)) }
    item { SectionHeader(stringResource(R.string.cc_settings_opening)) }
    item {
        GlassGroup {
            val names = state.openedBy.map { stringResource(it.nameRes()) }
            NavigationRow(
                stringResource(R.string.settings_gestures),
                subtitle = if (names.isEmpty()) stringResource(R.string.cc_settings_no_gesture) else names.joinToString(stringResource(R.string.cc_settings_list_separator)),
                icon = NoorIcons.Gesture,
                onClick = onGestures,
            )
        }
    }
    item { PageNote(stringResource(R.string.cc_settings_honest)) }
}

/** The quick row as the Control Center shows it, so a change is seen where it happens. */
@Composable
private fun QuickAppsPreview(apps: List<LauncherApp>) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .padding(top = NoorSpacing.sm)
            .fillMaxWidth()
            .clip(NoorShapes.large)
            .background(Noor.colors.scrim)
            .padding(NoorSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        repeat(ControlCenterSettings.MAX_QUICK_APPS) { index ->
            val app = apps.getOrNull(index)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(QUICK_ICON + NoorSpacing.md).clip(NoorShapes.medium).background(Noor.colors.glass),
                    contentAlignment = Alignment.Center,
                ) {
                    // A free place, as in the Control Center itself.
                    if (app != null) {
                        AppIcon(app.key, QUICK_ICON)
                    } else {
                        Icon(NoorIcons.Plus, contentDescription = null, tint = Noor.colors.textTertiary, modifier = Modifier.size(QUICK_ICON / 2))
                    }
                }
                Spacer(Modifier.size(NoorSpacing.xs))
                Text(
                    app?.label.orEmpty(),
                    style = Noor.type.caption,
                    color = Noor.colors.textSecondary,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Pick up to four apps for the Control Center; the order of the taps is the order of the row. */
@Composable
internal fun QuickAppsPickerPage(state: ControlCenterSettingsState, onToggle: (LauncherApp) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val chosen = state.quickApps
    val numerals = LocalAppearance.current.numerals
    val others = remember(state.apps, chosen, query) {
        val wanted = ArabicText.normalize(query)
        val picked = chosen.mapTo(HashSet()) { it.key }
        state.apps.filter { it.key !in picked && (wanted.isBlank() || ArabicText.normalize(it.label).contains(wanted)) }
    }
    val full = chosen.size >= ControlCenterSettings.MAX_QUICK_APPS
    Column(Modifier.fillMaxSize()) {
        SearchBox(query, { query = it }, stringResource(R.string.gestures_app_search_hint))
        SettingsList {
            item {
                PageNote(
                    stringResource(
                        R.string.cc_settings_pick_hint,
                        NoorFormat.number(ControlCenterSettings.MAX_QUICK_APPS.toLong(), numerals),
                        NoorFormat.number(chosen.size.toLong(), numerals),
                    ),
                )
            }
            if (chosen.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.cc_settings_in_control_center)) }
                items(chosen, key = { "in:" + it.key.toString() }) { app ->
                    PickRow(app, order = NoorFormat.number((chosen.indexOf(app) + 1).toLong(), numerals), checked = true, enabled = true, onToggle = onToggle)
                }
            }
            item { SectionHeader(stringResource(if (full) R.string.cc_settings_full else R.string.cc_settings_all_apps)) }
            items(others, key = { "out:" + it.key.toString() }) { app ->
                PickRow(app, order = null, checked = false, enabled = !full, onToggle = onToggle)
            }
        }
    }
}

@Composable
private fun PickRow(app: LauncherApp, order: String?, checked: Boolean, enabled: Boolean, onToggle: (LauncherApp) -> Unit) {
    val stateText = stringResource(if (checked) R.string.cc_settings_in else R.string.cc_settings_out)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle(app) })
            .semantics { stateDescription = stateText }
            .padding(horizontal = NoorSpacing.xl)
            .alpha(if (enabled) 1f else DIMMED),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.key, 40.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        Text(app.label, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .size(NoorSizes.iconSmall + NoorSpacing.sm)
                .clip(NoorShapes.pill)
                .background(if (checked) Noor.colors.accent else Noor.colors.glass),
            contentAlignment = Alignment.Center,
        ) {
            if (order != null) {
                Text(order, style = Noor.type.caption, color = Noor.colors.onAccent)
            } else {
                Icon(NoorIcons.Plus, contentDescription = null, tint = Noor.colors.textSecondary, modifier = Modifier.size(NoorSizes.iconSmall - NoorSpacing.xs))
            }
        }
    }
}

@Composable
private fun PageNote(text: String) {
    Text(
        text, style = Noor.type.caption, color = Noor.colors.textTertiary,
        modifier = Modifier.padding(horizontal = NoorSpacing.xl).padding(top = NoorSpacing.sm),
    )
}

private val QUICK_ICON = 36.dp
private const val DIMMED = 0.45f
