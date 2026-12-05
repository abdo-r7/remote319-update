package com.noor.launcher.feature.widgets

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetFrame
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.ui.NoorBottomSheet
import kotlin.math.min
import kotlin.math.roundToInt

/** The widest the stack grows (landscape, tablets): beyond it widgets would stop reading as cards. */
internal const val MAX_STACK_SCREEN_DP = 480f

/** The stack's frame for a window [widthDp] wide. */
internal fun frameFor(widthDp: Float): WidgetFrame = WidgetFrame.forScreen(min(widthDp, MAX_STACK_SCREEN_DP))

/** What the Smart Tools panel asks of its owner. */
internal class SmartToolsCallbacks(
    val onClose: () -> Unit,
    val onSearch: () -> Unit,
    val onEditingChange: (Boolean) -> Unit,
    val onAdd: () -> Unit,
    val onMenu: (SmartWidget) -> Unit,
    val onRemove: (SmartWidget) -> Unit,
    val onReorder: (List<Long>) -> Unit,
    /** A locked app's widget was tapped: its app, through NOOR's lock. */
    val onOpenLocked: (SmartWidget.App) -> Unit = {},
)

internal val NoorWidgetKind.nameRes: Int
    get() = when (this) {
        NoorWidgetKind.PRAYER -> R.string.widget_prayer
        NoorWidgetKind.CLOCK -> R.string.widget_clock
        NoorWidgetKind.QURAN -> R.string.widget_quran
        NoorWidgetKind.CALENDAR -> R.string.widget_calendar
        NoorWidgetKind.BATTERY -> R.string.widget_battery
        NoorWidgetKind.TASBIH -> R.string.widget_tasbih
        NoorWidgetKind.AI -> R.string.widget_ai
        NoorWidgetKind.TASKS -> R.string.widget_tasks
        NoorWidgetKind.MUSIC -> R.string.widget_music
    }

internal val NoorWidgetKind.aboutRes: Int
    get() = when (this) {
        NoorWidgetKind.PRAYER -> R.string.widget_prayer_about
        NoorWidgetKind.CLOCK -> R.string.widget_clock_about
        NoorWidgetKind.QURAN -> R.string.widget_quran_about
        NoorWidgetKind.CALENDAR -> R.string.widget_calendar_about
        NoorWidgetKind.BATTERY -> R.string.widget_battery_about
        NoorWidgetKind.TASBIH -> R.string.widget_tasbih_about
        NoorWidgetKind.AI -> R.string.widget_ai_about
        NoorWidgetKind.TASKS -> R.string.widget_tasks_about
        NoorWidgetKind.MUSIC -> R.string.widget_music_about
    }

internal val NoorWidgetKind.icon: ImageVector
    get() = when (this) {
        NoorWidgetKind.PRAYER -> NoorIcons.Mosque
        NoorWidgetKind.CLOCK -> NoorIcons.Clock
        NoorWidgetKind.QURAN -> NoorIcons.Quran
        NoorWidgetKind.CALENDAR -> NoorIcons.Calendar
        NoorWidgetKind.BATTERY -> NoorIcons.Battery
        NoorWidgetKind.TASBIH -> NoorIcons.Tasbih
        NoorWidgetKind.AI -> NoorIcons.Sparkle
        NoorWidgetKind.TASKS -> NoorIcons.Checklist
        NoorWidgetKind.MUSIC -> NoorIcons.Music
    }

/** Islamic widgets carry the Islamic colour in menus and the gallery. */
internal val NoorWidgetKind.isIslamic: Boolean
    get() = this == NoorWidgetKind.PRAYER || this == NoorWidgetKind.QURAN || this == NoorWidgetKind.CALENDAR || this == NoorWidgetKind.TASBIH

internal val WidgetSize.labelRes: Int
    get() = when (this) {
        WidgetSize.SMALL -> R.string.tools_size_small
        WidgetSize.SLIM -> R.string.tools_size_slim
        WidgetSize.MEDIUM -> R.string.tools_size_medium
        WidgetSize.LARGE -> R.string.tools_size_large
    }

/**
 * Smart Tools: a search field, then the widgets, then Edit. It slides in from the left over the
 * home screen on its own sky (no live blur: it would redraw the home every frame), and a swipe to
 * the left (or Back) sends it away. While [editing], "+" opens the gallery and Done ends it.
 */
