package com.noor.launcher.feature.widgets

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.islamic.tasbih.TasbihTick
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.currentLocale
import java.time.temporal.WeekFields

/**
 * Smart Tools, NOOR's widget panel left of the home screen. [open] turns false the moment it
 * starts to close, so its sheets go at once instead of lingering over the closing panel.
 * [startEditing] opens it ready to add and arrange widgets.
 */
@Composable
fun SmartToolsRoute(
    open: Boolean,
    startEditing: Boolean,
    onClose: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenIslamic: (destination: String) -> Unit,
    onOpenSettings: (destination: String) -> Unit,
    /** Opens NOOR AI; with a question, asks it (the NOOR AI widget). */
    onOpenNoorAi: (question: String?) -> Unit,
    /** Opens a page of NOOR's spaces by its WidgetDestinations id (the tasks widget). */
    onOpenSpaces: (destination: String) -> Unit,
    onAddAppWidget: (provider: WidgetProvider, size: WidgetSize) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SmartToolsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val locale = currentLocale()
    val motion = Noor.motion
    val scroll = rememberScrollState()
    val hapticsOn = LocalHapticsEnabled.current
    var editing by rememberSaveable { mutableStateOf(startEditing) }
    var galleryOpen by rememberSaveable { mutableStateOf(false) }
    var menuFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var removing by rememberSaveable { mutableStateOf<Long?>(null) }
    val host = viewModel.host

    // App widgets update only while their host listens: while Smart Tools is on screen.
    LifecycleStartEffect(host) {
        host.startListening()
        onStopOrDispose { host.stopListening() }
    }
    LaunchedEffect(Unit) { viewModel.onShown() }
    LaunchedEffect(locale) { viewModel.setFirstDayOfWeek(WeekFields.of(locale).firstDayOfWeek) }
    LaunchedEffect(galleryOpen) { viewModel.setGalleryOpen(galleryOpen) }
    DisposableEffect(viewModel) { onDispose { viewModel.setGalleryOpen(false) } }
    LaunchedEffect(open) {
        if (!open) {
            galleryOpen = false
            menuFor = null
            removing = null
        }
    }
    // A widget just added goes on top: show it.
    var known by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(state.widgets, state.loaded) {
        if (!state.loaded) return@LaunchedEffect
        val ids = state.widgets.mapTo(HashSet()) { it.id }
        val before = known
        known = ids
        if (before != null && ids.any { it !in before }) scroll.animateScrollTo(0, motion.standard())
    }
    val currentEditing by rememberUpdatedState(editing)
    BackHandler(enabled = open) { if (currentEditing) editing = false else onClose() }

    val names = NoorWidgetKind.entries.associateWith { stringResource(it.nameRes) }
    val unavailable = stringResource(R.string.tools_unavailable)
    val labelOf: (SmartWidget) -> String = { widget ->
        when (widget) {
            is SmartWidget.Noor -> names.getValue(widget.kind)
            is SmartWidget.App -> state.appWidgets[widget.id]?.label ?: unavailable
        }
    }
    val currentState by rememberUpdatedState(state)
    // The global "touch feedback" switch wins over the tasbih's own.
    val currentHaptics by rememberUpdatedState(hapticsOn)
    val actions = remember(context, view, onOpenIslamic, onOpenSettings, onOpenNoorAi, onOpenSpaces) {
        WidgetActions(
            openIslamic = onOpenIslamic,
            openSettings = onOpenSettings,
            openNoorAi = onOpenNoorAi,
            openTasks = { adding -> onOpenSpaces(if (adding) WidgetDestinations.SPACES_TASKS_NEW else WidgetDestinations.SPACES_TASKS) },
            completeTask = { id ->
                if (currentHaptics) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
                viewModel.completeTask(id)
            },
            sendMedia = { command -> viewModel.sendMedia(command) },
            openPlayer = { viewModel.openPlayer() },
            openClock = { viewModel.openClock() },
            openBatteryUsage = { context.startFirst(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) },
            tapTasbih = {
                val tick = viewModel.tapTasbih()
                if (tick != null && currentHaptics && currentState.tasbihHaptics) view.feel(tick)
            },
        )
    }
    val callbacks = SmartToolsCallbacks(
        onClose = onClose,
        onSearch = onOpenSearch,
        onEditingChange = { editing = it },
        onAdd = { galleryOpen = true },
        onMenu = { menuFor = it.id },
        onRemove = { removing = it.id },
        onReorder = viewModel::reorder,
        onOpenLocked = { widget -> if (viewModel.openLocked(widget)) onClose() },
    )

    BoxWithConstraints(modifier) {
        val frame = remember(maxWidth) { frameFor(maxWidth.value) }
        SmartToolsScreen(
            state = state,
            editing = editing,
            frame = frame,
            host = host,
            actions = actions,
            callbacks = callbacks,
            labelOf = labelOf,
            scroll = scroll,
        )

        val menuWidget = menuFor?.let { id -> state.widgets.firstOrNull { it.id == id } }
        if (open && menuWidget != null) {
            val info = (menuWidget as? SmartWidget.App)?.let { state.appWidgets[it.id] }
            val kind = (menuWidget as? SmartWidget.Noor)?.kind
            WidgetMenuSheet(
                title = labelOf(menuWidget),
                subtitle = info?.appLabel,
                icon = kind?.icon ?: NoorIcons.Widgets,
                islamic = kind?.isIslamic == true,
                sizes = kind?.sizes ?: info?.spec?.sizesIn(frame) ?: listOf(menuWidget.size),
                current = menuWidget.size,
                editing = editing,
                onResize = { size -> viewModel.resize(menuWidget.id, size) },
                onSettings = (menuWidget as? SmartWidget.App)?.takeIf { info?.reconfigurable == true }?.let { app ->
                    { context.findActivity()?.let { viewModel.reconfigure(it, app.appWidgetId) } }
                },
                onOpenTasbih = if (kind == NoorWidgetKind.TASBIH) ({ onOpenIslamic(WidgetDestinations.ISLAMIC_TASBIH) }) else null,
                onEditTools = { editing = true },
                onRemove = { removing = menuWidget.id },
                onDismiss = { menuFor = null },
            )
        }

        val removed = removing?.let { id -> state.widgets.firstOrNull { it.id == id } }
        if (open && removed != null) {
            NoorConfirmDialog(
                title = stringResource(R.string.tools_remove_title),
                message = stringResource(R.string.tools_remove_body, labelOf(removed)),
                confirmLabel = stringResource(R.string.tools_remove),
                dismissLabel = stringResource(R.string.tools_cancel),
                onConfirm = {
                    viewModel.remove(removed.id)
                    removing = null
                },
                onDismiss = { removing = null },
            )
        }

        if (open && galleryOpen) {
            WidgetGallery(
                state = state,
                frame = frame,
                host = host,
                loadApps = { viewModel.galleryApps(locale) },
                loadPreview = { provider ->
                    val metrics = resources.displayMetrics
                    viewModel.galleryPreview(provider, metrics.densityDpi, metrics.widthPixels)
                },
                onAddNoor = { kind, size ->
                    galleryOpen = false
                    viewModel.addNoor(kind, size)
                },
                onAddApp = { provider, size ->
                    galleryOpen = false
                    onAddAppWidget(provider, size)
                },
                onDismiss = { galleryOpen = false },
            )
        }
    }
}

/** A light tick for each count, a firmer one when a round is complete. */
private fun android.view.View.feel(tick: TasbihTick) {
    val type = when {
        tick == TasbihTick.COUNT -> HapticFeedbackConstants.KEYBOARD_TAP
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        else -> HapticFeedbackConstants.LONG_PRESS
    }
    performHapticFeedback(type)
}

/** Starts the first of [intents] the phone can open; false if none. */
internal fun Context.startFirst(vararg intents: Intent): Boolean = intents.any { intent ->
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
