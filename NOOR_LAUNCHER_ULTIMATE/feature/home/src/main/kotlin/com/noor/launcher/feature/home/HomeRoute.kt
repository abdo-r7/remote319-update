package com.noor.launcher.feature.home

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.ui.AppActionsSheet
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.SheetAction
import com.noor.launcher.core.ui.launchOptions
import com.noor.launcher.core.ui.toAndroidRect
import java.util.Locale

/** Destinations of other screens that the home can open. */
object HomeDestinations {
    const val SETTINGS_PRAYER = "prayer"
    const val SETTINGS_LOCATION = "prayer_location"
    const val SETTINGS_APPEARANCE = "appearance"
}

/**
 * Stateful entry point of the home surface: collects state, shows menus and sheets and turns
 * one-shot events into short confirmations.
 */
@Composable
fun HomeRoute(
    homePressSignal: Int,
    onOpenLibrary: () -> Unit,
    onOpenSearch: (initialQuery: String?) -> Unit,
    onOpenSettings: (destination: String?) -> Unit,
    modifier: Modifier = Modifier,
    homeResetSignal: Int = 0,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    var menu by remember { mutableStateOf<Triple<LauncherApp, HomeEntry?, HomeSurface>?>(null) }
    var openFolder by remember { mutableStateOf<HomeEntry.Folder?>(null) }
    var showPrayerSheet by rememberSaveable { mutableStateOf(false) }
    var showCustomize by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val openLibrary by rememberUpdatedState(onOpenLibrary)
    val openSearch by rememberUpdatedState(onOpenSearch)
    val openSettings by rememberUpdatedState(onOpenSettings)

    // Any Home press closes NOOR's own sheets and menus, like a system launcher.
    LaunchedEffect(homeResetSignal) {
        if (homeResetSignal > 0) {
            menu = null
            openFolder = null
            showPrayerSheet = false
            showCustomize = false
            editing = false
        }
    }
    BackHandler(enabled = editing) { editing = false }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDefaultHome() }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshDefaultHome()
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) openSearch(text)
    }
    val voiceAvailable = remember {
        context.packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty()
    }

    val dockFull = stringResource(UiR.string.event_dock_full)
    LaunchedEffect(viewModel) {
        viewModel.homeEvents.collect { event ->
            val text = when (event) {
                HomeEvent.DockFull -> dockFull
                is HomeEvent.LaunchFailed -> context.getString(UiR.string.event_launch_failed, event.label)
                is HomeEvent.AddedToHome -> context.getString(UiR.string.event_added_home, event.label)
                is HomeEvent.AddedToDock -> context.getString(UiR.string.event_added_dock, event.label)
                is HomeEvent.Hidden -> context.getString(UiR.string.event_hidden, event.label)
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    val callbacks = remember(viewModel, voiceAvailable) {
        HomeCallbacks(
            onLaunch = { app, bounds -> viewModel.launch(app, bounds?.toAndroidRect(), launchOptions(view, bounds)) },
            onAppLongPress = { app, entry, surface -> menu = Triple(app, entry, surface) },
            onOpenFolder = { openFolder = it },
            onOpenLibrary = { openLibrary() },
            onOpenSearch = { openSearch(null) },
            onVoiceSearch = if (voiceAvailable) {
                {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    runCatching { voiceLauncher.launch(intent) }
                }
            } else {
                null
            },
            onCustomize = { showCustomize = true },
            onPrayerCardClick = { showPrayerSheet = true },
            onSetLocation = { openSettings(HomeDestinations.SETTINGS_LOCATION) },
            onClockClick = { context.startSafely(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
            onDateClick = {
                val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").let {
                    ContentUris.appendId(it, System.currentTimeMillis())
                }.build()
                context.startSafely(Intent(Intent.ACTION_VIEW, uri))
            },
            onMakeDefault = {
                val request = viewModel.defaultHomeRequestIntent()
                if (request != null) runCatching { roleLauncher.launch(request) } else context.startSafely(viewModel.homeSettingsIntent())
            },
            onDismissWelcome = { viewModel.completeOnboarding() },
            onPageCapacity = viewModel::setPageCapacity,
        )
    }

    val edit = remember(viewModel) {
        HomeEditCallbacks(
            onEditingChange = { editing = it },
            onArrange = viewModel::arrange,
            onMerge = viewModel::merge,
            onRemove = { viewModel.removeItem(it.itemId) },
        )
    }

    HomeScreen(state, callbacks, homePressSignal, modifier, editing = editing, edit = edit)

    val menuApp = menu?.first
    val menuShortcuts by produceState(emptyList<AppShortcut>(), menuApp) {
        value = menuApp?.let { viewModel.shortcutsFor(it) }.orEmpty()
    }
    menu?.let { (app, entry, surface) ->
        AppActionsSheet(
            app = app,
            actions = actionsFor(app, entry, surface, viewModel, context, onEdit = { editing = true }),
            onDismiss = { menu = null },
            shortcuts = menuShortcuts,
            onShortcut = viewModel::launchShortcut,
        )
    }
    openFolder?.let { folder ->
        val live = state.pages.flatten().filterIsInstance<HomeEntry.Folder>().firstOrNull { it.itemId == folder.itemId }
        if (live == null) {
            openFolder = null
        } else {
            FolderSheet(
                folder = live,
                onLaunch = { app, bounds -> viewModel.launch(app, bounds?.toAndroidRect(), launchOptions(view, bounds)) },
                onLongPress = { app -> menu = Triple(app, live, HomeSurface.Folder) },
                onRename = { title -> viewModel.renameFolder(live.itemId, title) },
                onDismiss = { openFolder = null },
            )
        }
    }
    if (showPrayerSheet) {
        PrayerSheet(state, onEdit = { showPrayerSheet = false; onOpenSettings(HomeDestinations.SETTINGS_PRAYER) }, onDismiss = { showPrayerSheet = false })
    }
    if (showCustomize) {
        CustomizeSheet(
            settings = state.settings,
            onUpdate = viewModel::updateSettings,
            onArrange = { showCustomize = false; editing = true },
            onAllSettings = { showCustomize = false; onOpenSettings(null) },
            onDismiss = { showCustomize = false },
        )
    }
}

@Composable
private fun actionsFor(
    app: LauncherApp,
    entry: HomeEntry?,
    surface: HomeSurface,
    viewModel: HomeViewModel,
    context: Context,
    onEdit: () -> Unit,
): List<SheetAction> = buildList {
    when (surface) {
        HomeSurface.Page -> entry?.let {
            add(SheetAction(stringResource(R.string.home_menu_edit), NoorIcons.Pages, onClick = onEdit))
            add(SheetAction(stringResource(UiR.string.menu_remove_from_home), NoorIcons.Close) { viewModel.removeItem(it.itemId) })
        }
        HomeSurface.Dock -> entry?.let {
            add(SheetAction(stringResource(R.string.home_menu_edit), NoorIcons.Pages, onClick = onEdit))
            add(SheetAction(stringResource(UiR.string.menu_remove_from_dock), NoorIcons.Close) { viewModel.removeItem(it.itemId) })
        }
        HomeSurface.Folder -> entry?.let { add(SheetAction(stringResource(UiR.string.menu_remove_from_folder), NoorIcons.Folder) { viewModel.moveOutOfFolder(it.itemId, app) }) }
        HomeSurface.Suggestion -> {
            add(SheetAction(stringResource(UiR.string.menu_add_to_home), NoorIcons.Plus) { viewModel.addToHome(app) })
            add(SheetAction(stringResource(UiR.string.menu_add_to_dock), NoorIcons.Plus) { viewModel.addToDock(app) })
        }
    }
    add(SheetAction(stringResource(UiR.string.menu_app_info), NoorIcons.Info) { viewModel.openAppInfo(app) })
    add(SheetAction(stringResource(UiR.string.menu_hide), NoorIcons.EyeOff) { viewModel.hide(app) })
    if (viewModel.canUninstall(app)) {
        add(SheetAction(stringResource(UiR.string.menu_uninstall), NoorIcons.Trash, destructive = true) {
            viewModel.uninstallIntent(app)?.let(context::startSafely)
        })
    }
}

internal fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