@Composable
internal fun SmartToolsScreen(
    state: SmartToolsUiState,
    editing: Boolean,
    frame: WidgetFrame,
    host: WidgetHost,
    actions: WidgetActions,
    callbacks: SmartToolsCallbacks,
    labelOf: (SmartWidget) -> String,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
) {
    val colors = Noor.colors
    val motion = Noor.motion
    val density = LocalDensity.current
    var closeOffset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    var viewport by remember { mutableStateOf<Rect?>(null) }
    val currentEditing by rememberUpdatedState(editing)
    val currentCallbacks by rememberUpdatedState(callbacks)
    val closeVelocity = with(density) { CLOSE_VELOCITY.toPx() }
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                width = it.size.width.toFloat()
                viewport = it.boundsInWindow()
            }
            .absoluteOffset { IntOffset(closeOffset.roundToInt(), 0) }
            // NOOR's night sky, opaque: a see-through veil would leave the home's icons as ghosts
            // (there is no blur to hide them), with a soft light from the top for depth.
            .drawWithCache {
                val sky = Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom))
                val glow = Brush.radialGradient(
                    listOf(colors.accentGlow.copy(alpha = GLOW_ALPHA), colors.accentGlow.copy(alpha = 0f)),
                    center = Offset(size.width / 2, 0f),
                    radius = size.maxDimension * GLOW_REACH,
                )
                onDrawBehind {
                    drawRect(sky)
                    drawRect(glow)
                }
            }
            // The finger moving left takes Smart Tools back where it came from, in both languages.
            .draggable(
                state = rememberDraggableState { delta -> closeOffset = (closeOffset + delta).coerceAtMost(0f) },
                orientation = Orientation.Horizontal,
                onDragStopped = { velocity ->
                    if (closeOffset < -width * CLOSE_FRACTION || velocity < -closeVelocity) {
                        currentCallbacks.onClose()
                    } else {
                        animate(closeOffset, 0f, animationSpec = motion.settle()) { value, _ -> closeOffset = value }
                    }
                },
            )
            // Nothing passes through to the home screen; a tap on empty space ends arranging.
            .pointerInput(Unit) { detectTapGestures { if (currentEditing) currentCallbacks.onEditingChange(false) } },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.width(frame.width.dp)) {
                Spacer(Modifier.height(NoorSpacing.sm))
                if (editing) EditBar(callbacks) else SearchPill(callbacks.onSearch)
                Spacer(Modifier.height(NoorSpacing.lg))
                if (state.loaded && state.widgets.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.tools_empty_title),
                        message = stringResource(R.string.tools_empty_body),
                        icon = NoorIcons.Widgets,
                        modifier = Modifier.fillMaxWidth().padding(top = NoorSpacing.xxxl),
                        action = { NoorPrimaryButton(stringResource(R.string.tools_add), callbacks.onAdd, icon = NoorIcons.Plus) },
                    )
                } else {
                    WidgetStack(
                        widgets = state.widgets,
                        frame = frame,
                        editing = editing,
                        scroll = scroll,
                        viewport = { viewport },
                        labelOf = labelOf,
                        onMenu = callbacks.onMenu,
                        onRemove = callbacks.onRemove,
                        onStartEditing = { callbacks.onEditingChange(true) },
                        onReorder = callbacks.onReorder,
                    ) { widget, w, h ->
                        when (widget) {
                            is SmartWidget.Noor -> NoorWidget(widget.kind, widget.size, state, actions.takeIf { !editing })
                            is SmartWidget.App -> AppWidgetCard(
                                widget,
                                state.appWidgets[widget.id],
                                host,
                                w,
                                h,
                                interactive = !editing,
                                onOpenLocked = { callbacks.onOpenLocked(widget) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(NoorSpacing.xl))
                if (editing) {
                    Text(
                        stringResource(R.string.tools_editing_hint),
                        style = Noor.type.caption,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (state.widgets.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        NoorSecondaryButton(stringResource(R.string.tools_edit), { callbacks.onEditingChange(true) }, icon = NoorIcons.Edit)
                    }
                }
                Spacer(Modifier.height(NoorSpacing.xxxl))
            }
        }
    }
}

/** Search from Smart Tools: opens NOOR's search, as on iOS. */
@Composable
private fun SearchPill(onSearch: () -> Unit) {
    val colors = Noor.colors
    val label = stringResource(R.string.tools_search)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight)
            .glass(colors, NoorShapes.pill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onSearch)
            .padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Text(label, style = Noor.type.body, color = colors.textSecondary)
    }
}

/** While arranging: add on the start side, the title, Done on the end side. */
@Composable
private fun EditBar(callbacks: SmartToolsCallbacks) {
    val colors = Noor.colors
    Row(Modifier.fillMaxWidth().heightIn(min = NoorSizes.searchBarHeight), verticalAlignment = Alignment.CenterVertically) {
        NoorIconButton(NoorIcons.Plus, stringResource(R.string.tools_add), glass = true, onClick = callbacks.onAdd)
        Text(
            stringResource(R.string.tools_title),
            style = Noor.type.titleSmall,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Box(
            Modifier
                .heightIn(min = NoorSizes.touchTarget)
                .clip(NoorShapes.pill)
                .background(colors.accent)
                .clickable(role = Role.Button) { callbacks.onEditingChange(false) }
                .padding(horizontal = NoorSpacing.xl),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.tools_done), style = Noor.type.titleSmall, color = colors.onAccent)
        }
    }
}

