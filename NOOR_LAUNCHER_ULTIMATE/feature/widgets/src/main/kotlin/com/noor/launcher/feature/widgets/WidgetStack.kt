package com.noor.launcher.feature.widgets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.model.SmartToolsLayout
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetFrame
import com.noor.launcher.core.ui.LocalHapticsEnabled

/** Where a widget sits in the stack, in px from the stack's top-left corner (not mirrored). */
internal data class Slot(val x: Int, val y: Int, val width: Int, val height: Int) {
    val topLeft: IntOffset get() = IntOffset(x, y)

    operator fun contains(point: Offset): Boolean = point.x >= x && point.x < x + width && point.y >= y && point.y < y + height
}

/** The stack laid out: each widget's slot, and the height of them all. */
internal data class StackLayout(val slots: Map<Long, Slot>, val height: Int)

/**
 * Lays [widgets] out in their order: two small ones side by side (the first at the start edge, on
 * the right in Arabic), every other size across the full width, [WidgetFrame.gap] between them.
 */
internal fun layoutStack(widgets: List<SmartWidget>, frame: WidgetFrame, density: Density, rtl: Boolean): StackLayout {
    fun px(dp: Float): Int = with(density) { dp.dp.roundToPx() }
    val total = px(frame.width)
    val gap = px(frame.gap)
    val slots = LinkedHashMap<Long, Slot>()
    var y = 0
    SmartToolsLayout.rows(widgets).forEachIndexed { row, items ->
        if (row > 0) y += gap
        val height = px(frame.heightOf(items.first().size))
        items.forEachIndexed { index, widget ->
            val width = px(frame.widthOf(widget.size))
            // The second of a pair sits on the end edge, so the pair spans the width exactly.
            val fromStart = if (index == 0) 0 else total - width
            slots[widget.id] = Slot(if (rtl) total - fromStart - width else fromStart, y, width, height)
        }
        y += height
    }
    return StackLayout(slots, y)
}

/**
 * A widget held or moved. While one is dragged, [order] is the stack's order; after the drop
 * [settling] keeps the new order on screen until the stored one catches up. [pointer] is the finger
 * in the stack's coordinates and [grab] where it holds the widget, from its top-left corner.
 */
@Stable
internal class StackDrag {
    var lifted by mutableStateOf<Long?>(null)
    var dragged by mutableStateOf<Long?>(null)
    var order by mutableStateOf<List<Long>?>(null)
    var settling by mutableStateOf<List<Long>?>(null)
    var pointer by mutableStateOf(Offset.Zero)
    var grab: Offset = Offset.Zero

    /** Where the dragged widget was let go, so it glides to its place from there. */
    var droppedAt: Pair<Long, IntOffset>? = null

    /** The widget last displaced: it is not displaced again until the finger has left it (no ping-pong). */
    private var lastOver: Long? = null

    /** Moves the dragged widget to the place of the one under the finger. */
    fun retarget(layoutFor: (List<Long>) -> StackLayout) {
        val id = dragged ?: return
        val current = order ?: return
        val over = layoutFor(current).slots.entries.firstOrNull { (key, slot) -> key != id && pointer in slot }?.key
        if (over == null) {
            lastOver = null
            return
        }
        if (over == lastOver) return
        lastOver = over
        order = current.toMutableList().apply {
            remove(id)
            add(current.indexOf(over), id)
        }
    }

    fun end() {
        lifted = null
        dragged = null
        order = null
        lastOver = null
    }
}

/** What a press became before the long-press time ran out. */
private enum class Press { RELEASED, MOVED, CANCELLED }

private suspend fun AwaitPointerEventScope.awaitPressEnd(down: PointerInputChange, slop: Float, consumeRelease: Boolean): Press {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || event.changes.size > 1) return Press.CANCELLED
        if (!change.pressed) {
            if (consumeRelease) change.consume()
            return Press.RELEASED
        }
        if ((change.position - down.position).getDistance() > slop) return Press.MOVED
    }
}

/**
 * The widgets of Smart Tools. Long-press one to lift it: let go to open its menu, or move to drag
 * it to a new place while the others glide out of its way (moving starts arranging, [editing]).
 * While arranging a tap opens the menu too, and each widget shows a remove badge. Near the top or
 * bottom of [viewport] the panel scrolls along with a dragged widget.
 *
 * The press is watched before the widgets see it, as a launcher does with app widgets: once it is
 * a long press, the widget (an app's view included) is told the touch was cancelled, so letting go
 * never also taps it, and the scroll and the closing swipe stay still.
 */
