package com.noor.launcher.feature.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.HomeGesture
import org.junit.Test

/**
 * The gesture rules on synthetic touch traces, at the Infinix HOT 60 Pro's density (3 px per dp,
 * 8 dp touch slop): a swipe is 168 px, a flick 72 px at 3000 px/s, a pinch travels 144 px.
 */
class HomeGestureTrackerTest {
    private val thresholds = GestureThresholds.forDensity(density = 3f, touchSlop = 24f)

    /** One finger along [path] (the first point is the down), [stepMillis] apart, then up. */
    private fun oneFinger(
        path: List<Offset>,
        stepMillis: Long = 16,
        rtl: Boolean = false,
        zone: StartZone = StartZone.NONE,
        blocked: Boolean = false,
        takenFrom: Int = Int.MAX_VALUE,
        leftovers: List<Offset> = emptyList(),
        restBeforeUpMillis: Long = 0,
        cancelled: Boolean = false,
        check: (HomeGestureTracker, Int) -> Unit = { _, _ -> },
    ): HomeGesture? {
        val tracker = HomeGestureTracker(thresholds, rtl)
        var time = 0L
        tracker.start(time, TouchPoint(0, path.first(), pressed = true), zone, blocked)
        path.drop(1).forEachIndexed { i, point ->
            time += stepMillis
            tracker.onEvent(time, listOf(TouchPoint(0, point, pressed = true)))
            leftovers.getOrNull(i)?.let(tracker::addLeftover)
            tracker.afterChildren(taken = i >= takenFrom)
            check(tracker, i)
        }
        time += 8 + restBeforeUpMillis
        tracker.onEvent(time, listOf(TouchPoint(0, path.last(), pressed = false)))
        tracker.afterChildren(taken = false)
        return tracker.finish(cancelled)
    }

    private fun line(from: Offset, to: Offset, steps: Int): List<Offset> =
        (0..steps).map { from + (to - from) * (it / steps.toFloat()) }

    private val middle = Offset(540f, 1_400f)

    // One finger, up and down

    @Test
    fun `a long swipe up or down is a swipe at any speed`() {
        assertThat(oneFinger(line(middle, middle + Offset(0f, -300f), 20))).isEqualTo(HomeGesture.SWIPE_UP)
        assertThat(oneFinger(line(middle, middle + Offset(0f, 300f), 20))).isEqualTo(HomeGesture.SWIPE_DOWN)
        // Slow: 300 px over 1.6 s.
        assertThat(oneFinger(line(middle, middle + Offset(0f, -300f), 20), stepMillis = 80)).isEqualTo(HomeGesture.SWIPE_UP)
    }

    @Test
    fun `a short slow drag is nothing`() {
        assertThat(oneFinger(line(middle, middle + Offset(0f, -120f), 20), stepMillis = 30)).isNull()
    }

    @Test
    fun `a short quick flick counts, but not a tiny one`() {
        // 120 px in 32 ms: 3750 px/s.
        assertThat(oneFinger(line(middle, middle + Offset(0f, -120f), 3), stepMillis = 8)).isEqualTo(HomeGesture.SWIPE_UP)
        assertThat(oneFinger(line(middle, middle + Offset(0f, 120f), 3), stepMillis = 8)).isEqualTo(HomeGesture.SWIPE_DOWN)
        // Fast, but under the 72 px a flick needs.
        assertThat(oneFinger(line(middle, middle + Offset(0f, -60f), 3), stepMillis = 4)).isNull()
    }

    @Test
    fun `a swipe that rests before lifting is judged by its distance alone`() {
        assertThat(oneFinger(line(middle, middle + Offset(0f, -120f), 3), stepMillis = 8, restBeforeUpMillis = 300)).isNull()
    }

    @Test
    fun `a slow start that ends in a quick flick counts, judged by the end`() {
        val tracker = HomeGestureTracker(thresholds, rtl = false)
        tracker.start(0, TouchPoint(0, middle, true), StartZone.NONE)
        var time = 0L
        var y = 0f
        // 30 px over 300 ms, then 100 px in 32 ms: 130 px in all, short of a swipe.
        repeat(6) { time += 50; y -= 5f; tracker.onEvent(time, listOf(TouchPoint(0, middle + Offset(0f, y), true))); tracker.afterChildren(false) }
        repeat(4) { time += 8; y -= 25f; tracker.onEvent(time, listOf(TouchPoint(0, middle + Offset(0f, y), true))); tracker.afterChildren(false) }
        tracker.onEvent(time + 8, listOf(TouchPoint(0, middle + Offset(0f, y), false)))
        assertThat(tracker.finish(cancelled = false)).isEqualTo(HomeGesture.SWIPE_UP)
    }

