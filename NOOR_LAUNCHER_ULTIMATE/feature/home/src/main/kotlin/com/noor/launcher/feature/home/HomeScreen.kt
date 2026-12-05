package com.noor.launcher.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement as LayoutArrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.designsystem.component.PageIndicator
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.LocalNoorColors
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.LocalOnPhotoWallpaper
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.designsystem.wallpaper.SystemWallpaperScrim
import com.noor.launcher.core.designsystem.wallpaper.forPhotoWallpaper
import com.noor.launcher.core.designsystem.wallpaper.onWallpaper
import com.noor.launcher.core.designsystem.wallpaper.secondaryOnWallpaper
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.WallpaperMode
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.isArabicUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    /** A home gesture whose action is not "nothing"; the caller carries the action out. */
    val onGesture: (HomeGesture) -> Unit,
    val onPrayerCardClick: () -> Unit,
    val onSetLocation: () -> Unit,
    val onClockClick: () -> Unit,
    val onDateClick: () -> Unit,
    val onMakeDefault: () -> Unit,
    val onDismissWelcome: () -> Unit,
    val onPageCapacity: (Int) -> Unit,
)

/** Arranging the home surface: drag and drop, folders, removing items and managing pages. */
@Immutable
data class HomeEditCallbacks(
    val onEditingChange: (Boolean) -> Unit,
    val onArrange: (Arrangement) -> Unit,
    val onMerge: (draggedId: Long, targetId: Long, title: String) -> Unit,
    val onRemove: (HomeEntry) -> Unit,
    /** Opens or closes the page overview ([HomeScreen]'s `overview`). */
    val onOverviewChange: (Boolean) -> Unit = {},
    /** Removes these items from the home screen at once: a whole page, from the page overview. */
    val onRemoveItems: (List<Long>) -> Unit = {},
) {
    companion object {
        val None = HomeEditCallbacks(onEditingChange = {}, onArrange = {}, onMerge = { _, _, _ -> }, onRemove = {})
    }
}

/**
 * The home surface: wallpaper, search pill, pages (Today + app pages) and the dock.
 *
 * Touch rules: sideways swipes belong to the pages. The home gestures (swipes up and down, two
 * fingers, pinch, double tap and long press on empty space, and a swipe right or left where the
 * pages end) go to [HomeCallbacks.onGesture] when the user gave them an action; see [HomeGestureTracker]
 * for how they stay clear of page turns, icons and Android's own gestures. Long-pressing an icon
 * lifts it: let go to open its menu, or move to drag it — onto a slot, into the dock, or onto
 * another app to make a folder. Dragging switches to edit mode ([editing]), which keeps the
 * arrangement tools visible until the user taps Done, taps empty space, presses Back or Home.
 * [overview] shows every page at once, to open, reorder, delete or add pages ([PageOverview]).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    callbacks: HomeCallbacks,
    homePressSignal: Int,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    edit: HomeEditCallbacks = HomeEditCallbacks.None,
    initialPage: Int = 0,
    overview: Boolean = false,
    /** Another screen (the App Library, Smart Tools) covers the home: its sky rests, TalkBack skips it. */
    covered: Boolean = false,
) {
    // On the user's own photo: solid cards and shadowed text (see WallpaperLegibility.kt).
    // NOOR's sky has measured contrast and needs neither.
    val onPhoto = state.settings.appearance.wallpaperMode == WallpaperMode.SYSTEM
    val colors = Noor.colors
    CompositionLocalProvider(
        LocalOnPhotoWallpaper provides onPhoto,
        LocalNoorColors provides if (onPhoto) colors.forPhotoWallpaper() else colors,
    ) {
        HomeScreenContent(state, callbacks, homePressSignal, modifier, editing, edit, initialPage, overview, covered)
    }
}

/** The page grid as last laid out, for the page overview drawn above everything else. */
@Immutable
private data class PageGrid(val capacity: Int, val rows: Int, val aspect: Float)

