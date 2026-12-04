package com.noor.launcher.feature.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.noor.launcher.core.model.HomeGesture
import kotlin.math.abs

/** Where a touch sequence began, relative to the areas Android keeps for its own gestures. */
internal enum class StartZone {
    /** The free home surface. */
    NONE,

    /** The left or right edge, where a sideways swipe is Android's Back gesture. */
    SIDE,

    /** The top or bottom edge: the notification shade, Home and Recents belong to Android. */
    TOP_OR_BOTTOM,
}

/** How far Android's gesture areas reach into the home surface on each side, in pixels. */
internal data class GestureEdges(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    companion object {
        val None = GestureEdges(0f, 0f, 0f, 0f)
    }
}

/** Which of Android's gesture areas, if any, [position] on a surface of [size] lies in. */
internal fun startZone(position: Offset, size: IntSize, edges: GestureEdges): StartZone = when {
    position.y < edges.top || position.y > size.height - edges.bottom -> StartZone.TOP_OR_BOTTOM
    position.x < edges.left || position.x > size.width - edges.right -> StartZone.SIDE
    else -> StartZone.NONE
}

/** Distances in pixels, speeds in pixels per second. */
internal data class GestureThresholds(
    val touchSlop: Float,
    /** A swipe at least this long counts at any speed. */
    val swipeDistance: Float,
    /** A shorter swipe counts as a flick when it is at least this long… */
    val flickDistance: Float,
    /** …and this fast as the finger lifts. */
    val flickVelocity: Float,
    /** For a pinch the fingers must end up this close, as a share of where they started… */
    val pinchRatio: Float,
    /** …and come at least this much closer. */
    val pinchTravel: Float,
) {
    companion object {
        /** [density] is pixels per dp. */
        fun forDensity(density: Float, touchSlop: Float) = GestureThresholds(
            touchSlop = touchSlop,
            swipeDistance = 56f * density,
            flickDistance = 24f * density,
            flickVelocity = 1_000f * density,
            pinchRatio = 0.7f,
            pinchTravel = 48f * density,
        )
    }
}

/** One pointer in one touch event; [id] stays the same from its down to its up. */
internal data class TouchPoint(val id: Long, val position: Offset, val pressed: Boolean)

/**
 * Follows one touch sequence on the home surface, from the first finger down to the last one up,
 * and says which [HomeGesture] it was. Pure Kotlin, so every rule is unit-tested on synthetic
 * traces; [HomeGestureInput] feeds it real touches.
 *
 * * **One finger, mostly up or down**, past the touch slop: the home surface claims it ([claims]),
 *   so nothing underneath reacts. On release, far or fast enough is a swipe up or down.
 * * **One finger that something underneath took first** — the pages turning, a Today page that
 *   scrolls at large text sizes, an icon being dragged: those keep it. Only the movement they could
 *   not use, because they were already at their end ([addLeftover]), can still be a gesture:
 *   sideways past the first or last page, or up or down at the end of a scrolled page. So a page
 *   turn is never taken away.
 * * **Two fingers**: claimed the moment the second one lands ([preempts]), before the pages see
 *   it, so they don't turn under a pinch. On release: fingers that came together are a pinch,
 *   fingers that both moved down are a two-finger swipe down.
 * * **Three or more fingers** are never a NOOR gesture: XOS uses three fingers for screenshots.
 * * A sequence that Android took over ([finish] with `cancelled`), that began in one of Android's
 *   gesture areas ([StartZone]), or that began while the home is being arranged does nothing.
 *   While arranging (`blocked`) the sequence is still claimed as usual, so that a swipe is not
 *   mistaken for the tap that ends edit mode; it just never becomes a gesture.
 *
 * Taps, double taps and long presses are recognised by the tap detector next to it.
 */
