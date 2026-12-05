package com.noor.launcher.core.designsystem.component

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The fold's arithmetic: what the bar takes from a scroll, and what it leaves the page. */
class NoorTopBarStateTest {

    private fun state(range: Float = 100f, folded: Float = 0f) = NoorTopBarState(folded).also { it.range = range }

    @Test
    fun `moving down the page folds the title before the content moves`() {
        val bar = state()
        val used = bar.nestedScrollConnection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)
        assertThat(used).isEqualTo(Offset(0f, -30f))
        assertThat(bar.fraction).isWithin(1e-6f).of(0.3f)
    }

    @Test
    fun `once folded, the content has the whole scroll`() {
        val bar = state(folded = 100f)
        assertThat(bar.fraction).isEqualTo(1f)
        assertThat(bar.nestedScrollConnection.onPreScroll(Offset(0f, -40f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
    }

    @Test
    fun `the bar takes no more than is left to fold`() {
        val bar = state(folded = 90f)
        assertThat(bar.nestedScrollConnection.onPreScroll(Offset(0f, -40f), NestedScrollSource.UserInput)).isEqualTo(Offset(0f, -10f))
        assertThat(bar.fraction).isEqualTo(1f)
    }

    @Test
    fun `moving up the page leaves the content to scroll back first`() {
        val bar = state(folded = 100f)
        assertThat(bar.nestedScrollConnection.onPreScroll(Offset(0f, 25f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
        assertThat(bar.fraction).isEqualTo(1f)
    }

    @Test
    fun `a pull left over at the top unfolds the title`() {
        val bar = state(folded = 100f)
        val used = bar.nestedScrollConnection.onPostScroll(Offset.Zero, Offset(0f, 60f), NestedScrollSource.UserInput)
        assertThat(used).isEqualTo(Offset(0f, 60f))
        assertThat(bar.fraction).isWithin(1e-6f).of(0.4f)
        bar.nestedScrollConnection.onPostScroll(Offset.Zero, Offset(0f, 500f), NestedScrollSource.UserInput)
        assertThat(bar.fraction).isEqualTo(0f)
    }

    @Test
    fun `a bar not yet measured folds nothing`() {
        val bar = state(range = 0f)
        assertThat(bar.nestedScrollConnection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
        assertThat(bar.fraction).isEqualTo(0f)
        assertThat(bar.nestedScrollConnection.onPostScroll(Offset.Zero, Offset(0f, 30f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
    }

    @Test
    fun `the bar knows when the content has moved under it and when it is back at its top`() {
        val bar = state(range = 0f)
        val connection = bar.nestedScrollConnection
        assertThat(bar.scrolledUnder).isFalse()
        connection.onPostScroll(Offset(0f, -40f), Offset.Zero, NestedScrollSource.UserInput)
        assertThat(bar.scrolledUnder).isTrue()
        // Scrolling back without reaching the top keeps it so...
        connection.onPostScroll(Offset(0f, 20f), Offset.Zero, NestedScrollSource.UserInput)
        assertThat(bar.scrolledUnder).isTrue()
        // ...a pull left over at the top ends it.
        connection.onPostScroll(Offset(0f, 20f), Offset(0f, 15f), NestedScrollSource.UserInput)
        assertThat(bar.scrolledUnder).isFalse()
    }

    @Test
    fun `a part that scrolls on its own neither folds the bar nor counts as the page scrolling`() {
        val bar = state(folded = 50f)
        bar.holds = 1
        val connection = bar.nestedScrollConnection
        assertThat(connection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
        assertThat(connection.onPostScroll(Offset(0f, -30f), Offset(0f, 30f), NestedScrollSource.UserInput)).isEqualTo(Offset.Zero)
        assertThat(bar.fraction).isWithin(1e-6f).of(0.5f)
        assertThat(bar.scrolledUnder).isFalse()
    }

    @Test
    fun `the fold survives a configuration change`() {
        val saved = with(NoorTopBarState.Saver) { SaverScope { true }.save(state(folded = 64f)) }
        val restored = NoorTopBarState.Saver.restore(saved!!)!!.also { it.range = 100f }
        assertThat(restored.fraction).isWithin(1e-6f).of(0.64f)
    }
}
