package com.noor.launcher.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.PageIndicator
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.WallpaperMode
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.R as UiR
import kotlin.math.abs

/** Where an icon was long-pressed: decides which actions its menu offers. */
enum class HomeSurface { Page, Dock, Folder, Suggestion }

@Immutable
data class HomeCallbacks(
    val onLaunch: (LauncherApp, Rect?) -> Unit,
    val onAppLongPress: (LauncherApp, HomeEntry?, HomeSurface) -> Unit,
    val onOpenFolder: (HomeEntry.Folder) -> Unit,
    val onOpenLibrary: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onVoiceSearch: (() -> Unit)?,
    val onCustomize: () -> Unit,
    val onPrayerCardClick: () -> Unit,
    val onSetLocation: () -> Unit,
    val onClockClick: () -> Unit,
    val onDateClick: () -> Unit,
    val onMakeDefault: () -> Unit,
    val onDismissWelcome: () -> Unit,
    val onPageCapacity: (Int) -> Unit,
)

/**
 * The home surface: wallpaper, search pill, pages (Today + app pages) and the dock.
 * Vertical swipes and long-press on empty space are routed to [callbacks]; horizontal swipes
 * belong to the pager, so the two never fight.
 */
@Composable
fun HomeScreen(state: HomeUiState, callbacks: HomeCallbacks, homePressSignal: Int, modifier: Modifier = Modifier) {
    val appearance = state.settings.appearance
    val iconSize = NoorSizes.appIcon * (appearance.iconScalePercent / 100f)
    val current by rememberUpdatedState(callbacks)
    Box(modifier.fillMaxSize()) {
        if (appearance.wallpaperMode == WallpaperMode.NOOR_DYNAMIC) {
            NoorDynamicWallpaper(
                phase = state.sky.phase,
                moonIllumination = state.sky.moonIllumination,
                moonWaxing = state.sky.moonWaxing,
                animated = appearance.animatedWallpaper && !Noor.motion.reduced,
            )
        } else {
            // Keeps text legible over any photo the user picked as system wallpaper.
            Box(Modifier.fillMaxSize().background(Noor.colors.scrim.copy(alpha = 0.18f)))
        }
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onVerticalDrag = { _, dy -> total += dy },
                        onDragEnd = {
                            when (classifyVerticalSwipe(total, 56.dp.toPx())) {
                                -1 -> current.onOpenLibrary()
                                1 -> current.onOpenSearch()
                            }
                        },
                    )
                }
                .pointerInput(Unit) { detectTapGestures(onLongPress = { current.onCustomize() }) },
        ) {
            if (state.settings.home.showSearchBar) {
                SearchPill(callbacks.onOpenSearch, callbacks.onVoiceSearch)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val density = LocalDensity.current
                val columns = state.settings.home.gridColumns
                val cellHeight = iconSize + if (appearance.showLabels) 44.dp else 24.dp
                val rows = with(density) { (constraints.maxHeight / cellHeight.toPx()).toInt() }.coerceIn(3, 8)
                val capacity = columns * rows
                LaunchedEffect(capacity) { callbacks.onPageCapacity(capacity) }
                val rendered = remember(state.pages, capacity) { state.pages.flatMap { it.chunked(capacity) } }
                val pageCount = remember { mutableIntStateOf(1) }
                pageCount.intValue = 1 + rendered.size
                val pagerState = rememberPagerState { pageCount.intValue }
                LaunchedEffect(homePressSignal) {
                    if (homePressSignal > 0 && pagerState.currentPage != 0) pagerState.animateScrollToPage(0)
                }
                Column(Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f),
                        beyondViewportPageCount = 1,
                        key = { it },
                    ) { page ->
                        if (page == 0) {
                            TodayPage(state, callbacks, iconSize)
                        } else {
                            AppGridPage(rendered.getOrElse(page - 1) { emptyList() }, columns, cellHeight, iconSize, appearance.showLabels, callbacks)
                        }
                    }
                    PageIndicator(
                        pageCount = pageCount.intValue,
                        currentPage = pagerState.currentPage,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = NoorSpacing.sm),
                    )
                }
            }
            Dock(state.dock, callbacks, Modifier.padding(horizontal = NoorSpacing.md).padding(bottom = NoorSpacing.sm))
        }
    }
}

