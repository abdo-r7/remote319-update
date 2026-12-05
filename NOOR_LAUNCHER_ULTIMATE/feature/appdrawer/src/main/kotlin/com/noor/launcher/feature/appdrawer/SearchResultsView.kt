package com.noor.launcher.feature.appdrawer

import android.content.Context
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.search.SearchAction
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.ShortcutIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Everything a search found, in one scrolling grid: app tiles take one cell each, every other
 * block takes a full row. Ends with web search and a way to choose the sources.
 */
@Composable
internal fun SearchResultsGrid(
    state: AppLibraryUiState,
    query: String,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    onOpen: (SearchTarget) -> Unit,
    onWebSearch: (String) -> Unit,
    onSearchSettings: () -> Unit,
    nested: NestedScrollConnection,
) {
    val blocks = state.searchBlocks
    // Contact photos and thumbnails stay in memory only while results are on screen.
    DisposableEffect(Unit) { onDispose { Thumbnails.clear() } }
    // With apps alone the grid needs no titles, as before other sources existed.
    val titled = blocks.any { it !is SearchBlock.Apps }
    LazyVerticalGrid(
        columns = GridCells.Fixed(state.columns),
        contentPadding = PaddingValues(horizontal = NoorSpacing.sm, vertical = NoorSpacing.md),
        modifier = Modifier.fillMaxSize().nestedScroll(nested),
    ) {
        if (blocks.isEmpty()) {
            fullRow("empty") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.library_no_results_title), stringResource(R.string.library_no_results_body))
                }
            }
        }
        blocks.forEach { block ->
            when (block) {
                is SearchBlock.Calculator -> fullRow("calculator") { CalculatorCard(block.result, onOpen) }
                is SearchBlock.Apps -> {
                    if (titled) fullRow("title_apps") { SectionTitle(stringResource(R.string.search_section_apps)) }
                    items(block.apps, key = { it.key.flatten() }) { app ->
                        AppTile(
                            appKey = app.key, label = app.label, iconSize = NoorSizes.appIcon, showLabel = state.showLabels,
                            badge = app.key in state.newApps,
                            longClickLabel = stringResource(UiR.string.menu_options),
                            onClick = { b -> onLaunch(app, b) }, onLongClick = { onLongPress(app) },
                        )
                    }
                }
                is SearchBlock.Section -> {
                    val source = block.section.source
                    fullRow("title_${source.name}") { SectionTitle(stringResource(source.titleRes())) }
                    fullRow("section_${source.name}") { ResultGroup(block.section.results, onOpen) }
                }
            }
        }
        fullRow("web") { WebSearchRow(query, onWebSearch) }
        fullRow("sources") { SourcesLink(onSearchSettings) }
    }
}

private fun LazyGridScope.fullRow(key: String, content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }

private fun SearchSource.titleRes(): Int = when (this) {
    SearchSource.CALCULATOR -> R.string.search_section_calculator
    SearchSource.SHORTCUTS -> R.string.search_section_shortcuts
    SearchSource.SETTINGS -> R.string.search_section_settings
    SearchSource.CONTACTS -> R.string.search_section_contacts
    SearchSource.FILES -> R.string.search_section_files
    SearchSource.ISLAMIC -> R.string.search_section_islamic
    SearchSource.ASSISTANT -> R.string.search_section_assistant
}

@Composable
private fun SectionTitle(text: String) {
    GroupTitle(text, Modifier.padding(top = NoorSpacing.sm))
}

@Composable
private fun CalculatorCard(result: SearchResult, onOpen: (SearchTarget) -> Unit) {
    val copy = stringResource(R.string.search_copy_result, result.title)
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.xs)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .clickable(role = Role.Button, onClickLabel = copy) { onOpen(result.target) }
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs, top = NoorSpacing.md, bottom = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphBadge(result.glyph, 40.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            result.subtitle?.let { Text(it, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(result.title, style = Noor.type.number, color = Noor.colors.textPrimary, maxLines = 2)
        }
        NoorIconButton(NoorIcons.Copy, copy, tint = Noor.colors.accentGlow) { onOpen(result.target) }
    }
}

@Composable
private fun ResultGroup(results: List<SearchResult>, onOpen: (SearchTarget) -> Unit) {
    Column(Modifier.padding(horizontal = NoorSpacing.sm).fillMaxWidth().glass(Noor.colors, NoorShapes.large)) {
        results.forEachIndexed { i, result ->
            if (i > 0) GroupDivider()
            ResultRow(result, onOpen)
        }
    }
}