    @Test
    fun `the home surface claims an up or down swipe once it passes the touch slop`() {
        val claimed = mutableListOf<Boolean>()
        oneFinger(line(middle, middle + Offset(0f, -100f), 10)) { tracker, _ -> claimed += tracker.claims }
        // 10 px per step: the 24 px slop is passed on the third step.
        assertThat(claimed.take(2)).containsExactly(false, false)
        assertThat(claimed.drop(2).all { it }).isTrue()
    }

    @Test
    fun `a diagonal swipe that ends mostly sideways is not a swipe up`() {
        val path = line(middle, middle + Offset(0f, -60f), 3) + line(middle + Offset(0f, -60f), middle + Offset(400f, -200f), 10).drop(1)
        assertThat(oneFinger(path)).isNull()
    }

    // One finger that something underneath takes

    @Test
    fun `a mostly sideways movement is left to the pages`() {
        var mode: HomeGestureTracker.Mode? = null
        val result = oneFinger(line(middle, middle + Offset(300f, 40f), 10)) { tracker, _ -> mode = tracker.mode }
        assertThat(mode).isEqualTo(HomeGestureTracker.Mode.CHILD)
        assertThat(result).isNull()
    }

    @Test
    fun `a page turn leaves nothing over and is never a gesture`() {
        assertThat(oneFinger(line(middle, middle + Offset(-600f, 0f), 20), takenFrom = 1)).isNull()
        assertThat(oneFinger(line(middle, middle + Offset(600f, 0f), 20), takenFrom = 1, rtl = true)).isNull()
    }

    @Test
    fun `what took the touch first keeps it, even a long vertical one`() {
        var claimed = false
        val result = oneFinger(line(middle, middle + Offset(0f, -400f), 20), takenFrom = 0) { tracker, _ -> claimed = claimed || tracker.claims }
        assertThat(claimed).isFalse()
        assertThat(result).isNull()
    }

    @Test
    fun `a scrolled Today page that is already at its end still gives swipe up and down`() {
        val down = line(middle, middle + Offset(0f, 300f), 10)
        assertThat(oneFinger(down, takenFrom = 0, leftovers = List(10) { Offset(0f, 30f) })).isEqualTo(HomeGesture.SWIPE_DOWN)
        val up = line(middle, middle + Offset(0f, -300f), 10)
        assertThat(oneFinger(up, takenFrom = 0, leftovers = List(10) { Offset(0f, -30f) })).isEqualTo(HomeGesture.SWIPE_UP)
        // The page used most of it: only 60 px were left over.
        assertThat(oneFinger(down, takenFrom = 0, stepMillis = 40, leftovers = List(2) { Offset(0f, 30f) })).isNull()
    }

    @Test
    fun `past the first page is a swipe to the right in a left-to-right layout`() {
        val right = line(middle, middle + Offset(300f, 0f), 10)
        assertThat(oneFinger(right, takenFrom = 0, leftovers = List(10) { Offset(30f, 0f) })).isEqualTo(HomeGesture.SWIPE_PAST_FIRST_PAGE)
        val left = line(middle, middle + Offset(-300f, 0f), 10)
        assertThat(oneFinger(left, takenFrom = 0, leftovers = List(10) { Offset(-30f, 0f) })).isEqualTo(HomeGesture.SWIPE_PAST_LAST_PAGE)
    }

    @Test
    fun `in Arabic the pages run the other way, and so do the two edge swipes`() {
        val left = line(middle, middle + Offset(-300f, 0f), 10)
        assertThat(oneFinger(left, rtl = true, takenFrom = 0, leftovers = List(10) { Offset(-30f, 0f) })).isEqualTo(HomeGesture.SWIPE_PAST_FIRST_PAGE)
        val right = line(middle, middle + Offset(300f, 0f), 10)
        assertThat(oneFinger(right, rtl = true, takenFrom = 0, leftovers = List(10) { Offset(30f, 0f) })).isEqualTo(HomeGesture.SWIPE_PAST_LAST_PAGE)
    }