internal class HomeGestureTracker(
    private val thresholds: GestureThresholds,
    private val rtl: Boolean,
) {
    enum class Mode { PENDING, VERTICAL, CHILD, TWO_FINGERS, MANY_FINGERS, IGNORED }

    var mode: Mode = Mode.PENDING
        private set

    /** The home surface owns this sequence: consume it, so nothing underneath reacts. */
    val claims: Boolean get() = mode == Mode.VERTICAL || preempts

    /** Consume before anything underneath sees the event (the pages must not move under fingers). */
    val preempts: Boolean get() = mode == Mode.TWO_FINGERS || mode == Mode.MANY_FINGERS

    private var startZone = StartZone.NONE
    private var blocked = false
    private var primary = 0L
    private val downAt = HashMap<Long, Offset>()
    private val lastAt = HashMap<Long, Offset>()
    /** The first finger's recent positions while it is down, for its speed as it lifts. */
    private val samples = ArrayDeque<Sample>()
    private var lastTime = 0L
    private var pair: Pair<Long, Long>? = null
    private var pairStart: Pair<Offset, Offset>? = null
    private var pairEnd: Pair<Offset, Offset>? = null
    private var leftover = Offset.Zero

    private data class Sample(val time: Long, val position: Offset)

    /** The first finger went down; [blocked] while the home is being arranged or an icon is held. */
    fun start(time: Long, point: TouchPoint, zone: StartZone, blocked: Boolean = false) {
        primary = point.id
        downAt[point.id] = point.position
        lastAt[point.id] = point.position
        samples.addLast(Sample(time, point.position))
        lastTime = time
        startZone = zone
        this.blocked = blocked
        mode = if (zone == StartZone.TOP_OR_BOTTOM) Mode.IGNORED else Mode.PENDING
    }

    /** A later touch event, before anything underneath has handled it. */
    fun onEvent(time: Long, points: List<TouchPoint>) {
        lastTime = time
        for (point in points) {
            downAt.getOrPut(point.id) { point.position }
            lastAt[point.id] = point.position
        }
        points.firstOrNull { it.id == primary && it.pressed }?.let { addSample(time, it.position) }
        if (mode == Mode.IGNORED) return
        val pressed = points.filter { it.pressed }
        when {
            pressed.size >= 3 -> {
                freezePair()
                mode = Mode.MANY_FINGERS
            }
            pressed.size == 2 && (mode == Mode.PENDING || mode == Mode.VERTICAL || mode == Mode.CHILD) -> {
                val (a, b) = pressed
                pair = a.id to b.id
                pairStart = a.position to b.position
                mode = Mode.TWO_FINGERS
            }
        }
        if (mode == Mode.TWO_FINGERS) {
            val (a, b) = pair ?: return
            if (points.any { (it.id == a || it.id == b) && !it.pressed }) freezePair()
        }
    }

    /** The same event after everything underneath handled it; [taken] when something consumed it. */
    fun afterChildren(taken: Boolean) {
        if (mode != Mode.PENDING) return
        if (taken) {
            mode = Mode.CHILD
            return
        }
        val moved = (lastAt[primary] ?: return) - (downAt[primary] ?: return)
        if (moved.getDistance() > thresholds.touchSlop) {
            mode = if (abs(moved.y) > abs(moved.x)) Mode.VERTICAL else Mode.CHILD
        }
    }

    /** Movement that the pages, or a scrolling page, could not use because they were at their end. */
    fun addLeftover(delta: Offset) {
        if (mode == Mode.PENDING || mode == Mode.CHILD) leftover += delta
    }

    /** All fingers are up (or Android took the sequence over: [cancelled]). */
    fun finish(cancelled: Boolean): HomeGesture? {
        if (cancelled || blocked) return null
        return when (mode) {
            Mode.VERTICAL -> vertical(lastAt.getValue(primary) - downAt.getValue(primary), velocity())
            Mode.CHILD -> fromLeftover()
            Mode.TWO_FINGERS -> twoFingers()
            Mode.PENDING, Mode.MANY_FINGERS, Mode.IGNORED -> null
        }
    }

    private fun addSample(time: Long, position: Offset) {
        while (samples.isNotEmpty() && samples.first().time < time - VELOCITY_WINDOW_MS) samples.removeFirst()
        samples.addLast(Sample(time, position))
    }

    /**
     * The first finger's speed as it lifted, over its last [VELOCITY_WINDOW_MS] down: a quick flick
     * at the end of a slow drag still counts, and a finger that rested that long before lifting
     * has no speed at all.
     */
    private fun velocity(): Offset {
        val recent = samples.filter { it.time >= lastTime - VELOCITY_WINDOW_MS }
        if (recent.size < 2) return Offset.Zero
        val seconds = (recent.last().time - recent.first().time) / 1_000f
        return if (seconds <= 0f) Offset.Zero else (recent.last().position - recent.first().position) / seconds
    }

    private fun freezePair() {
        if (pairEnd != null) return
        val (a, b) = pair ?: return
        pairEnd = lastAt.getValue(a) to lastAt.getValue(b)
    }

    private fun passes(distance: Float, speed: Float): Boolean =
        distance >= thresholds.swipeDistance || (distance >= thresholds.flickDistance && speed >= thresholds.flickVelocity)

    private fun vertical(moved: Offset, velocity: Offset): HomeGesture? = when {
        abs(moved.y) <= abs(moved.x) -> null
        passes(-moved.y, -velocity.y) -> HomeGesture.SWIPE_UP
        passes(moved.y, velocity.y) -> HomeGesture.SWIPE_DOWN
        else -> null
    }

    private fun fromLeftover(): HomeGesture? {
        val velocity = velocity()
        if (abs(leftover.y) > abs(leftover.x)) return vertical(leftover, velocity)
        // Android's Back gesture area: a sideways swipe from there is Back's, never ours.
        if (startZone == StartZone.SIDE) return null
        // Toward the page before: a finger moving right in a left-to-right layout, left in Arabic.
        val backward = if (rtl) -leftover.x else leftover.x
        val backwardSpeed = if (rtl) -velocity.x else velocity.x
        return when {
            passes(backward, backwardSpeed) -> HomeGesture.SWIPE_PAST_FIRST_PAGE
            passes(-backward, -backwardSpeed) -> HomeGesture.SWIPE_PAST_LAST_PAGE
            else -> null
        }
    }

    private fun twoFingers(): HomeGesture? {
        val (a, b) = pair ?: return null
        val (a0, b0) = pairStart ?: return null
        val (a1, b1) = pairEnd ?: (lastAt.getValue(a) to lastAt.getValue(b))
        val spanBefore = (a0 - b0).getDistance()
        val spanAfter = (a1 - b1).getDistance()
        if (spanAfter <= spanBefore * thresholds.pinchRatio && spanBefore - spanAfter >= thresholds.pinchTravel) {
            return HomeGesture.PINCH_IN
        }
        // A two-finger swipe keeps the fingers about as far apart as they started.
        val steady = spanAfter >= spanBefore * thresholds.pinchRatio && spanAfter * thresholds.pinchRatio <= spanBefore
        val movedA = a1 - a0
        val movedB = b1 - b0
        val together = (movedA + movedB) / 2f
        val half = thresholds.swipeDistance / 2
        return if (steady && together.y >= thresholds.swipeDistance && together.y > abs(together.x) && movedA.y >= half && movedB.y >= half) {
            HomeGesture.TWO_FINGER_SWIPE_DOWN
        } else {
            null
        }
    }

    private companion object {
        const val VELOCITY_WINDOW_MS = 50L
    }
}