@Composable
private fun SearchPill(onOpenSearch: () -> Unit, onVoiceSearch: (() -> Unit)?) {
    val colors = Noor.colors
    val hint = stringResource(R.string.home_search_hint)
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .height(NoorSizes.searchBarHeight)
            .glass(colors, NoorShapes.pill)
            .clickable(role = Role.Button, onClickLabel = hint, onClick = onOpenSearch)
            .padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Text(hint, style = Noor.type.body, color = colors.textSecondary, modifier = Modifier.weight(1f))
        if (onVoiceSearch != null) {
            val voice = stringResource(R.string.home_voice_search)
            Box(
                Modifier.size(40.dp).clip(NoorShapes.pill).clickable(role = Role.Button, onClickLabel = voice, onClick = onVoiceSearch)
                    .semantics { contentDescription = voice },
                contentAlignment = Alignment.Center,
            ) {
                Icon(NoorIcons.Mic, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AppGridPage(
    entries: List<HomeEntry>,
    columns: Int,
    cellHeight: Dp,
    iconSize: Dp,
    showLabels: Boolean,
    callbacks: HomeCallbacks,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = NoorSpacing.sm)) {
        entries.chunked(columns).forEach { rowEntries ->
            Row(Modifier.fillMaxWidth().height(cellHeight), verticalAlignment = Alignment.CenterVertically) {
                rowEntries.forEach { entry ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        EntryTile(entry, iconSize, showLabels, HomeSurface.Page, callbacks)
                    }
                }
                repeat(columns - rowEntries.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun EntryTile(entry: HomeEntry, iconSize: Dp, showLabels: Boolean, surface: HomeSurface, callbacks: HomeCallbacks) {
    when (entry) {
        is HomeEntry.App -> AppTile(
            appKey = entry.app.key,
            label = entry.app.label,
            iconSize = iconSize,
            showLabel = showLabels,
            longClickLabel = stringResource(UiR.string.menu_options),
            onClick = { bounds -> callbacks.onLaunch(entry.app, bounds) },
            onLongClick = { callbacks.onAppLongPress(entry.app, entry, surface) },
        )
        is HomeEntry.Folder -> FolderTile(entry, iconSize, showLabels) { callbacks.onOpenFolder(entry) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTile(folder: HomeEntry.Folder, iconSize: Dp, showLabels: Boolean, onClick: () -> Unit) {
    val title = folder.title.ifBlank { stringResource(R.string.home_folder_untitled) }
    Column(
        Modifier.clip(NoorShapes.medium).combinedClickable(role = Role.Button, onClickLabel = title, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(iconSize).glass(Noor.colors, NoorShapes.medium, strong = true).padding(iconSize * 0.12f)) {
            val minis = folder.apps.take(4)
            Column(verticalArrangement = Arrangement.spacedBy(iconSize * 0.06f)) {
                minis.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(iconSize * 0.06f)) {
                        pair.forEach { AppIcon(it.key, iconSize * 0.35f) }
                    }
                }
            }
        }
        if (showLabels) {
            Text(title, style = Noor.type.label, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(iconSize + 22.dp))
        }
    }
}

@Composable
private fun Dock(dock: List<HomeEntry.App>, callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    val libraryLabel = stringResource(R.string.home_app_library)
    val iconSize = NoorSizes.dockIcon
    Row(
        modifier
            .fillMaxWidth()
            .height(NoorSizes.dockHeight)
            .glass(Noor.colors, NoorShapes.extraLarge)
            .padding(horizontal = NoorSpacing.sm),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val split = (dock.size + 1) / 2
        dock.take(split).forEach { DockApp(it, iconSize, callbacks) }
        Box(
            Modifier
                .size(iconSize)
                .clip(NoorShapes.medium)
                .background(Noor.colors.glassStrong)
                .clickable(role = Role.Button, onClickLabel = libraryLabel, onClick = callbacks.onOpenLibrary)
                .semantics { contentDescription = libraryLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Apps, contentDescription = null, tint = Noor.colors.textPrimary, modifier = Modifier.size(26.dp))
        }
        dock.drop(split).forEach { DockApp(it, iconSize, callbacks) }
    }
}

@Composable
private fun DockApp(entry: HomeEntry.App, iconSize: Dp, callbacks: HomeCallbacks) {
    AppTile(
        appKey = entry.app.key,
        label = entry.app.label,
        iconSize = iconSize,
        showLabel = false,
        longClickLabel = stringResource(UiR.string.menu_options),
        onClick = { bounds -> callbacks.onLaunch(entry.app, bounds) },
        onLongClick = { callbacks.onAppLongPress(entry.app, entry, HomeSurface.Dock) },
    )
}

/** Small helper used by gesture detection tests. */
internal fun classifyVerticalSwipe(totalDy: Float, thresholdPx: Float): Int = when {
    abs(totalDy) < thresholdPx -> 0
    totalDy < 0 -> -1
    else -> 1
}