@Composable
private fun HomeScreenContent(
    state: HomeUiState,
    callbacks: HomeCallbacks,
    homePressSignal: Int,
    modifier: Modifier,
    editing: Boolean,
    edit: HomeEditCallbacks,
    initialPage: Int,
    overview: Boolean,
    covered: Boolean,
) {
    val appearance = state.settings.appearance
    val iconSize = NoorSizes.appIcon * (appearance.iconScalePercent / 100f)
    val current by rememberUpdatedState(callbacks)
    val currentEdit by rememberUpdatedState(edit)
    val isEditing by rememberUpdatedState(editing)
    val drag = remember { HomeDragController() }
    val density = LocalDensity.current
    val edgePx = with(density) { 28.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val gestures = state.settings.gestures
    val currentGestures by rememberUpdatedState(gestures)
    val currentHaptics by rememberUpdatedState(haptics)
    val currentHapticsOn by rememberUpdatedState(hapticsOn)
    val gestureInput = remember { HomeGestureInput() }
    val systemGestureInsets = WindowInsets.systemGestures
    val safeDrawingInsets = WindowInsets.safeDrawing
    val fire = remember {
        { gesture: HomeGesture ->
            if (currentGestures.actionFor(gesture) != GestureAction.None) {
                if (currentHapticsOn) {
                    currentHaptics.performHapticFeedback(
                        if (gesture == HomeGesture.LONG_PRESS) HapticFeedbackType.LongPress else HapticFeedbackType.GestureThresholdActivate,
                    )
                }
                current.onGesture(gesture)
            }
        }
    }
    // A double tap makes every tap on empty space wait to see whether a second one follows, so it
    // is only listened for when it does something. Nothing but tap-to-finish works while arranging.
    val doubleTapOn = !editing && gestures.doubleTap != GestureAction.None
    val longPressOn = !editing && gestures.longPress != GestureAction.None
    val pageCount = remember { mutableIntStateOf(1) }
    val pagerState = rememberPagerState(initialPage = initialPage) { pageCount.intValue }
    val pageGrid = remember { mutableStateOf<PageGrid?>(null) }
    var newPageRequested by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(
        modifier
            .fillMaxSize()
            .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)
            .onGloballyPositioned { drag.root = it }
            // Sees every event before the children while an icon is held, so the pager and the
            // swipe gestures stay still and the icon's tap doesn't fire on release.
            .pointerInput(drag) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val id = drag.pointerId ?: continue
                        val change = event.changes.firstOrNull { it.id == id } ?: continue
                        if (change.pressed) {
                            drag.pointer = change.position
                            if (!drag.moved && (change.position - drag.start).getDistance() > viewConfiguration.touchSlop) {
                                drag.moved = true
                                if (!isEditing) currentEdit.onEditingChange(true)
                            }
                            if (drag.moved) {
                                drag.edge = when {
                                    change.position.x < edgePx -> -1
                                    change.position.x > size.width - edgePx -> 1
                                    else -> 0
                                }
                                drag.updateCandidate()
                            }
                        } else {
                            drag.release()
                        }
                        change.consume()
                    }
                }
            },
    ) {
        if (appearance.wallpaperMode == WallpaperMode.NOOR_DYNAMIC) {
            NoorDynamicWallpaper(
                phase = state.sky.phase,
                moonIllumination = state.sky.moonIllumination,
                moonWaxing = state.sky.moonWaxing,
                // Nothing animates where no one can see it.
                animated = appearance.animatedWallpaper && !Noor.motion.reduced && !covered,
            )
        } else {
            SystemWallpaperScrim()
        }
        Column(
            Modifier
                .fillMaxSize()
                // Under the page overview the pages are only a backdrop, also for TalkBack.
                .then(if (overview) Modifier.clearAndSetSemantics { } else Modifier)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .nestedScroll(gestureInput.leftovers)
                .pointerInput(gestureInput) {
                    with(gestureInput) {
                        detect(
                            enabled = { !isEditing && !drag.isActive },
                            edges = { gestureEdges(it, systemGestureInsets, safeDrawingInsets) },
                            onGesture = fire,
                        )
                    }
                }
                .pointerInput(doubleTapOn, longPressOn) {
                    detectTapGestures(
                        onTap = { if (isEditing) currentEdit.onEditingChange(false) },
                        onDoubleTap = if (doubleTapOn) { _ -> fire(HomeGesture.DOUBLE_TAP) } else null,
                        onLongPress = if (longPressOn) { _ -> fire(HomeGesture.LONG_PRESS) } else null,
                    )
                },
        ) {
            if (editing) {
                EditBar(onDone = { edit.onEditingChange(false) })
            } else if (state.settings.home.showSearchBar) {
                SearchPill(callbacks.onOpenSearch, callbacks.onVoiceSearch)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val columns = state.settings.home.gridColumns
                // A tile is 6 dp padding, the icon, 6 dp gap and one label line, plus breathing
                // room. The label line follows the text size, so large text gets fewer, taller rows.
                val labelLine = with(density) { Noor.type.label.lineHeight.toDp() }
                val cellHeight = iconSize + if (appearance.showLabels) 28.dp + labelLine else 24.dp
                val dockArea = NoorSizes.dockHeight + NoorSpacing.sm
                val indicatorArea = 6.dp + NoorSpacing.sm * 2
                val gridHeight = maxHeight - dockArea - indicatorArea
                val rows = with(density) { (gridHeight.toPx() / cellHeight.toPx()).toInt() }.coerceIn(3, 8)
                val capacity = columns * rows
                LaunchedEffect(capacity) { callbacks.onPageCapacity(capacity) }

                val rendered = remember(state.pages, capacity) { state.pages.flatMap { it.chunked(capacity) } }
                val base = remember(rendered, state.dock) {
                    Arrangement(rendered.map { page -> page.map { it.itemId } }, state.dock.map { it.itemId })
                }
                val entries = remember(rendered, state.dock) { (rendered.flatten() + state.dock).associateBy { it.itemId } }
                val shown = drag.arrangementToShow(base, capacity, entries)

                val lastHasItems = shown.pages.lastOrNull()?.isNotEmpty() ?: true
                pageCount.intValue = 1 + shown.pages.size + if (editing && lastHasItems) 1 else 0
                val aspect = maxWidth / (cellHeight * rows)
                SideEffect { pageGrid.value = PageGrid(capacity, rows, aspect) }
                // "New page" in the page overview: arranging, on the empty page at the end.
                LaunchedEffect(newPageRequested, editing, pageCount.intValue) {
                    if (newPageRequested && editing) {
                        newPageRequested = false
                        pagerState.scrollToPage(pageCount.intValue - 1)
                    }
                }
                val arabic = isArabicUi()
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

                SideEffect {
                    drag.env = DragEnv(
                        base = base,
                        entries = entries,
                        capacity = capacity,
                        rtl = rtl,
                        currentPage = { pagerState.currentPage },
                        arrange = { currentEdit.onArrange(it) },
                        merge = { dragged, target, title -> currentEdit.onMerge(dragged, target, title) },
                        openMenu = { entry, surface ->
                            when (entry) {
                                is HomeEntry.App -> current.onAppLongPress(entry.app, entry, surface)
                                is HomeEntry.Folder -> current.onOpenFolder(entry)
                            }
                        },
                        folderTitle = { a, b -> folderTitle(a, b, arabic) },
                    )
                }
                // Page turns use the motion tokens, so Reduce Motion and Battery Saver make them instant.
                val pageTurnMotion = Noor.motion.gentleSpring<Float>()
                LaunchedEffect(homePressSignal) {
                    // A Home press while arranging only ends edit mode (handled by the caller).
                    if (homePressSignal > 0 && !isEditing && pagerState.currentPage != 0) pagerState.animateScrollToPage(0, animationSpec = pageTurnMotion)
                }
                // The preview follows the finger after a short rest, so items don't shuffle while passing over.
                LaunchedEffect(drag.candidate) {
                    val candidate = drag.candidate
                    if (candidate != drag.shown) {
                        delay(if (candidate is DropTarget.Merge) MERGE_DWELL_MS else SLOT_DWELL_MS)
                        drag.shown = candidate
                        if (candidate is DropTarget.Merge && hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        drag.updateCandidate()
                    }
                }
                // Resting at a screen edge turns the page (never back to the Today page).
                LaunchedEffect(drag.edge, drag.moved) {
                    val physical = drag.edge
                    if (!drag.moved || physical == 0) return@LaunchedEffect
                    val step = if (rtl) -physical else physical
                    delay(EDGE_DWELL_MS)
                    while (true) {
                        val target = pagerState.currentPage + step
                        if (target < 1 || target >= pagerState.pageCount) break
                        pagerState.animateScrollToPage(target, animationSpec = pageTurnMotion)
                        drag.updateCandidate()
                        delay(EDGE_REPEAT_MS)
                    }
                }
                LaunchedEffect(base) { drag.pending = null }
                LaunchedEffect(drag.pending) {
                    if (drag.pending != null) {
                        delay(PENDING_TIMEOUT_MS)
                        drag.pending = null
                    }
                }
                LaunchedEffect(editing) { if (!editing && pagerState.currentPage >= pageCount.intValue) pagerState.scrollToPage(pageCount.intValue - 1) }

                val halo = haloPulse(editing && !Noor.motion.reduced)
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
                            val ids = shown.pages.getOrElse(page - 1) { emptyList() }
                            AppGridPage(
                                page = page,
                                entries = ids.mapNotNull { entries[it] },
                                columns = columns,
                                rows = rows,
                                cellHeight = cellHeight,
                                iconSize = iconSize,
                                showLabels = appearance.showLabels,
                                editing = editing,
                                halo = halo,
                                drag = drag,
                                callbacks = callbacks,
                                onRemove = edit.onRemove,
                                onNudge = { id, by -> HomeArrangement.nudge(base, id, by)?.also(edit.onArrange) != null },
                            )
                        }
                    }
                    PageIndicator(
                        pageCount = pageCount.intValue,
                        currentPage = pagerState.currentPage,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = NoorSpacing.sm),
                    )
                    Dock(
                        dock = shown.dock.mapNotNull { entries[it] as? HomeEntry.App },
                        callbacks = callbacks,
                        editing = editing,
                        drag = drag,
                        onRemove = edit.onRemove,
                        onNudge = { id, by -> HomeArrangement.nudge(base, id, by)?.also(edit.onArrange) != null },
                        modifier = Modifier.padding(horizontal = NoorSpacing.md).padding(bottom = NoorSpacing.sm),
                    )
                }
                PagerSync(pagerState, drag)
                if (drag.isActive) DragOverlay(drag, entries, iconSize)
            }
        }
        val grid = pageGrid.value
        AnimatedVisibility(
            visible = overview && grid != null,
            enter = fadeIn(Noor.motion.standard()) + scaleIn(Noor.motion.standard(), initialScale = 1.04f),
            exit = fadeOut(Noor.motion.quick()) + scaleOut(Noor.motion.quick(), targetScale = 1.04f),
        ) {
            val layout = grid ?: return@AnimatedVisibility
            val rendered = remember(state.pages, layout.capacity) { state.pages.flatMap { it.chunked(layout.capacity) } }
            val base = remember(rendered, state.dock) {
                Arrangement(rendered.map { page -> page.map { it.itemId } }, state.dock.map { it.itemId })
            }
            val entries = remember(rendered) { rendered.flatten().associateBy { it.itemId } }
            val shownPages = (drag.pending ?: base).pages.map { ids -> ids.mapNotNull(entries::get) }
            val colors = Noor.colors
            PageOverview(
                pages = shownPages,
                columns = state.settings.home.gridColumns,
                rows = layout.rows,
                aspect = layout.aspect,
                currentPage = pagerState.currentPage,
                numerals = appearance.numerals,
                onOpen = { page ->
                    scope.launch { pagerState.scrollToPage(page) }
                    edit.onOverviewChange(false)
                },
                onMove = { from, to ->
                    HomeArrangement.movePage(drag.pending ?: base, from, to)?.let {
                        // Shown at once; the database catches up a moment later.
                        drag.pending = it
                        edit.onArrange(it)
                    }
                },
                onDelete = edit.onRemoveItems,
                onAdd = {
                    edit.onOverviewChange(false)
                    edit.onEditingChange(true)
                    newPageRequested = true
                },
                onDone = { edit.onOverviewChange(false) },
                modifier = Modifier
                    .fillMaxSize()
                    // Opaque: the page underneath showing through the glass cards read as their content.
                    .background(Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom)))
                    // Takes every touch, so nothing underneath reacts while it is open.
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }
    }
}