    @Test
    fun `a short edge swipe needs the speed of a flick`() {
        val quick = line(middle, middle + Offset(120f, 0f), 3)
        assertThat(oneFinger(quick, stepMillis = 8, takenFrom = 0, leftovers = List(3) { Offset(40f, 0f) })).isEqualTo(HomeGesture.SWIPE_PAST_FIRST_PAGE)
        assertThat(oneFinger(quick, stepMillis = 60, takenFrom = 0, leftovers = List(3) { Offset(40f, 0f) })).isNull()
    }

    // Android's own gestures

    @Test
    fun `a sideways swipe from Android's Back area is Back's, but an up swipe from there is ours`() {
        val edge = Offset(10f, 1_400f)
        val right = line(edge, edge + Offset(300f, 0f), 10)
        assertThat(oneFinger(right, zone = StartZone.SIDE, takenFrom = 0, leftovers = List(10) { Offset(30f, 0f) })).isNull()
        assertThat(oneFinger(line(edge, edge + Offset(0f, -300f), 10), zone = StartZone.SIDE)).isEqualTo(HomeGesture.SWIPE_UP)
    }

    @Test
    fun `nothing that starts in the status bar or Home gesture areas is ours`() {
        var claimed = false
        val result = oneFinger(line(middle, middle + Offset(0f, -300f), 10), zone = StartZone.TOP_OR_BOTTOM) { tracker, _ -> claimed = claimed || tracker.claims }
        assertThat(result).isNull()
        assertThat(claimed).isFalse()
    }

    @Test
    fun `a sequence Android took over does nothing`() {
        assertThat(oneFinger(line(middle, middle + Offset(0f, -300f), 10), cancelled = true)).isNull()
    }

    @Test
    fun `nothing is recognised while the home is being arranged, but a swipe is still claimed`() {
        var claimed = false
        val swipe = oneFinger(line(middle, middle + Offset(0f, -300f), 10), blocked = true) { tracker, _ -> claimed = claimed || tracker.claims }
        assertThat(swipe).isNull()
        // Claimed, so the tap detector does not take the swipe for the tap that ends edit mode.
        assertThat(claimed).isTrue()
        assertThat(oneFinger(line(middle, middle + Offset(300f, 0f), 10), blocked = true, takenFrom = 1, leftovers = List(10) { Offset(60f, 0f) })).isNull()
    }

    @Test
    fun `a tap is nothing`() {
        assertThat(oneFinger(listOf(middle, middle + Offset(3f, 2f)))).isNull()
    }

    // Two and more fingers

    /** Fingers [a] and [b] move along their paths together; [liftBAfter] lifts b early. */
    private fun twoFingers(
        a: List<Offset>,
        b: List<Offset>,
        liftBAfter: Int = Int.MAX_VALUE,
        third: Offset? = null,
        check: (HomeGestureTracker) -> Unit = {},
    ): HomeGesture? {
        val tracker = HomeGestureTracker(thresholds, rtl = false)
        var time = 0L
        tracker.start(time, TouchPoint(0, a.first(), pressed = true), StartZone.NONE)
        time += 20
        tracker.onEvent(time, listOf(TouchPoint(0, a.first(), true), TouchPoint(1, b.first(), true)))
        check(tracker)
        if (third != null) {
            time += 20
            tracker.onEvent(time, listOf(TouchPoint(0, a.first(), true), TouchPoint(1, b.first(), true), TouchPoint(2, third, true)))
        }
        var bDown = true
        for (i in 1 until a.size) {
            time += 16
            val points = buildList {
                add(TouchPoint(0, a[i], true))
                if (bDown) add(TouchPoint(1, b[i], pressed = i <= liftBAfter))
                if (third != null) add(TouchPoint(2, third + (a[i] - a.first()), true))
            }
            tracker.onEvent(time, points)
            if (i > liftBAfter) bDown = false
            check(tracker)
        }
        time += 8
        tracker.onEvent(time, listOf(TouchPoint(0, a.last(), false)))
        return tracker.finish(cancelled = false)
    }

    private val left = Offset(340f, 1_200f)
    private val right = Offset(740f, 1_200f)

    @Test
    fun `two fingers moving down together are a two-finger swipe down`() {
        val result = twoFingers(line(left, left + Offset(10f, 260f), 12), line(right, right + Offset(-5f, 250f), 12))
        assertThat(result).isEqualTo(HomeGesture.TWO_FINGER_SWIPE_DOWN)
    }