@Composable
internal fun WidgetStack(
    widgets: List<SmartWidget>,
    frame: WidgetFrame,
    editing: Boolean,
    scroll: ScrollState,
    viewport: () -> Rect?,
    labelOf: (SmartWidget) -> String,
    onMenu: (SmartWidget) -> Unit,
    onRemove: (SmartWidget) -> Unit,
    onStartEditing: () -> Unit,
    onReorder: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (widget: SmartWidget, widthDp: Float, heightDp: Float) -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drag = remember { StackDrag() }
    val byId = remember(widgets) { widgets.associateBy { it.id } }
    val storedOrder = remember(widgets) { widgets.map { it.id } }
    // The stored order has caught up with a drop (or changed some other way).
    LaunchedEffect(storedOrder) { drag.settling = null }
    val layoutFor: (List<Long>) -> StackLayout = remember(byId, frame, density, rtl) {
        { ids -> layoutStack(ids.mapNotNull(byId::get) + byId.values.filter { it.id !in ids }, frame, density, rtl) }
    }
    val shownOrder = drag.order ?: drag.settling ?: storedOrder
    val layout = remember(shownOrder, layoutFor) { layoutFor(shownOrder) }
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val badgePx = with(density) { BADGE_TARGET.roundToPx() }
    val badgeOutsetPx = with(density) { BADGE_OUTSET.roundToPx() }

    // Read by the gesture, which must not restart when these change mid-drag.
    val currentEditing by rememberUpdatedState(editing)
    val currentLayout by rememberUpdatedState(layout)
    val currentLayoutFor by rememberUpdatedState(layoutFor)
    val currentOrder by rememberUpdatedState(shownOrder)
    val currentStored by rememberUpdatedState(storedOrder)
    val currentById by rememberUpdatedState(byId)
    val onMenuNow by rememberUpdatedState(onMenu)
    val onStartEditingNow by rememberUpdatedState(onStartEditing)
    val onReorderNow by rememberUpdatedState(onReorder)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // A dragged widget near an edge of the panel scrolls it, and the widget stays under the finger.
    val dragging = drag.dragged != null
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        val edge = with(density) { AUTOSCROLL_EDGE.toPx() }
        val step = with(density) { AUTOSCROLL_STEP.toPx() }
        while (drag.dragged != null) {
            withFrameNanos { }
            val bounds = viewport() ?: continue
            val finger = coordinates?.takeIf { it.isAttached }?.localToWindow(drag.pointer) ?: continue
            val delta = when {
                finger.y < bounds.top + edge -> -step
                finger.y > bounds.bottom - edge -> step
                else -> 0f
            }
            if (delta == 0f) continue
            val moved = scroll.scrollBy(delta)
            if (moved != 0f) {
                drag.pointer += Offset(0f, moved)
                drag.retarget(currentLayoutFor)
            }
        }
    }

    val halo = if (editing && !Noor.motion.reduced) {
        rememberInfiniteTransition(label = "halo").animateFloat(HALO_LOW, HALO_HIGH, Noor.motion.pulse(), label = "halo").value
    } else {
        HALO_LOW
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(with(density) { layout.height.toDp() })
            .onGloballyPositioned { coordinates = it }
            .pointerInput(drag) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val (id, slot) = currentLayout.slots.entries.firstOrNull { down.position in it.value } ?: return@awaitEachGesture
                    // The remove badge answers its own taps while arranging.
                    val badgeLeft = if (rtl) slot.x + slot.width + badgeOutsetPx - badgePx else slot.x - badgeOutsetPx
                    val badgeTop = slot.y - badgeOutsetPx
                    val onBadge = down.position.x >= badgeLeft && down.position.x < badgeLeft + badgePx &&
                        down.position.y >= badgeTop && down.position.y < badgeTop + badgePx
                    if (currentEditing && onBadge) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val press = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        // While arranging a tap opens the menu, and the widget itself never sees it.
                        awaitPressEnd(down, slop, consumeRelease = currentEditing)
                    }
                    if (press != null) {
                        // A tap, a scroll or a swipe that closes Smart Tools: only a tap is ours, while arranging.
                        if (press == Press.RELEASED && currentEditing) currentById[id]?.let(onMenuNow)
                        return@awaitEachGesture
                    }
                    if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.lifted = id
                    drag.grab = down.position - Offset(slot.x.toFloat(), slot.y.toFloat())
                    drag.pointer = down.position
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        event.changes.forEach { it.consume() }
                        if (change == null || !change.pressed) break
                        drag.pointer = change.position
                        if (!moved && (change.position - down.position).getDistance() > slop) {
                            moved = true
                            if (!currentEditing) onStartEditingNow()
                            drag.order = currentOrder
                            drag.dragged = id
                        }
                        if (moved) drag.retarget(currentLayoutFor)
                    }
                    if (moved) {
                        val order = drag.order
                        drag.droppedAt = id to (drag.pointer - drag.grab).round()
                        if (order != null && order != currentStored) {
                            drag.settling = order
                            onReorderNow(order)
                        }
                        drag.end()
                    } else {
                        drag.end()
                        currentById[id]?.let(onMenuNow)
                    }
                }
            },
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        // Composed in a fixed order so a drag never moves a widget's composition (or its touch).
        widgets.sortedBy { it.id }.forEach { widget ->
            val slot = layout.slots[widget.id] ?: return@forEach
            key(widget.id) {
                StackItem(widget, slot, drag, editing, halo, labelOf(widget), shownOrder, onMenu, onRemove, onReorder, content)
            }
        }
    }
}