/** Keeps the dragged icon's target in step when the pager settles on another page. */
@Composable
private fun PagerSync(pagerState: PagerState, drag: HomeDragController) {
    LaunchedEffect(pagerState.currentPage) { drag.updateCandidate() }
}

@Composable
private fun haloPulse(active: Boolean): State<Float> {
    if (!active) return remember { mutableFloatStateOf(0.5f) }
    val transition = rememberInfiniteTransition(label = "halo")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = Noor.motion.pulse(),
        label = "haloPulse",
    )
}

@Composable
private fun EditBar(onDone: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.home_edit_hint),
            style = Noor.type.bodySmall.onWallpaper(),
            color = Noor.colors.secondaryOnWallpaper(),
            modifier = Modifier.weight(1f).padding(end = NoorSpacing.md),
        )
        DoneButton(onDone)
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

/**
 * One app page. Every tile is a keyed child of a single box placed at its cell, so when the
 * arrangement changes (a drag preview, a new column count) tiles glide to their new cells.
 */
@Composable
private fun AppGridPage(
    page: Int,
    entries: List<HomeEntry>,
    columns: Int,
    rows: Int,
    cellHeight: Dp,
    iconSize: Dp,
    showLabels: Boolean,
    editing: Boolean,
    halo: State<Float>,
    drag: HomeDragController,
    callbacks: HomeCallbacks,
    onRemove: (HomeEntry) -> Unit,
    onNudge: (Long, Int) -> Boolean,
) {
    val density = LocalDensity.current
    val reduceMotion = Noor.motion.reduced
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(horizontal = NoorSpacing.sm)
            .onGloballyPositioned { coordinates ->
                val bounds = drag.boundsOf(coordinates) ?: return@onGloballyPositioned
                with(density) {
                    drag.grids[page] = HomeDropResolver.Grid(
                        bounds = bounds,
                        columns = columns,
                        rows = rows,
                        cellHeight = cellHeight.toPx(),
                        iconCenterY = (iconSize / 2 + if (showLabels) 10.dp else 12.dp).toPx(),
                        iconSize = iconSize.toPx(),
                    )
                }
            },
    ) {
        val cellWidth = maxWidth / columns
        if (editing) {
            // Free cells, so it's clear where an icon can go.
            for (index in entries.size until columns * rows) {
                EmptyCell(index, columns, cellWidth, cellHeight, iconSize)
            }
            if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.home_edit_new_page),
                    style = Noor.type.bodySmall.onWallpaper(),
                    color = Noor.colors.secondaryOnWallpaper(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = NoorSpacing.xxl),
                )
            }
        }
        entries.forEachIndexed { index, entry ->
            key(entry.itemId) {
                val target = with(density) {
                    IntOffset((cellWidth * (index % columns)).roundToPx(), (cellHeight * (index / columns)).roundToPx())
                }
                val animated by animateIntOffsetAsState(
                    target,
                    Noor.motion.settle(),
                    label = "cell",
                )
                Box(
                    Modifier
                        .offset { if (reduceMotion) target else animated }
                        .size(cellWidth, cellHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    GridTile(entry, iconSize, showLabels, HomeSurface.Page, editing, halo, drag, callbacks, onRemove, onNudge)
                }
            }
        }
    }
}