    @Test
    fun `two fingers are claimed the moment the second lands, before the pages can turn`() {
        val claims = mutableListOf<Boolean>()
        twoFingers(line(left, left, 3), line(right, right, 3)) { claims += it.preempts }
        assertThat(claims).isNotEmpty()
        assertThat(claims.all { it }).isTrue()
    }

    @Test
    fun `fingers that come together are a pinch`() {
        val result = twoFingers(line(left, left + Offset(140f, 0f), 12), line(right, right - Offset(140f, 0f), 12))
        assertThat(result).isEqualTo(HomeGesture.PINCH_IN)
    }

    @Test
    fun `a pinch on fingers that start close together needs real travel`() {
        val a = Offset(460f, 1_200f)
        val b = Offset(620f, 1_200f)
        // 160 → 100 px: close enough as a share, but only 60 px of travel.
        assertThat(twoFingers(line(a, a + Offset(30f, 0f), 6), line(b, b - Offset(30f, 0f), 6))).isNull()
    }

    @Test
    fun `fingers moving apart, or both moving up, or too little, are nothing`() {
        assertThat(twoFingers(line(left, left - Offset(150f, 0f), 12), line(right, right + Offset(150f, 0f), 12))).isNull()
        assertThat(twoFingers(line(left, left - Offset(0f, 300f), 12), line(right, right - Offset(0f, 300f), 12))).isNull()
        assertThat(twoFingers(line(left, left + Offset(0f, 100f), 12), line(right, right + Offset(0f, 100f), 12))).isNull()
    }

    @Test
    fun `one finger moving down while the other rests is not a two-finger swipe`() {
        assertThat(twoFingers(line(left, left, 12), line(right, right + Offset(0f, 300f), 12))).isNull()
    }

    @Test
    fun `when one of the two lifts early, only the time both were down counts`() {
        // Both move down 240 px; then b lifts and a wanders back up.
        val a = line(left, left + Offset(0f, 240f), 12) + line(left + Offset(0f, 240f), left - Offset(0f, 200f), 12).drop(1)
        val b = line(right, right + Offset(0f, 240f), 12) + List(12) { right + Offset(0f, 240f) }
        assertThat(twoFingers(a, b, liftBAfter = 12)).isEqualTo(HomeGesture.TWO_FINGER_SWIPE_DOWN)
    }

    @Test
    fun `three fingers are never a gesture, but the pages still stay put`() {
        var claimed = true
        val result = twoFingers(
            line(left, left + Offset(0f, 300f), 12),
            line(right, right + Offset(0f, 300f), 12),
            third = Offset(540f, 1_000f),
        ) { claimed = claimed && it.claims }
        assertThat(result).isNull()
        assertThat(claimed).isTrue()
    }

    @Test
    fun `a second finger that lands during a one-finger swipe makes it a two-finger gesture`() {
        val tracker = HomeGestureTracker(thresholds, rtl = false)
        tracker.start(0, TouchPoint(0, left, true), StartZone.NONE)
        tracker.onEvent(16, listOf(TouchPoint(0, left + Offset(0f, 60f), true)))
        tracker.afterChildren(taken = false)
        assertThat(tracker.mode).isEqualTo(HomeGestureTracker.Mode.VERTICAL)
        tracker.onEvent(32, listOf(TouchPoint(0, left + Offset(0f, 60f), true), TouchPoint(1, right, true)))
        assertThat(tracker.mode).isEqualTo(HomeGestureTracker.Mode.TWO_FINGERS)
    }

    // Android's gesture areas

    @Test
    fun `start zones follow Android's gesture areas, and the top and bottom win in the corners`() {
        val size = IntSize(1_080, 2_200)
        val edges = GestureEdges(left = 60f, top = 0f, right = 60f, bottom = 90f)
        assertThat(startZone(Offset(540f, 1_000f), size, edges)).isEqualTo(StartZone.NONE)
        assertThat(startZone(Offset(30f, 1_000f), size, edges)).isEqualTo(StartZone.SIDE)
        assertThat(startZone(Offset(1_050f, 1_000f), size, edges)).isEqualTo(StartZone.SIDE)
        assertThat(startZone(Offset(540f, 2_150f), size, edges)).isEqualTo(StartZone.TOP_OR_BOTTOM)
        assertThat(startZone(Offset(20f, 2_190f), size, edges)).isEqualTo(StartZone.TOP_OR_BOTTOM)
        assertThat(startZone(Offset(20f, 2_190f), size, GestureEdges.None)).isEqualTo(StartZone.NONE)
    }
}
