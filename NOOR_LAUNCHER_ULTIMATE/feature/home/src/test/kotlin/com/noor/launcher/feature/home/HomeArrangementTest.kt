package com.noor.launcher.feature.home

import com.google.common.truth.Truth.assertThat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Test

class HomeArrangementTest {
    private val base = Arrangement(pages = listOf(listOf(1L, 2, 3, 4), listOf(5L, 6)), dock = listOf(10L, 11))

    private fun move(id: Long, target: DropTarget, capacity: Int = 4, folder: Boolean = false, drop: Boolean = true) =
        HomeArrangement.move(base, id, target, capacity, dockCapacity = 4, isFolder = folder, dropEmptyPages = drop)

    @Test
    fun `moving within a page takes the slot under the finger`() {
        assertThat(move(1, DropTarget.PageSlot(0, 2))!!.pages[0]).containsExactly(2L, 3L, 1L, 4L).inOrder()
        assertThat(move(4, DropTarget.PageSlot(0, 0))!!.pages[0]).containsExactly(4L, 1L, 2L, 3L).inOrder()
    }

    @Test
    fun `a full page passes its last item on to the next page`() {
        val result = move(6, DropTarget.PageSlot(0, 1))!!
        assertThat(result.pages).containsExactly(listOf(1L, 6L, 2L, 3L), listOf(4L, 5L)).inOrder()
    }

    @Test
    fun `dropping past the last page starts a new one`() {
        val result = move(2, DropTarget.PageSlot(2, 0))!!
        assertThat(result.pages).containsExactly(listOf(1L, 3L, 4L), listOf(5L, 6L), listOf(2L)).inOrder()
    }

    @Test
    fun `empty pages stay while dragging and go away on drop`() {
        val single = Arrangement(listOf(listOf(1L), listOf(2L)), emptyList())
        val dragging = HomeArrangement.move(single, 1, DropTarget.PageSlot(1, 0), 4, 4, isFolder = false, dropEmptyPages = false)!!
        assertThat(dragging.pages).containsExactly(emptyList<Long>(), listOf(1L, 2L)).inOrder()
        val dropped = HomeArrangement.move(single, 1, DropTarget.PageSlot(1, 0), 4, 4, isFolder = false, dropEmptyPages = true)!!
        assertThat(dropped.pages).containsExactly(listOf(1L, 2L))
    }

    @Test
    fun `apps move between the dock and pages`() {
        val toDock = move(3, DropTarget.DockSlot(1))!!
        assertThat(toDock.dock).containsExactly(10L, 3L, 11L).inOrder()
        assertThat(toDock.pages[0]).containsExactly(1L, 2L, 4L).inOrder()

        val toPage = move(10, DropTarget.PageSlot(1, 2))!!
        assertThat(toPage.dock).containsExactly(11L)
        assertThat(toPage.pages[1]).containsExactly(5L, 6L, 10L).inOrder()
    }

    @Test
    fun `a full dock refuses new items but still reorders its own`() {
        val full = base.copy(dock = listOf(10L, 11, 12, 13))
        assertThat(HomeArrangement.move(full, 1, DropTarget.DockSlot(0), 4, 4, false, true)).isNull()
        assertThat(HomeArrangement.move(full, 13, DropTarget.DockSlot(0), 4, 4, false, true)!!.dock)
            .containsExactly(13L, 10L, 11L, 12L).inOrder()
    }

    @Test
    fun `folders never go into the dock and merges are not moves`() {
        assertThat(move(1, DropTarget.DockSlot(0), folder = true)).isNull()
        assertThat(move(1, DropTarget.Merge(2))).isNull()
    }

    @Test
    fun `a page moves with everything on it, and the dock stays`() {
        val three = base.copy(pages = base.pages + listOf(listOf(7L)))
        assertThat(HomeArrangement.movePage(three, 0, 2)!!.pages).containsExactly(listOf(5L, 6L), listOf(7L), listOf(1L, 2L, 3L, 4L)).inOrder()
        assertThat(HomeArrangement.movePage(three, 2, 1)!!.pages).containsExactly(listOf(1L, 2L, 3L, 4L), listOf(7L), listOf(5L, 6L)).inOrder()
        assertThat(HomeArrangement.movePage(three, 1, 0)!!.dock).isEqualTo(base.dock)
        assertThat(HomeArrangement.movePage(three, 0, 0)).isNull()
        assertThat(HomeArrangement.movePage(three, 0, 3)).isNull()
        assertThat(HomeArrangement.movePage(three, -1, 0)).isNull()
    }

