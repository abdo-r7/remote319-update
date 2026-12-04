package com.noor.launcher.feature.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.noor.launcher.core.model.HomeGesture

/**
 * Connects [HomeGestureTracker] to real touches on the home surface.
 *
 * Every event is seen twice: first before anything underneath it (the pages, the icons, the tap
 * detector), where a second finger is claimed at once so the pages don't turn under a pinch; and
 * again after them, to learn whether one of them took the touch. Movement the pages could not use,
 * because they were at their end, arrives through nested scrolling ([leftovers]).
 */
@Stable
internal class HomeGestureInput {
    private var tracker: HomeGestureTracker? = null

    /** Install on the surface that holds the pages, so their unused movement reaches the tracker. */
    val leftovers: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) tracker?.addLeftover(available)
            // Never consumed: the pages keep their stretch at the end, which shows the swipe is felt.
            return Offset.Zero
        }
    }

    /**
     * Runs for as long as the surface is shown. [enabled] is false while the home is being
     * arranged or an icon is held; [edges] gives how far Android's gesture areas reach in.
     */
    suspend fun PointerInputScope.detect(
        enabled: () -> Boolean,
        rtl: Boolean,
        edges: (Density) -> GestureEdges,
        onGesture: (HomeGesture) -> Unit,
    ) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val thresholds = GestureThresholds.forDensity(density, viewConfiguration.touchSlop)
            val tracker = HomeGestureTracker(thresholds, rtl)
            tracker.start(down.uptimeMillis, down.toPoint(), startZone(down.position, size, edges(this)), blocked = !enabled())
            this@HomeGestureInput.tracker = tracker
            var cancelled = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    // When Android takes a sequence over (its Back or Home gesture, a call coming
                    // in), the touch ends with an "up" that arrives already consumed.
                    if (event.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }) cancelled = true
                    tracker.onEvent(event.changes.first().uptimeMillis, event.changes.map { it.toPoint() })
                    if (tracker.preempts) event.changes.forEach { it.consume() }
                    // The same event again, after the pages, icons and tap detector had it.
                    val after = awaitPointerEvent(PointerEventPass.Main)
                    if (!tracker.preempts) {
                        tracker.afterChildren(taken = after.changes.any { it.isConsumed })
                        if (tracker.claims) after.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                    }
                    if (after.changes.none { it.pressed }) break
                }
            } finally {
                this@HomeGestureInput.tracker = null
            }
            tracker.finish(cancelled)?.let(onGesture)
        }
    }

    private fun PointerInputChange.toPoint() = TouchPoint(id.value, position, pressed)
}

/**
 * How far Android's gesture areas ([systemGestures]: Back at the sides, Home at the bottom, the
 * notification shade at the top) reach into a surface already padded by [padding].
 */
internal fun gestureEdges(density: Density, systemGestures: WindowInsets, padding: WindowInsets): GestureEdges {
    val ltr = LayoutDirection.Ltr
    return GestureEdges(
        left = (systemGestures.getLeft(density, ltr) - padding.getLeft(density, ltr)).coerceAtLeast(0).toFloat(),
        top = (systemGestures.getTop(density) - padding.getTop(density)).coerceAtLeast(0).toFloat(),
        right = (systemGestures.getRight(density, ltr) - padding.getRight(density, ltr)).coerceAtLeast(0).toFloat(),
        bottom = (systemGestures.getBottom(density) - padding.getBottom(density)).coerceAtLeast(0).toFloat(),
    )
}