@Composable
private fun EmptyCell(index: Int, columns: Int, cellWidth: Dp, cellHeight: Dp, iconSize: Dp) {
    val outline = Noor.colors.glassBorderBottom
    Box(
        Modifier
            .offset(x = cellWidth * (index % columns), y = cellHeight * (index / columns))
            .size(cellWidth, cellHeight),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(iconSize)
                .drawBehind {
                    drawRoundRect(
                        color = outline,
                        cornerRadius = CornerRadius(size.minDimension * 0.28f),
                        style = Stroke(width = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                    )
                },
        )
    }
}

/** An app or folder on a page or in the dock, with the edit-mode extras. */
@Composable
private fun GridTile(
    entry: HomeEntry,
    iconSize: Dp,
    showLabels: Boolean,
    surface: HomeSurface,
    editing: Boolean,
    halo: State<Float>,
    drag: HomeDragController,
    callbacks: HomeCallbacks,
    onRemove: (HomeEntry) -> Unit,
    onNudge: (Long, Int) -> Boolean,
) {
    val held = drag.itemId == entry.itemId
    val mergeTarget = (drag.shown as? DropTarget.Merge)?.targetId == entry.itemId
    val scale by animateFloatAsState(if (mergeTarget) 1.14f else 1f, Noor.motion.responsive(), label = "mergeScale")
    val glow = Noor.colors.accentGlow
    val earlier = stringResource(R.string.home_move_earlier)
    val later = stringResource(R.string.home_move_later)
    val label = when (entry) {
        is HomeEntry.App -> entry.app.label
        is HomeEntry.Folder -> entry.title.ifBlank { stringResource(R.string.home_folder_untitled) }
    }
    val removeLabel = stringResource(R.string.home_remove_item, label)
    Box(
        Modifier
            .alpha(if (held) 0f else 1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .liftOnLongPress(drag, entry.itemId, surface)
            .then(
                if (editing) {
                    Modifier
                        .drawBehind {
                            val inset = 2.dp.toPx()
                            drawRoundRect(
                                color = glow.copy(alpha = 0.16f + 0.22f * halo.value),
                                topLeft = Offset((size.width - iconSize.toPx()) / 2 - inset, 6.dp.toPx() - inset),
                                size = androidx.compose.ui.geometry.Size(iconSize.toPx() + inset * 2, iconSize.toPx() + inset * 2),
                                cornerRadius = CornerRadius(iconSize.toPx() * 0.3f),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                        .semantics {
                            customActions = buildList {
                                add(CustomAccessibilityAction(earlier) { onNudge(entry.itemId, -1) })
                                add(CustomAccessibilityAction(later) { onNudge(entry.itemId, 1) })
                                if (entry is HomeEntry.App) add(CustomAccessibilityAction(removeLabel) { onRemove(entry); true })
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        when (entry) {
            is HomeEntry.App -> AppTile(
                appKey = entry.app.key,
                label = entry.app.label,
                iconSize = iconSize,
                showLabel = showLabels,
                longClickLabel = stringResource(UiR.string.menu_options),
                detectLongPress = false,
                onClick = { bounds -> if (!editing) callbacks.onLaunch(entry.app, bounds) },
                onLongClick = { callbacks.onAppLongPress(entry.app, entry, surface) },
            )
            is HomeEntry.Folder -> FolderTile(entry, iconSize, showLabels) { callbacks.onOpenFolder(entry) }
        }
        if (editing && entry is HomeEntry.App) {
            RemoveBadge(removeLabel, Modifier.align(Alignment.TopStart)) { onRemove(entry) }
        }
    }
}

@Composable
private fun RemoveBadge(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(28.dp)
            .clip(NoorShapes.pill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(NoorShapes.pill)
                .background(Noor.colors.glassStrong)
                .border(1.dp, Noor.colors.glassBorderTop, NoorShapes.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Minus, contentDescription = null, tint = Noor.colors.textPrimary, modifier = Modifier.size(14.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTile(folder: HomeEntry.Folder, iconSize: Dp, showLabels: Boolean, onClick: () -> Unit) {
    val title = folder.title.ifBlank { stringResource(R.string.home_folder_untitled) }
    Column(
        Modifier.clip(NoorShapes.medium).combinedClickable(role = Role.Button, onClickLabel = title, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = LayoutArrangement.spacedBy(6.dp),
    ) {
        FolderIcon(folder, iconSize)
        if (showLabels) {
            Text(
                title,
                style = Noor.type.label.onWallpaper(),
                color = Noor.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(iconSize + 22.dp),
            )
        }
    }
}

@Composable
internal fun FolderIcon(folder: HomeEntry.Folder, iconSize: Dp) {
    Box(Modifier.size(iconSize).glass(Noor.colors, NoorShapes.medium, strong = true).padding(iconSize * 0.12f)) {
        val minis = folder.apps.take(4)
        Column(verticalArrangement = LayoutArrangement.spacedBy(iconSize * 0.06f)) {
            minis.chunked(2).forEach { pair ->
                Row(horizontalArrangement = LayoutArrangement.spacedBy(iconSize * 0.06f)) {
                    pair.forEach { AppIcon(it.key, iconSize * 0.35f) }
                }
            }
        }
    }
}

/**
 * The dock: its apps around the App Library button. Apps are keyed children placed in evenly
 * spaced slots, so they glide aside when an app is dragged in.
 */
@Composable
private fun Dock(
    dock: List<HomeEntry.App>,
    callbacks: HomeCallbacks,
    editing: Boolean,
    drag: HomeDragController,
    onRemove: (HomeEntry) -> Unit,
    onNudge: (Long, Int) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val libraryLabel = stringResource(R.string.home_app_library)
    val iconSize = NoorSizes.dockIcon
    val density = LocalDensity.current
    val reduceMotion = Noor.motion.reduced
    val halo = remember { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(NoorSizes.dockHeight)
            .glass(Noor.colors, NoorShapes.extraLarge)
            .onGloballyPositioned { coordinates ->
                val bounds = drag.boundsOf(coordinates) ?: return@onGloballyPositioned
                drag.dock = HomeDropResolver.Dock(bounds, slack = with(density) { 16.dp.toPx() })
            }
            .padding(horizontal = NoorSpacing.sm),
    ) {
        val slots = dock.size + 1
        val split = (dock.size + 1) / 2
        val slotWidth = maxWidth / slots
        fun slotOffset(visual: Int): IntOffset = with(density) { IntOffset((slotWidth * visual).roundToPx(), 0) }
        dock.forEachIndexed { index, entry ->
            key(entry.itemId) {
                val target = slotOffset(if (index < split) index else index + 1)
                val animated by animateIntOffsetAsState(target, Noor.motion.settle(), label = "dock")
                Box(
                    Modifier.offset { if (reduceMotion) target else animated }.size(slotWidth, NoorSizes.dockHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    GridTile(entry, iconSize, showLabels = false, HomeSurface.Dock, editing, halo, drag, callbacks, onRemove, onNudge)
                }
            }
        }
        val library = slotOffset(split)
        val animatedLibrary by animateIntOffsetAsState(library, Noor.motion.settle(), label = "library")
        Box(
            Modifier.offset { if (reduceMotion) library else animatedLibrary }.size(slotWidth, NoorSizes.dockHeight),
            contentAlignment = Alignment.Center,
        ) {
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
        }
    }
}

/**
 * The held icon, drawn above the pages and dock and following the finger. It is placed with
 * absolute coordinates, so it stays under the finger in right-to-left layouts too.
 */
@Composable
private fun DragOverlay(drag: HomeDragController, entries: Map<Long, HomeEntry>, iconSize: Dp) {
    val entry = drag.itemId?.let(entries::get) ?: return
    val mergeHover = drag.shown is DropTarget.Merge
    val lift by animateFloatAsState(if (mergeHover) 0.88f else 1.1f, Noor.motion.responsive(), label = "lift")
    val width = with(LocalDensity.current) { drag.tileSize.width.toDp() }
    val icon = if (drag.surface == HomeSurface.Dock) NoorSizes.dockIcon else iconSize
    Layout(
        content = {
            Box(
                Modifier.width(width).graphicsLayer { scaleX = lift; scaleY = lift; alpha = 0.96f },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.padding(top = 6.dp)) {
                    when (entry) {
                        is HomeEntry.App -> AppIcon(entry.app.key, icon)
                        is HomeEntry.Folder -> FolderIcon(entry, icon)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize().onGloballyPositioned { drag.overlayLayer = it },
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            val position = drag.pointer - drag.grab - drag.overlayOrigin()
            placeable.place(position.round())
        }
    }
}

/** The latest arrangement and actions, refreshed after every composition for the gesture code. */
internal class DragEnv(
    val base: Arrangement,
    val entries: Map<Long, HomeEntry>,
    val capacity: Int,
    val rtl: Boolean,
    val currentPage: () -> Int,
    val arrange: (Arrangement) -> Unit,
    val merge: (draggedId: Long, targetId: Long, title: String) -> Unit,
    val openMenu: (HomeEntry, HomeSurface) -> Unit,
    val folderTitle: (LauncherApp, LauncherApp) -> String,
)

/** Everything about the icon being held: where it is, where it would land, and the geometry to tell. */
@Stable
internal class HomeDragController {
    var itemId by mutableStateOf<Long?>(null)
        private set
    var surface: HomeSurface = HomeSurface.Page
        private set
    var pointerId: PointerId? = null
        private set

    /** Finger position, in the home surface's coordinates. */
    var pointer by mutableStateOf(Offset.Zero)
    var start: Offset = Offset.Zero
        private set

    /** Where the finger holds the tile, from the tile's top-left. */
    var grab: Offset = Offset.Zero
        private set
    var tileSize: IntSize = IntSize.Zero
        private set
    var moved by mutableStateOf(false)

    /** The target under the finger now. */
    var candidate by mutableStateOf<DropTarget?>(null)

    /** The target the screen shows (the candidate after a short rest). */
    var shown by mutableStateOf<DropTarget?>(null)

    /** The screen edge the finger rests on: -1 left, 1 right, 0 none. */
    var edge by mutableIntStateOf(0)

    /** A saved arrangement shown until the database catches up, so nothing jumps back. */
    var pending by mutableStateOf<Arrangement?>(null)

    var env: DragEnv? = null
    var root: LayoutCoordinates? = null
    val grids = HashMap<Int, HomeDropResolver.Grid>()
    var dock: HomeDropResolver.Dock? = null

    val isActive: Boolean get() = itemId != null

    fun boundsOf(coordinates: LayoutCoordinates): Rect? {
        val root = root ?: return null
        if (!root.isAttached || !coordinates.isAttached) return null
        return root.localBoundingBoxOf(coordinates, clipBounds = false)
    }

    /** The full-size layer the held icon is drawn in. */
    var overlayLayer: LayoutCoordinates? = null

    /** The overlay layer's top-left in the home surface's coordinates. */
    fun overlayOrigin(): Offset {
        val root = root ?: return Offset.Zero
        val layer = overlayLayer ?: return Offset.Zero
        return if (root.isAttached && layer.isAttached) root.localPositionOf(layer, Offset.Zero) else Offset.Zero
    }

    fun pickUp(itemId: Long, surface: HomeSurface, pointerId: PointerId, position: Offset, grab: Offset, tileSize: IntSize) {
        this.surface = surface
        this.pointerId = pointerId
        this.start = position
        this.grab = grab
        this.tileSize = tileSize
        pointer = position
        moved = false
        candidate = null
        shown = null
        edge = 0
        this.itemId = itemId
    }

    fun reset() {
        itemId = null
        pointerId = null
        moved = false
        candidate = null
        shown = null
        edge = 0
    }

    /** What the pages and dock show: the live preview while dragging, else the saved arrangement. */
    fun arrangementToShow(base: Arrangement, capacity: Int, entries: Map<Long, HomeEntry>): Arrangement {
        val id = itemId
        val target = shown
        if (id != null && moved && (target is DropTarget.PageSlot || target is DropTarget.DockSlot)) {
            HomeArrangement.move(
                base, id, target, capacity, HomeLayoutRepository.DOCK_CAPACITY,
                isFolder = entries[id] is HomeEntry.Folder, dropEmptyPages = false,
            )?.let { return it }
        }
        return pending ?: base
    }

    fun updateCandidate() {
        val env = env ?: return
        val id = itemId ?: return
        if (!moved) return
        val entry = env.entries[id]
        val pagerPage = env.currentPage()
        val appPage = pagerPage - 1
        val without = env.base.without(id)
        val displayed = arrangementToShow(env.base, env.capacity, env.entries).pages.getOrElse(appPage) { emptyList() }
        candidate = HomeDropResolver.resolve(
            pointer = pointer,
            page = appPage,
            grid = grids[pagerPage],
            displayed = displayed,
            basePageSize = without.pages.getOrElse(appPage) { emptyList() }.size,
            dock = dock,
            baseDock = without.dock,
            dockCapacity = HomeLayoutRepository.DOCK_CAPACITY,
            draggedId = id,
            draggedFromDock = id in env.base.dock,
            draggedIsFolder = entry is HomeEntry.Folder,
            rtl = env.rtl,
        )
    }

    /** The finger lifted: open the menu if the icon never moved, otherwise drop it. */
    fun release() {
        val env = env
        val id = itemId
        if (env == null || id == null) {
            reset()
            return
        }
        val entry = env.entries[id]
        if (!moved) {
            val from = surface
            reset()
            entry?.let { env.openMenu(it, from) }
            return
        }
        val target = when (val c = candidate) {
            is DropTarget.Merge -> if (shown == c) c else shown
            else -> c
        }
        when (target) {
            is DropTarget.Merge -> {
                val dragged = entry as? HomeEntry.App
                val onto = env.entries[target.targetId]
                if (dragged != null && onto != null) {
                    pending = env.base.without(id)
                    val title = (onto as? HomeEntry.App)?.let { env.folderTitle(it.app, dragged.app) }.orEmpty()
                    env.merge(id, target.targetId, title)
                }
            }
            is DropTarget.PageSlot, is DropTarget.DockSlot -> {
                HomeArrangement.move(
                    env.base, id, target, env.capacity, HomeLayoutRepository.DOCK_CAPACITY,
                    isFolder = entry is HomeEntry.Folder, dropEmptyPages = true,
                )?.takeIf { it != env.base }?.let {
                    pending = it
                    env.arrange(it)
                }
            }
            null -> Unit
        }
        reset()
    }
}

private class CoordinatesHolder {
    var coordinates: LayoutCoordinates? = null
}

/**
 * Lifts the tile for dragging after a long press. Only the lift happens here; the finger is then
 * followed by the home surface itself, so the drag survives the tile moving or leaving the page.
 */
private fun Modifier.liftOnLongPress(drag: HomeDragController, itemId: Long, surface: HomeSurface): Modifier = composed {
    val holder = remember { CoordinatesHolder() }
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    Modifier
        .onGloballyPositioned { holder.coordinates = it }
        .pointerInput(itemId, surface) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                val coordinates = holder.coordinates ?: return@awaitEachGesture
                val root = drag.root ?: return@awaitEachGesture
                if (!coordinates.isAttached || !root.isAttached || drag.isActive) return@awaitEachGesture
                if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                drag.pickUp(
                    itemId = itemId,
                    surface = surface,
                    pointerId = longPress.id,
                    position = root.localPositionOf(coordinates, longPress.position),
                    grab = longPress.position,
                    tileSize = coordinates.size,
                )
                longPress.consume()
            }
        }
}

/** A folder made by dropping one app on another is named after their shared category. */
internal fun folderTitle(a: LauncherApp, b: LauncherApp, arabic: Boolean): String =
    if (a.category == b.category && a.category != AppCategory.OTHER) {
        if (arabic) a.category.arabicLabel else a.category.englishLabel
    } else {
        ""
    }

private const val SLOT_DWELL_MS = 110L
private const val MERGE_DWELL_MS = 320L
private const val EDGE_DWELL_MS = 550L
private const val EDGE_REPEAT_MS = 750L
private const val PENDING_TIMEOUT_MS = 1_500L