@Composable
private fun StackItem(
    widget: SmartWidget,
    slot: Slot,
    drag: StackDrag,
    editing: Boolean,
    halo: Float,
    label: String,
    order: List<Long>,
    onMenu: (SmartWidget) -> Unit,
    onRemove: (SmartWidget) -> Unit,
    onReorder: (List<Long>) -> Unit,
    content: @Composable (widget: SmartWidget, widthDp: Float, heightDp: Float) -> Unit,
) {
    val density = LocalDensity.current
    val motion = Noor.motion
    val colors = Noor.colors
    val dragged = drag.dragged == widget.id
    val lifted = dragged || drag.lifted == widget.id
    val position = remember { Animatable(slot.topLeft, IntOffset.VectorConverter) }
    LaunchedEffect(slot.topLeft, dragged) {
        if (dragged) return@LaunchedEffect
        drag.droppedAt?.takeIf { it.first == widget.id }?.let { (_, at) ->
            drag.droppedAt = null
            position.snapTo(at)
        }
        position.animateTo(slot.topLeft, motion.settle())
    }
    val scale by animateFloatAsState(if (lifted) LIFT_SCALE else 1f, motion.responsive(), label = "lift")
    val widthDp = with(density) { slot.width.toDp() }
    val heightDp = with(density) { slot.height.toDp() }
    val index = order.indexOf(widget.id)
    val moveUp = stringResource(R.string.tools_move_up)
    val moveDown = stringResource(R.string.tools_move_down)
    val removeLabel = stringResource(R.string.tools_remove_named, label)
    val optionsLabel = stringResource(R.string.tools_options)
    Box(
        Modifier
            .absoluteOffset { if (dragged) (drag.pointer - drag.grab).round() else position.value }
            .zIndex(if (lifted) 1f else 0f)
            .size(widthDp, heightDp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (lifted) LIFT_SHADOW.toPx() else 0f
                shape = NoorShapes.large
            }
            .then(if (editing) Modifier.border(HALO_WIDTH, colors.accentGlow.copy(alpha = halo), NoorShapes.large) else Modifier),
    ) {
        // What a long press and a drag do, for TalkBack: on the widget's own node (see WidgetSurface).
        val actions = buildList {
            add(CustomAccessibilityAction(optionsLabel) { onMenu(widget); true })
            if (index > 0) add(CustomAccessibilityAction(moveUp) { onReorder(order.moved(index, index - 1)); true })
            if (index in 0 until order.lastIndex) add(CustomAccessibilityAction(moveDown) { onReorder(order.moved(index, index + 1)); true })
            add(CustomAccessibilityAction(removeLabel) { onRemove(widget); true })
        }
        CompositionLocalProvider(LocalStackActions provides actions) {
            content(widget, widthDp.value, heightDp.value)
        }
        // On the corner, half outside, as iOS has it: it never covers what the widget shows.
        if (editing) RemoveBadge(removeLabel, Modifier.align(Alignment.TopStart).offset(-BADGE_OUTSET, -BADGE_OUTSET)) { onRemove(widget) }
    }
}

/** A widget's remove badge while arranging: a minus on its start corner, in a finger-sized target. */
@Composable
private fun RemoveBadge(label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = Noor.colors
    Box(
        modifier
            .size(BADGE_TARGET)
            .clip(NoorShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(BADGE_SIZE)
                .clip(NoorShapes.pill)
                .background(colors.sheet)
                .border(1.dp, colors.glassBorderTop, NoorShapes.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Minus, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

/** The arranging actions of the widget being drawn (options, move, remove), for its accessibility node. */
internal val LocalStackActions = staticCompositionLocalOf<List<CustomAccessibilityAction>> { emptyList() }

private fun List<Long>.moved(from: Int, to: Int): List<Long> = toMutableList().apply { add(to, removeAt(from)) }

private val BADGE_TARGET = 44.dp
private val BADGE_SIZE = 26.dp
/** How far the badge's target reaches past the widget's corner: the minus's centre sits 6 dp inside it. */
private val BADGE_OUTSET = 16.dp
private val HALO_WIDTH = 1.5.dp
private val LIFT_SHADOW = 18.dp
private val AUTOSCROLL_EDGE = 72.dp
private val AUTOSCROLL_STEP = 10.dp
private const val LIFT_SCALE = 1.03f
private const val HALO_LOW = 0.22f
private const val HALO_HIGH = 0.6f
