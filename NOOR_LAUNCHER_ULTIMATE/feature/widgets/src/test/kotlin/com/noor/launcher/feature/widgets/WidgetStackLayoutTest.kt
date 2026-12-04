package com.noor.launcher.feature.widgets

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetFrame
import com.noor.launcher.core.model.WidgetSize
import org.junit.Test

/** Where each widget of Smart Tools goes, and how a dragged one changes the order. */
class WidgetStackLayoutTest {
    private val frame = WidgetFrame(width = 360f, gap = 16f) // small widgets: 172 dp square
    private val density = Density(1f)

    private fun noor(id: Long, size: WidgetSize) = SmartWidget.Noor(id, NoorWidgetKind.CLOCK, size)

    private val stack = listOf(
        noor(1, WidgetSize.SMALL),
        noor(2, WidgetSize.SMALL),
        noor(3, WidgetSize.MEDIUM),
        noor(4, WidgetSize.LARGE),
        noor(5, WidgetSize.SMALL),
        noor(6, WidgetSize.SLIM),
    )

    @Test
    fun `small widgets pair up across the width and the others take a row each`() {
        val layout = layoutStack(stack, frame, density, rtl = false)

        assertThat(layout.slots[1]).isEqualTo(Slot(0, 0, 172, 172))
        assertThat(layout.slots[2]).isEqualTo(Slot(188, 0, 172, 172))
        assertThat(layout.slots[3]).isEqualTo(Slot(0, 188, 360, 172))
        assertThat(layout.slots[4]).isEqualTo(Slot(0, 376, 360, 360))
        // A small widget with no small one after it keeps its half, on the start side.
        assertThat(layout.slots[5]).isEqualTo(Slot(0, 752, 172, 172))
        assertThat(layout.slots[6]).isEqualTo(Slot(0, 940, 360, 78))
        assertThat(layout.height).isEqualTo(1018)
    }

    @Test
    fun `in Arabic the first of a pair is on the right`() {
        val layout = layoutStack(stack, frame, density, rtl = true)

        assertThat(layout.slots[1]).isEqualTo(Slot(188, 0, 172, 172))
        assertThat(layout.slots[2]).isEqualTo(Slot(0, 0, 172, 172))
        assertThat(layout.slots[3]).isEqualTo(Slot(0, 188, 360, 172))
        assertThat(layout.slots[5]).isEqualTo(Slot(188, 752, 172, 172))
    }

    @Test
    fun `slots are in pixels for the screen's density`() {
        val layout = layoutStack(stack.take(2), frame, Density(2.75f), rtl = false)

        assertThat(layout.slots[1]).isEqualTo(Slot(0, 0, 473, 473))
        assertThat(layout.slots[2]).isEqualTo(Slot(517, 0, 473, 473))
        assertThat(layout.height).isEqualTo(473)
    }

    @Test
    fun `an empty stack takes no room`() {
        assertThat(layoutStack(emptyList(), frame, density, rtl = false)).isEqualTo(StackLayout(emptyMap(), 0))
    }

    @Test
    fun `the stack stops growing past a phone's width`() {
        assertThat(frameFor(393f)).isEqualTo(WidgetFrame(361f, 16f))
        assertThat(frameFor(900f)).isEqualTo(WidgetFrame(MAX_STACK_SCREEN_DP - 32f, 16f))
    }

    private val mediums = listOf(noor(1, WidgetSize.MEDIUM), noor(2, WidgetSize.MEDIUM), noor(3, WidgetSize.MEDIUM))
    private val byId = mediums.associateBy { it.id }
    private val layoutFor: (List<Long>) -> StackLayout = { ids -> layoutStack(ids.map(byId::getValue), frame, density, rtl = false) }

    private fun dragging(id: Long) = StackDrag().apply {
        dragged = id
        order = listOf(1L, 2L, 3L)
    }

    /** The middle of the slot the widget at [index] has in the stored order. */
    private fun centreOfRow(index: Int) = Offset(180f, index * 188f + 86f)

    @Test
    fun `a dragged widget takes the place of the one under the finger`() {
        val drag = dragging(1)
        drag.pointer = centreOfRow(2)

        drag.retarget(layoutFor)

        assertThat(drag.order).containsExactly(2L, 3L, 1L).inOrder()
    }

    @Test
    fun `moving up past a widget puts the dragged one before it`() {
        val drag = dragging(3)
        drag.pointer = centreOfRow(0)

        drag.retarget(layoutFor)

        assertThat(drag.order).containsExactly(3L, 1L, 2L).inOrder()
    }

    @Test
    fun `resting on the place just taken changes nothing more`() {
        val drag = dragging(1)
        drag.pointer = centreOfRow(1)
        drag.retarget(layoutFor)
        assertThat(drag.order).containsExactly(2L, 1L, 3L).inOrder()

        // The finger is now over the dragged widget's own new place: no ping-pong back and forth.
        repeat(3) { drag.retarget(layoutFor) }

        assertThat(drag.order).containsExactly(2L, 1L, 3L).inOrder()
    }

    @Test
    fun `over the gap between widgets nothing moves`() {
        val drag = dragging(1)
        drag.pointer = Offset(180f, 180f) // between row 0 (0..172) and row 1 (188..360)

        drag.retarget(layoutFor)

        assertThat(drag.order).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun `nothing is reordered when nothing is dragged`() {
        val drag = StackDrag().apply { order = listOf(1L, 2L, 3L) }
        drag.pointer = centreOfRow(2)

        drag.retarget(layoutFor)

        assertThat(drag.order).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun `letting go clears the drag`() {
        val drag = dragging(1).apply { lifted = 1 }

        drag.end()

        assertThat(drag.lifted).isNull()
        assertThat(drag.dragged).isNull()
        assertThat(drag.order).isNull()
    }
}