/**
 * A widget's long-press menu: its sizes (only those it is made for), then what can be done with
 * it. Every row does something real; there is no "Edit widget" for a widget that has no settings.
 */
@Composable
internal fun WidgetMenuSheet(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    islamic: Boolean,
    sizes: List<WidgetSize>,
    current: WidgetSize,
    editing: Boolean,
    onResize: (WidgetSize) -> Unit,
    onSettings: (() -> Unit)?,
    onOpenTasbih: (() -> Unit)?,
    onEditTools: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Noor.colors
    NoorBottomSheet(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            KindTile(icon, islamic)
            Spacer(Modifier.width(NoorSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = Noor.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = Noor.type.caption, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (sizes.size > 1) {
            Text(
                stringResource(R.string.tools_size),
                style = Noor.type.label,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.xs).semantics { heading() },
            )
            SizePicker(sizes, current, onResize, Modifier.padding(horizontal = NoorSpacing.lg))
            Spacer(Modifier.height(NoorSpacing.md))
        }
        val rows = buildList {
            if (onSettings != null) add(MenuItem(NoorIcons.Tune, stringResource(R.string.tools_widget_settings), onAction = onSettings))
            if (onOpenTasbih != null) add(MenuItem(NoorIcons.Tasbih, stringResource(R.string.tools_open_tasbih), onAction = onOpenTasbih))
            if (!editing) add(MenuItem(NoorIcons.Widgets, stringResource(R.string.tools_edit_tools), onAction = onEditTools))
            add(MenuItem(NoorIcons.Trash, stringResource(R.string.tools_remove), destructive = true, onAction = onRemove))
        }
        Column(Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(colors, NoorShapes.large)) {
            rows.forEachIndexed { index, item ->
                if (index > 0) GroupDivider()
                MenuRow(item.icon, item.label, item.destructive) { onDismiss(); item.onAction() }
            }
        }
        Spacer(Modifier.height(NoorSpacing.xl))
    }
}

/** A widget's glyph on a tinted tile, as rows of the menu and the gallery show it. */
@Composable
internal fun KindTile(icon: ImageVector, islamic: Boolean, modifier: Modifier = Modifier) {
    val tint = if (islamic) Noor.colors.islamic else Noor.colors.accentGlow
    Box(modifier.size(44.dp).clip(NoorShapes.medium).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(NoorSizes.icon))
    }
}

private class MenuItem(val icon: ImageVector, val label: String, val destructive: Boolean = false, val onAction: () -> Unit)

@Composable
private fun MenuRow(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) Noor.colors.danger else Noor.colors.textPrimary
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, style = Noor.type.body, color = color)
    }
}

/** The sizes a widget comes in, each drawn to its proportions: pick one. */
@Composable
internal fun SizePicker(sizes: List<WidgetSize>, current: WidgetSize, onPick: (WidgetSize) -> Unit, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        sizes.forEach { size ->
            val selected = size == current
            val label = stringResource(size.labelRes)
            Column(
                Modifier
                    .weight(1f)
                    .widthIn(min = NoorSizes.touchTarget)
                    .clip(NoorShapes.medium)
                    .then(if (selected) Modifier.background(colors.accent) else Modifier.glass(colors, NoorShapes.medium))
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(size) })
                    .padding(vertical = NoorSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SizeGlyph(size, if (selected) colors.onAccent else colors.textSecondary)
                Spacer(Modifier.height(NoorSpacing.xs))
                Text(label, style = Noor.type.label, color = if (selected) colors.onAccent else colors.textPrimary, maxLines = 1)
            }
        }
    }
}

/** A size in miniature: a small square, a strip, a wide card or a large square. */
@Composable
private fun SizeGlyph(size: WidgetSize, tint: Color) {
    val (w, h) = when (size) {
        WidgetSize.SMALL -> 14.dp to 14.dp
        WidgetSize.SLIM -> 30.dp to 7.dp
        WidgetSize.MEDIUM -> 30.dp to 14.dp
        WidgetSize.LARGE -> 30.dp to 30.dp
    }
    Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(w, h)) {
            val stroke = GLYPH_STROKE.toPx()
            val corner = CornerRadius(GLYPH_CORNER.toPx())
            drawRoundRect(tint.copy(alpha = GLYPH_FILL), cornerRadius = corner)
            drawRoundRect(
                tint,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(this.size.width - stroke, this.size.height - stroke),
                cornerRadius = corner,
                style = Stroke(stroke),
            )
        }
    }
}

private val GLYPH_STROKE = 1.5.dp
private val GLYPH_CORNER = 3.5.dp
private const val GLYPH_FILL = 0.18f
private const val GLOW_ALPHA = 0.10f
private const val GLOW_REACH = 0.6f
private const val CLOSE_FRACTION = 0.3f
private val CLOSE_VELOCITY = 600.dp
