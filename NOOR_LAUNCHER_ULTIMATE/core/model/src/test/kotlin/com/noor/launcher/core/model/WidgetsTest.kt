package com.noor.launcher.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WidgetsTest {
    private fun noor(id: Long, size: WidgetSize) = SmartWidget.Noor(id, NoorWidgetKind.CLOCK, size)

    @Test
    fun `small widgets pair up side by side and the others take a row`() {
        val widgets = listOf(
            noor(1, WidgetSize.MEDIUM),
            noor(2, WidgetSize.SMALL), noor(3, WidgetSize.SMALL),
            noor(4, WidgetSize.SMALL),
            noor(5, WidgetSize.LARGE),
            noor(6, WidgetSize.SMALL), noor(7, WidgetSize.SMALL), noor(8, WidgetSize.SMALL),
        )
        assertThat(SmartToolsLayout.rows(widgets).map { row -> row.map { it.id } }).containsExactly(
            listOf(1L), listOf(2L, 3L), listOf(4L), listOf(5L), listOf(6L, 7L), listOf(8L),
        ).inOrder()
        assertThat(SmartToolsLayout.rows(emptyList())).isEmpty()
    }

    @Test
    fun `the sizes keep one rhythm on a phone`() {
        // HOT 60 Pro: 1080 px at 2.625 → about 411 dp.
        val frame = WidgetFrame.forScreen(411f)
        assertThat(frame.width).isEqualTo(379f)
        assertThat(frame.small).isEqualTo(181.5f)
        assertThat(frame.heightOf(WidgetSize.MEDIUM)).isEqualTo(frame.heightOf(WidgetSize.SMALL))
        assertThat(frame.heightOf(WidgetSize.LARGE)).isEqualTo(frame.small * 2 + frame.gap)
        assertThat(frame.heightOf(WidgetSize.SLIM) * 2 + frame.gap).isEqualTo(frame.small)
        assertThat(frame.widthOf(WidgetSize.SMALL) * 2 + frame.gap).isEqualTo(frame.width)
    }

    @Test
    fun `an app widget gets the sizes it fits and starts at the one it asks for`() {
        val frame = WidgetFrame.forScreen(411f)
        // A 2×2 clock: fits everything, starts small.
        val clock = AppWidgetSpec(minWidth = 110f, minHeight = 110f, targetColumns = 2, targetRows = 2)
        assertThat(clock.sizesIn(frame)).containsExactly(WidgetSize.SMALL, WidgetSize.MEDIUM, WidgetSize.LARGE).inOrder()
        assertThat(clock.defaultSizeIn(frame)).isEqualTo(WidgetSize.SMALL)
        // A 4×1 search bar: too wide for a small square, starts as a strip.
        val bar = AppWidgetSpec(minWidth = 250f, minHeight = 40f, targetColumns = 4, targetRows = 1)
        assertThat(bar.sizesIn(frame)).containsExactly(WidgetSize.SLIM, WidgetSize.MEDIUM, WidgetSize.LARGE).inOrder()
        assertThat(bar.defaultSizeIn(frame)).isEqualTo(WidgetSize.SLIM)
        // A 4×4 calendar: only the large size holds it.
        val calendar = AppWidgetSpec(minWidth = 250f, minHeight = 250f, targetColumns = 4, targetRows = 4)
        assertThat(calendar.sizesIn(frame)).containsExactly(WidgetSize.LARGE)
        assertThat(calendar.defaultSizeIn(frame)).isEqualTo(WidgetSize.LARGE)
    }

    @Test
    fun `a widget that may be made smaller can take a smaller size`() {
        val frame = WidgetFrame.forScreen(411f)
        val fixed = AppWidgetSpec(minWidth = 250f, minHeight = 110f)
        assertThat(fixed.sizesIn(frame)).containsExactly(WidgetSize.MEDIUM, WidgetSize.LARGE).inOrder()
        assertThat(fixed.defaultSizeIn(frame)).isEqualTo(WidgetSize.MEDIUM)
        val resizable = fixed.copy(resizeMinWidth = 110f, resizeMinHeight = 40f, resizesHorizontally = true, resizesVertically = true)
        assertThat(resizable.sizesIn(frame)).containsExactly(WidgetSize.SMALL, WidgetSize.SLIM, WidgetSize.MEDIUM, WidgetSize.LARGE).inOrder()
        // Without target cells it starts at the first size that fits.
        assertThat(resizable.defaultSizeIn(frame)).isEqualTo(WidgetSize.SMALL)
    }

    @Test
    fun `a widget bigger than every size still gets the largest`() {
        val huge = AppWidgetSpec(minWidth = 600f, minHeight = 900f)
        assertThat(huge.sizesIn(WidgetFrame.forScreen(411f))).containsExactly(WidgetSize.LARGE)
    }

    @Test
    fun `NOOR's widgets are stored by id, and the first-run stack uses only sizes they have`() {
        NoorWidgetKind.entries.forEach { assertThat(NoorWidgetKind.fromId(it.id)).isEqualTo(it) }
        assertThat(NoorWidgetKind.fromId("weather")).isNull()
        SmartToolsLayout.defaults.forEach { (kind, size) -> assertThat(kind.sizes).contains(size) }
        // NOOR draws no strips: those are for apps' one-row widgets.
        NoorWidgetKind.entries.forEach { assertThat(it.sizes).doesNotContain(WidgetSize.SLIM) }
    }
}