@Composable
private fun ResultRow(result: SearchResult, onOpen: (SearchTarget) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button) { onOpen(result.target) }
            .padding(start = NoorSpacing.lg, end = if (result.actions.isEmpty()) NoorSpacing.lg else NoorSpacing.xs)
            .padding(vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResultVisual(result, 40.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        // Not stretched: each line sits at the start edge whatever its script.
        Column(Modifier.weight(1f)) {
            Text(result.title, style = Noor.type.body, color = Noor.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            result.subtitle?.let { Text(it, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        result.actions.forEach { action ->
            val (icon, label) = when (action.kind) {
                SearchAction.Kind.CALL -> NoorIcons.Phone to R.string.search_call
                SearchAction.Kind.MESSAGE -> NoorIcons.Message to R.string.search_message
            }
            NoorIconButton(icon, stringResource(label, result.title), tint = Noor.colors.accentGlow) { onOpen(action.target) }
        }
    }
}

/** A shortcut's own icon, a contact's photo or a file's thumbnail; otherwise the source's glyph. */
@Composable
private fun ResultVisual(result: SearchResult, size: Dp) {
    val target = result.target
    val image = result.image
    when {
        target is SearchTarget.Shortcut -> ShortcutIcon(target.shortcut, size, fallback = result.app)
        image != null -> {
            val shape = if (result.glyph == SearchGlyph.CONTACT) NoorShapes.pill else NoorShapes.small
            UriThumbnail(image, size, shape) { GlyphBadge(result.glyph, size) }
        }
        else -> GlyphBadge(result.glyph, size)
    }
}

@Composable
private fun GlyphBadge(glyph: SearchGlyph, size: Dp) {
    val tint = if (glyph.isIslamic) Noor.colors.islamic else Noor.colors.accentGlow
    Box(Modifier.size(size).clip(NoorShapes.pill).glass(Noor.colors, NoorShapes.pill), contentAlignment = Alignment.Center) {
        Icon(glyph.icon(), null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

internal fun SearchGlyph.icon(): ImageVector = when (this) {
    SearchGlyph.SETTINGS -> NoorIcons.Settings
    SearchGlyph.APPEARANCE -> NoorIcons.Palette
    SearchGlyph.HOME -> NoorIcons.Home
    SearchGlyph.GESTURE -> NoorIcons.Gesture
    SearchGlyph.PRAYER -> NoorIcons.Mosque
    SearchGlyph.LOCATION -> NoorIcons.Location
    SearchGlyph.PRIVACY -> NoorIcons.Shield
    SearchGlyph.PERFORMANCE -> NoorIcons.Gauge
    SearchGlyph.ABOUT -> NoorIcons.Info
    SearchGlyph.SEARCH -> NoorIcons.Search
    SearchGlyph.CALCULATOR -> NoorIcons.Calculator
    SearchGlyph.SHORTCUT -> NoorIcons.Bolt
    SearchGlyph.CONTACT -> NoorIcons.Person
    SearchGlyph.DOCUMENT -> NoorIcons.Document
    SearchGlyph.IMAGE -> NoorIcons.Image
    SearchGlyph.MEDIA -> NoorIcons.Play
    SearchGlyph.FOLDER -> NoorIcons.Folder
    SearchGlyph.QURAN -> NoorIcons.Quran
    SearchGlyph.ADHKAR -> NoorIcons.Hand
    SearchGlyph.TASBIH -> NoorIcons.Tasbih
    SearchGlyph.QIBLA -> NoorIcons.Qibla
    SearchGlyph.CALENDAR -> NoorIcons.Calendar
    SearchGlyph.NIGHT -> NoorIcons.Crescent
    SearchGlyph.ASSISTANT -> NoorIcons.Sparkle
    SearchGlyph.ALARM -> NoorIcons.Alarm
    SearchGlyph.CONTROL_CENTER -> NoorIcons.Toggles
    SearchGlyph.SPACES -> NoorIcons.Apps
    SearchGlyph.DRIVING -> NoorIcons.Car
    SearchGlyph.TRAVEL -> NoorIcons.Airplane
    SearchGlyph.TASKS -> NoorIcons.Checklist
}

/** Glyphs drawn in NOOR's Islamic accent instead of the blue one. */
private val SearchGlyph.isIslamic: Boolean
    get() = when (this) {
        SearchGlyph.PRAYER, SearchGlyph.QURAN, SearchGlyph.ADHKAR, SearchGlyph.TASBIH, SearchGlyph.QIBLA, SearchGlyph.CALENDAR, SearchGlyph.NIGHT -> true
        else -> false
    }

@Composable
private fun WebSearchRow(query: String, onWebSearch: (String) -> Unit) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.md)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .clickable(role = Role.Button) { onWebSearch(query) }
            .padding(NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Globe, null, tint = Noor.colors.accentGlow, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Text(stringResource(R.string.library_search_web, query), style = Noor.type.body, color = Noor.colors.textPrimary)
    }
}

@Composable
private fun SourcesLink(onSearchSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Row(
            Modifier
                .clip(NoorShapes.pill)
                .clickable(role = Role.Button, onClick = onSearchSettings)
                .heightIn(min = NoorSizes.touchTarget)
                .padding(horizontal = NoorSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(NoorIcons.Tune, null, tint = Noor.colors.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(NoorSpacing.sm))
            Text(stringResource(R.string.search_sources_link), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
    }
}

/** A small picture behind a content URI, loaded off the main thread and kept for a while. */
@Composable
private fun UriThumbnail(uri: String, size: Dp, shape: Shape, placeholder: @Composable () -> Unit) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image by produceState(Thumbnails.peek(uri, px), uri, px) {
        if (value == null) value = withContext(Dispatchers.IO) { Thumbnails.load(context, uri, px) }
    }
    val bitmap = image
    if (bitmap == null) {
        placeholder()
    } else {
        Image(bitmap, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    }
}

private object Thumbnails {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun peek(uri: String, px: Int): ImageBitmap? = cache.get("$uri|$px")

    fun clear() = cache.evictAll()

    /** Contact photos and document thumbnails alike: the system scales them to [px] square. */
    fun load(context: Context, uri: String, px: Int): ImageBitmap? = try {
        context.contentResolver.loadThumbnail(Uri.parse(uri), Size(px, px), null).asImageBitmap()
            .also { cache.put("$uri|$px", it) }
    } catch (e: Exception) {
        // No picture after all (deleted, access taken back, unsupported): the glyph stays.
        null
    }
}