    @Test
    fun `nudge moves one step inside its own page or the dock`() {
        assertThat(HomeArrangement.nudge(base, 2, +1)!!.pages[0]).containsExactly(1L, 3L, 2L, 4L).inOrder()
        assertThat(HomeArrangement.nudge(base, 11, -1)!!.dock).containsExactly(11L, 10L).inOrder()
        assertThat(HomeArrangement.nudge(base, 1, -1)).isNull()
        assertThat(HomeArrangement.nudge(base, 99, 1)).isNull()
    }
}

class HomeDropResolverTest {
    // 4 columns of 100 px, rows of 120 px, icons of 60 px centred 40 px below each cell's top.
    private val grid = HomeDropResolver.Grid(Rect(0f, 100f, 400f, 580f), columns = 4, rows = 4, cellHeight = 120f, iconCenterY = 40f, iconSize = 60f)
    private val dock = HomeDropResolver.Dock(Rect(0f, 700f, 400f, 780f), slack = 10f)
    private val displayed = listOf(1L, 2, 3, 4, 5)

    private fun resolve(x: Float, y: Float, rtl: Boolean = false, dragged: Long = 5, folder: Boolean = false, baseDock: List<Long> = listOf(10, 11)) =
        HomeDropResolver.resolve(
            pointer = Offset(x, y), page = 0, grid = grid, displayed = displayed, basePageSize = displayed.size - 1,
            dock = dock, baseDock = baseDock, dockCapacity = 4, draggedId = dragged, draggedFromDock = false,
            draggedIsFolder = folder, rtl = rtl,
        )

    @Test
    fun `over an icon centre it merges, around it it takes the slot`() {
        assertThat(resolve(150f, 140f)).isEqualTo(DropTarget.Merge(2))
        assertThat(resolve(105f, 210f)).isEqualTo(DropTarget.PageSlot(0, 1))
    }

    @Test
    fun `right to left starts the first cell on the right`() {
        assertThat(resolve(350f, 140f, rtl = true)).isEqualTo(DropTarget.Merge(1))
        assertThat(resolve(50f, 210f, rtl = true)).isEqualTo(DropTarget.PageSlot(0, 3))
    }

    @Test
    fun `empty cells append after the last item and folders never merge`() {
        assertThat(resolve(350f, 500f)).isEqualTo(DropTarget.PageSlot(0, 4))
        assertThat(resolve(150f, 140f, folder = true)).isEqualTo(DropTarget.PageSlot(0, 1))
    }

    @Test
    fun `the dock takes apps around the App Library button unless it is full`() {
        // Two apps + the new one + the library button: four slots of 100 px; the button is third.
        assertThat(resolve(50f, 740f)).isEqualTo(DropTarget.DockSlot(0))
        assertThat(resolve(350f, 740f)).isEqualTo(DropTarget.DockSlot(2))
        assertThat(resolve(350f, 740f, rtl = true)).isEqualTo(DropTarget.DockSlot(0))
        assertThat(resolve(50f, 740f, baseDock = listOf(10, 11, 12, 13))).isNull()
        assertThat(resolve(50f, 740f, folder = true)).isNull()
    }

    @Test
    fun `outside the grid and the dock there is no target`() {
        assertThat(resolve(200f, 40f)).isNull()
        assertThat(
            HomeDropResolver.resolve(
                Offset(150f, 140f), page = -1, grid = grid, displayed = displayed, basePageSize = 4, dock = dock,
                baseDock = emptyList(), dockCapacity = 4, draggedId = 5, draggedFromDock = false, draggedIsFolder = false, rtl = false,
            ),
        ).isNull()
    }
}
