package com.noor.launcher.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.NoorFormat

/**
 * Home page management, opened by pinching the home surface (the "Manage pages" gesture action):
 * every page at a glance, to open, reorder or delete, and a new page to start. The Today page
 * always comes first and stays.
 *
 * [pages] are the app pages as the pager shows them; [aspect] is a page's width over its height,
 * so the miniatures have the real shape. [currentPage] counts the Today page as 0.
 */
@Composable
internal fun PageOverview(
    pages: List<List<HomeEntry>>,
    columns: Int,
    rows: Int,
    aspect: Float,
    currentPage: Int,
    numerals: NumeralStyle,
    onOpen: (pagerPage: Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onDelete: (itemIds: List<Long>) -> Unit,
    onAdd: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleting by remember { mutableStateOf<Pair<Int, List<Long>>?>(null) }
    Column(modifier.fillMaxSize()) {
        OverviewBar(onDone)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = NoorSpacing.screen, end = NoorSpacing.screen, top = NoorSpacing.sm, bottom = NoorSpacing.xl),
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.lg),
        ) {
            item(key = "today") {
                TodayCard(aspect, selected = currentPage == 0, onClick = { onOpen(0) })
            }
            itemsIndexed(pages, key = { index, page -> page.firstOrNull()?.itemId ?: -index.toLong() }) { index, page ->
                val number = NoorFormat.number(index + 1L, numerals)
                PageCard(
                    number = number,
                    entries = page,
                    columns = columns,
                    rows = rows,
                    aspect = aspect,
                    numerals = numerals,
                    selected = currentPage == index + 1,
                    onOpen = { onOpen(index + 1) },
                    onEarlier = if (index > 0) ({ onMove(index, index - 1) }) else null,
                    onLater = if (index < pages.lastIndex) ({ onMove(index, index + 1) }) else null,
                    onDelete = { deleting = (index + 1) to page.map { it.itemId } },
                    modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = Noor.motion.settle()),
                )
            }
            item(key = "add") { AddPageCard(aspect, onAdd) }
        }
    }
    deleting?.let { (pageNumber, itemIds) ->
        val number = NoorFormat.number(pageNumber.toLong(), numerals)
        NoorConfirmDialog(
            title = stringResource(R.string.home_pages_delete_title, number),
            message = stringResource(R.string.home_pages_delete_body),
            confirmLabel = stringResource(R.string.home_pages_delete_confirm),
            dismissLabel = stringResource(R.string.home_pages_cancel),
            onConfirm = {
                deleting = null
                onDelete(itemIds)
            },
            onDismiss = { deleting = null },
        )
    }
}

/** The title row; the same height as the search pill it covers. */
@Composable
private fun OverviewBar(onDone: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = NoorSpacing.md)) {
            Text(
                stringResource(R.string.home_pages_title),
                style = Noor.type.title,
                color = Noor.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.home_pages_hint), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        DoneButton(onDone)
    }
}

@Composable
internal fun DoneButton(onDone: () -> Unit) {
    val done = stringResource(R.string.home_edit_done)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(NoorShapes.pill)
            .background(Noor.colors.accent)
            .clickable(role = Role.Button, onClickLabel = done, onClick = onDone)
            .padding(horizontal = NoorSpacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(done, style = Noor.type.titleSmall, color = Noor.colors.onAccent)
    }
}

@Composable
private fun PageCard(
    number: String,
    entries: List<HomeEntry>,
    columns: Int,
    rows: Int,
    aspect: Float,
    numerals: NumeralStyle,
    selected: Boolean,
    onOpen: () -> Unit,
    onEarlier: (() -> Unit)?,
    onLater: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(R.string.home_pages_page, number)
    val items = pluralStringResource(R.plurals.home_pages_items, entries.size, NoorFormat.number(entries.size.toLong(), numerals))
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Thumbnail(aspect, selected, description = stringResource(R.string.home_pages_page_description, name, items), onClick = onOpen) {
            MiniPage(entries, columns, rows)
        }
        CardLabel(name)
        Row(Modifier.fillMaxWidth()) {
            val third = Modifier.weight(1f).height(NoorSizes.touchTarget)
            CardButton(NoorIcons.Back, stringResource(R.string.home_pages_move_earlier, number), onEarlier, third)
            CardButton(NoorIcons.Trash, stringResource(R.string.home_pages_delete, number), onDelete, third, tint = Noor.colors.danger)
            CardButton(NoorIcons.Forward, stringResource(R.string.home_pages_move_later, number), onLater, third)
        }
    }
}

@Composable
private fun TodayCard(aspect: Float, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(R.string.home_pages_today)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Thumbnail(aspect, selected, description = name, onClick = onClick) {
            Icon(NoorIcons.Sun, contentDescription = null, tint = Noor.colors.islamic, modifier = Modifier.align(Alignment.Center).size(40.dp))
        }
        CardLabel(name)
    }
}

@Composable
private fun AddPageCard(aspect: Float, onAdd: () -> Unit) {
    val label = stringResource(R.string.home_pages_add)
    val outline = Noor.colors.glassBorderTop
    Column(
        Modifier
            .clip(NoorShapes.large)
            .clickable(role = Role.Button, onClick = onAdd),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .drawBehind {
                    drawRoundRect(
                        color = outline,
                        cornerRadius = CornerRadius(20.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Plus, contentDescription = null, tint = Noor.colors.textPrimary, modifier = Modifier.size(36.dp))
        }
        CardLabel(label)
    }
}

/** A page's miniature: its real shape, glass, outlined in the accent colour when it is the page on screen. */
@Composable
private fun Thumbnail(
    aspect: Float,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val open = stringResource(R.string.home_pages_open)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .glass(Noor.colors, NoorShapes.large)
            .border(if (selected) 2.dp else 0.dp, if (selected) Noor.colors.accent else Color.Transparent, NoorShapes.large)
            .clip(NoorShapes.large)
            .clickable(role = Role.Button, onClickLabel = open, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        content = content,
    )
}

/** The page's apps and folders in their cells, mirrored in right-to-left layouts like the page itself. */
@Composable
private fun MiniPage(entries: List<HomeEntry>, columns: Int, rows: Int) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(6.dp)) {
        val cellWidth = maxWidth / columns
        val cellHeight = maxHeight / rows
        val icon = minOf(cellWidth, cellHeight) * 0.7f
        entries.take(columns * rows).forEachIndexed { index, entry ->
            Box(
                Modifier
                    .offset(x = cellWidth * (index % columns), y = cellHeight * (index / columns))
                    .size(cellWidth, cellHeight),
                contentAlignment = Alignment.Center,
            ) {
                when (entry) {
                    is HomeEntry.App -> AppIcon(entry.app.key, icon)
                    is HomeEntry.Folder -> FolderIcon(entry, icon)
                }
            }
        }
    }
}

@Composable
private fun CardLabel(text: String) {
    Text(
        text,
        style = Noor.type.titleSmall,
        color = Noor.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = NoorSpacing.sm),
    )
}

/** A card's control; [onClick] null shows it disabled (a page already first or last). */
@Composable
private fun CardButton(
    icon: ImageVector,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier,
    tint: Color = Noor.colors.textPrimary,
) {
    Box(
        modifier
            .clip(NoorShapes.pill)
            .clickable(enabled = onClick != null, role = Role.Button, onClick = { onClick?.invoke() })
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (onClick != null) tint else Noor.colors.textTertiary, modifier = Modifier.size(22.dp))
    }
}
