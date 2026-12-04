package com.noor.launcher.feature.home

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.floor
import kotlin.math.hypot

/** Where a dragged home item would land. */
@Immutable
internal sealed interface DropTarget {
    /** On app page [page] (0-based, the Today page excluded), ending at [index]. */
    data class PageSlot(val page: Int, val index: Int) : DropTarget

    /** In the dock, ending at [index]. */
    data class DockSlot(val index: Int) : DropTarget

    /** Onto another item on a page: makes a folder, or joins one. */
    data class Merge(val targetId: Long) : DropTarget
}

/** Item ids as the user sees them: app pages in order, and the dock. */
@Immutable
data class Arrangement(val pages: List<List<Long>>, val dock: List<Long>) {
    operator fun contains(itemId: Long): Boolean = itemId in dock || pages.any { itemId in it }

    /** The arrangement with [itemId] taken out (empty pages kept, so page numbers stay put). */
    fun without(itemId: Long): Arrangement = Arrangement(pages.map { it - itemId }, dock - itemId)
}

internal object HomeArrangement {
    /**
     * The arrangement after moving [itemId] to [target], or null when that isn't allowed: a folder
     * can't go into the dock and a full dock takes nothing new. A page holding more than
     * [pageCapacity] items passes its last ones on to the next page. While dragging, empty pages
     * are kept ([dropEmptyPages] false) so the pages don't renumber under the finger.
     */
    fun move(
        current: Arrangement,
        itemId: Long,
        target: DropTarget,
        pageCapacity: Int,
        dockCapacity: Int,
        isFolder: Boolean,
        dropEmptyPages: Boolean,
    ): Arrangement? {
        val pages = current.pages.map { it.toMutableList() }.toMutableList()
        val dock = current.dock.toMutableList()
        val fromDock = dock.remove(itemId)
        pages.forEach { it.remove(itemId) }
        when (target) {
            is DropTarget.Merge -> return null
            is DropTarget.DockSlot -> {
                if (isFolder) return null
                if (!fromDock && dock.size >= dockCapacity) return null
                dock.add(target.index.coerceIn(0, dock.size), itemId)
            }
            is DropTarget.PageSlot -> {
                if (target.page < 0) return null
                while (pages.size <= target.page) pages.add(mutableListOf())
                val page = pages[target.page]
                page.add(target.index.coerceIn(0, page.size), itemId)
                var i = target.page
                while (i < pages.size) {
                    while (pageCapacity > 0 && pages[i].size > pageCapacity) {
                        val last = pages[i].removeAt(pages[i].lastIndex)
                        if (i + 1 == pages.size) pages.add(mutableListOf())
                        pages[i + 1].add(0, last)
                    }
                    i++
                }
            }
        }
        val resultPages = if (dropEmptyPages) pages.filter { it.isNotEmpty() } else pages
        return Arrangement(resultPages, dock)
    }

    /** One step earlier or later in its own page or the dock (the accessible alternative to dragging). */
    fun nudge(current: Arrangement, itemId: Long, by: Int): Arrangement? {
        current.dock.indexOf(itemId).takeIf { it >= 0 }?.let { index ->
            val to = index + by
            if (to !in current.dock.indices) return null
            return current.copy(dock = current.dock.toMutableList().apply { add(to, removeAt(index)) })
        }
        current.pages.forEachIndexed { p, page ->
            val index = page.indexOf(itemId)
            if (index >= 0) {
                val to = index + by
                if (to !in page.indices) return null
                val moved = page.toMutableList().apply { add(to, removeAt(index)) }
                return current.copy(pages = current.pages.toMutableList().also { it[p] = moved })
            }
        }
        return null
    }

    /**
     * App page [from] moved to [to] (both 0-based, the Today page excluded), everything on it
     * going along; null when either is not a page or nothing would change.
     */
    fun movePage(current: Arrangement, from: Int, to: Int): Arrangement? {
        if (from !in current.pages.indices || to !in current.pages.indices || from == to) return null
        return current.copy(pages = current.pages.toMutableList().apply { add(to, removeAt(from)) })
    }
}

/**
 * Turns a finger position into a [DropTarget]. Geometry is in window pixels and comes from
 * the laid-out grid and dock, so the same rules hold for any column count, icon size and
 * direction (in RTL the first cell is on the right).
 */
internal object HomeDropResolver {

    @Immutable
    data class Grid(
        /** Content bounds of the app page under the finger (cells start at its top-left/right). */
        val bounds: Rect,
        val columns: Int,
        val rows: Int,
        val cellHeight: Float,
        /** From a cell's top to the centre of its icon. */
        val iconCenterY: Float,
        val iconSize: Float,
    ) {
        val cellWidth: Float get() = bounds.width / columns
    }

    @Immutable
    data class Dock(val bounds: Rect, val slack: Float)

    /**
     * @param page the app page shown (0-based), or -1 on the Today page.
     * @param displayed ids in the order the page currently shows them (the dragged one included).
     * @param baseDock the dock without the dragged item.
     */
    fun resolve(
        pointer: Offset,
        page: Int,
        grid: Grid?,
        displayed: List<Long>,
        basePageSize: Int,
        dock: Dock?,
        baseDock: List<Long>,
        dockCapacity: Int,
        draggedId: Long,
        draggedFromDock: Boolean,
        draggedIsFolder: Boolean,
        rtl: Boolean,
    ): DropTarget? {
        if (dock != null && !draggedIsFolder) {
            val area = Rect(dock.bounds.left, dock.bounds.top - dock.slack, dock.bounds.right, dock.bounds.bottom + dock.slack)
            if (area.contains(pointer)) {
                if (!draggedFromDock && baseDock.size >= dockCapacity) return null
                // Slots as drawn once the item is in: the items, plus the App Library button in the middle.
                val items = baseDock.size + 1
                val slots = items + 1
                val split = (items + 1) / 2
                val slotWidth = dock.bounds.width / slots
                val fromStart = if (rtl) dock.bounds.right - pointer.x else pointer.x - dock.bounds.left
                val visual = floor(fromStart / slotWidth).toInt().coerceIn(0, slots - 1)
                val index = when {
                    visual < split -> visual
                    visual == split -> split
                    else -> visual - 1
                }
                return DropTarget.DockSlot(index.coerceIn(0, baseDock.size))
            }
        }
        if (grid == null || page < 0 || !grid.bounds.contains(pointer)) return null
        val fromStart = if (rtl) grid.bounds.right - pointer.x else pointer.x - grid.bounds.left
        val column = floor(fromStart / grid.cellWidth).toInt().coerceIn(0, grid.columns - 1)
        val row = floor((pointer.y - grid.bounds.top) / grid.cellHeight).toInt().coerceIn(0, grid.rows - 1)
        val cell = row * grid.columns + column
        val under = displayed.getOrNull(cell)
        if (under != null && under != draggedId && !draggedIsFolder) {
            val centerFromStart = (column + 0.5f) * grid.cellWidth
            val centerX = if (rtl) grid.bounds.right - centerFromStart else grid.bounds.left + centerFromStart
            val centerY = grid.bounds.top + row * grid.cellHeight + grid.iconCenterY
            if (hypot(pointer.x - centerX, pointer.y - centerY) <= grid.iconSize * MERGE_RADIUS) {
                return DropTarget.Merge(under)
            }
        }
        return DropTarget.PageSlot(page, cell.coerceAtMost(basePageSize))
    }

    /** Fraction of the icon size around its centre that means "drop into this one". */
    const val MERGE_RADIUS = 0.42f
}
