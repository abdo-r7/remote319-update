package com.noor.launcher.feature.appdrawer

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorChip
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.ui.AppActionsSheet
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.CategorySheet
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.SheetAction
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.launchOptions
import com.noor.launcher.core.ui.rememberSyncedTextFieldState
import com.noor.launcher.core.ui.toAndroidRect
import kotlinx.coroutines.launch

/** Destinations of other screens that the App Library can open. */
object LibraryDestinations {
    const val SEARCH_SETTINGS = "search"
}

/**
 * The App Library overlay. [searchRequest] > 0 opens it focused on search (optionally with
 * [initialQuery], e.g. from voice input). [onOpenSettings] opens a NOOR settings page by its id.
 */
@Composable
fun AppLibraryRoute(
    searchRequest: Int,
    initialQuery: String?,
    onClose: () -> Unit,
    onOpenSettings: (destination: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenIslamic: (destination: String) -> Unit = {},
    /** Asks NOOR AI [query] in a new conversation. */
    onOpenNoorAi: (query: String) -> Unit = {},
    viewModel: AppLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewModel) { viewModel.onOpen() }
    var menuApp by remember { mutableStateOf<LauncherApp?>(null) }
    var categoryApp by remember { mutableStateOf<LauncherApp?>(null) }
    val arabic by rememberUpdatedState(isArabicUi())
    var text by rememberSaveable { mutableStateOf(initialQuery.orEmpty()) }

    LaunchedEffect(text) { viewModel.onQueryChange(text) }
    DisposableEffect(viewModel) { onDispose { viewModel.reset() } }
    BackHandler {
        when {
            state.expandedCategory != null -> viewModel.expand(null)
            text.isNotEmpty() -> text = ""
            else -> onClose()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.libraryEvents.collect { event ->
            val message = when (event) {
                LibraryEvent.DockFull -> resources.getString(UiR.string.event_dock_full)
                is LibraryEvent.LaunchFailed -> resources.getString(UiR.string.event_launch_failed, event.label)
                is LibraryEvent.AddedToHome -> resources.getString(UiR.string.event_added_home, event.label)
                is LibraryEvent.AddedToDock -> resources.getString(UiR.string.event_added_dock, event.label)
                is LibraryEvent.Hidden -> resources.getString(UiR.string.event_hidden, event.label)
                is LibraryEvent.CategoryChanged -> resources.getString(
                    UiR.string.event_category_changed,
                    event.label,
                    if (arabic) event.category.arabicLabel else event.category.englishLabel,
                )
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    val launch: (LauncherApp, Rect?) -> Unit = { app, bounds ->
        viewModel.launch(app, bounds?.toAndroidRect(), launchOptions(view, bounds))
        onClose()
    }
    // Every other result: the library closes once something opened; a copied answer keeps it.
    val open: (SearchTarget) -> Unit = { target ->
        when (target) {
            is SearchTarget.Shortcut -> {
                viewModel.launchShortcut(target.shortcut)
                onClose()
            }
            is SearchTarget.Activity -> {
                viewModel.recordQuery()
                // Through NOOR's lock: a contact's call in a locked dialer asks first, as the dialer would.
                if (viewModel.open(target.intent)) {
                    onClose()
                } else {
                    Toast.makeText(context, resources.getString(R.string.search_open_failed), Toast.LENGTH_SHORT).show()
                }
            }
            is SearchTarget.NoorSettings -> {
                viewModel.recordQuery()
                onOpenSettings(target.destination)
                onClose()
            }
            is SearchTarget.NoorIslamic -> {
                viewModel.recordQuery()
                onOpenIslamic(target.destination)
                onClose()
            }
            is SearchTarget.Copy -> {
                viewModel.recordQuery()
                context.copyToClipboard(target.text)
            }
            is SearchTarget.NoorAi -> {
                viewModel.recordQuery()
                onOpenNoorAi(target.query)
            }
        }
    }

    AppLibraryScreen(
        state = state,
        text = text,
        onTextChange = { text = it },
        searchRequest = searchRequest,
        onLaunch = launch,
        onLongPress = { menuApp = it },
        onModeChange = viewModel::setMode,
        onExpand = viewModel::expand,
        onGo = {
            scope.launch {
                when (val top = viewModel.topHit()) {
                    is TopHit.App -> launch(top.app, null)
                    is TopHit.Result -> open(top.result.target)
                    null -> viewModel.recordQuery()
                }
            }
        },
        onOpenResult = open,
        onSearchSettings = {
            onOpenSettings(LibraryDestinations.SEARCH_SETTINGS)
            onClose()
        },
        onWebSearch = { q ->
            viewModel.recordQuery()
            if (viewModel.open(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))) onClose()
        },
        onDeleteHistory = viewModel::deleteHistory,
        onClose = onClose,
        modifier = modifier,
    )

    val menuShortcuts by produceState(emptyList<AppShortcut>(), menuApp) {
        value = menuApp?.let { viewModel.shortcutsFor(it) }.orEmpty()
    }
    menuApp?.let { app ->
        val actions = buildList {
            add(SheetAction(stringResource(UiR.string.menu_add_to_home), NoorIcons.Plus) { viewModel.addToHome(app) })
            add(SheetAction(stringResource(UiR.string.menu_add_to_dock), NoorIcons.Plus) { viewModel.addToDock(app) })
            add(SheetAction(stringResource(UiR.string.menu_change_category), NoorIcons.Apps) { categoryApp = app })
            add(SheetAction(stringResource(UiR.string.menu_app_info), NoorIcons.Info) { viewModel.openAppInfo(app) })
            add(SheetAction(stringResource(UiR.string.menu_hide), NoorIcons.EyeOff) { viewModel.hide(app) })
            if (viewModel.canUninstall(app)) {
                add(SheetAction(stringResource(UiR.string.menu_uninstall), NoorIcons.Trash, destructive = true) {
                    viewModel.uninstallIntent(app)?.let(context::startSafely)
                })
            }
        }
        AppActionsSheet(app, actions, onDismiss = { menuApp = null }, shortcuts = menuShortcuts, onShortcut = { shortcut ->
            viewModel.launchShortcut(shortcut)
            onClose()
        })
    }
    categoryApp?.let { app ->
        CategorySheet(app, onPick = { viewModel.setCategory(app, it) }, onDismiss = { categoryApp = null })
    }
}

@Composable
fun AppLibraryScreen(
    state: AppLibraryUiState,
    text: String,
    onTextChange: (String) -> Unit,
    searchRequest: Int,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    onModeChange: (LibraryMode) -> Unit,
    onExpand: (AppCategory?) -> Unit,
    onGo: () -> Unit,
    onWebSearch: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenResult: (SearchTarget) -> Unit = {},
    onSearchSettings: () -> Unit = {},
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val closeNow by rememberUpdatedState(onClose)
    val thresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val pullToClose = remember(thresholdPx) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > thresholdPx) { pulled = 0f; closeNow() }
                } else if (consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pulled = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    LaunchedEffect(searchRequest) {
        if (searchRequest > 0) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    // Opaque: the home page must not ghost through the app grid while it scrolls.
    val backdrop = Brush.verticalGradient(listOf(Noor.colors.backgroundTop, Noor.colors.background))
    Box(modifier.fillMaxSize().background(backdrop)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total > thresholdPx) closeNow() },
                            onVerticalDrag = { _, dy -> total += dy },
                        )
                    }
                    .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(text, onTextChange, onGo, focus, Modifier.weight(1f))
                Spacer(Modifier.width(NoorSpacing.sm))
                NoorIconButton(NoorIcons.ChevronDown, stringResource(R.string.library_close), glass = true, onClick = onClose)
            }
            if (text.isNotBlank()) {
                SearchResultsGrid(state, text, onLaunch, onLongPress, onOpenResult, onWebSearch, onSearchSettings, pullToClose)
            } else {
                if (state.history.isNotEmpty()) HistoryChips(state.history, onPick = onTextChange, onDelete = onDeleteHistory)
                LibraryChips(state, onModeChange, onExpand)
                val category = state.expandedCategory
                when {
                    category != null -> CategoryApps(state, category, onLaunch, onLongPress, pullToClose)
                    state.mode == LibraryMode.CATEGORIES -> CategoriesGrid(state, onLaunch, onLongPress, onExpand, pullToClose)
                    else -> LettersGrid(state, onLaunch, onLongPress, pullToClose)
                }
            }
        }
    }
}

@Composable
private fun SearchField(text: String, onTextChange: (String) -> Unit, onGo: () -> Unit, focus: FocusRequester, modifier: Modifier) {
    val colors = Noor.colors
    val hint = stringResource(R.string.library_search_hint)
    val field = rememberSyncedTextFieldState(text, onTextChange)
    BasicTextField(
        state = field,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = Noor.type.body.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accentGlow),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        onKeyboardAction = { onGo() },
        modifier = modifier
            .height(NoorSizes.searchBarHeight)
            .focusRequester(focus)
            .semantics { contentDescription = hint },
        decorator = { inner ->
            Row(
                Modifier.fillMaxSize().glass(colors, NoorShapes.pill).padding(horizontal = NoorSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NoorIcons.Search, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(NoorSpacing.md))
                Box(Modifier.weight(1f)) {
                    if (field.text.isEmpty()) Text(hint, style = Noor.type.body, color = colors.textSecondary)
                    inner()
                }
                if (field.text.isNotEmpty()) {
                    val clear = stringResource(R.string.library_clear)
                    Box(
                        Modifier.size(36.dp).clip(NoorShapes.pill).clickable(role = Role.Button, onClickLabel = clear) { onTextChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(NoorIcons.Close, clear, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
    )
}

/**
 * The library's one row of compact chips: its two views (by category, A to Z), then each category.
 * The search field stays the main control; the chips are the way around. The chosen chip is the
 * view on screen, so an opened category needs no title or back button of its own (Back still
 * returns, and so does the view's chip).
 */
@Composable
private fun LibraryChips(state: AppLibraryUiState, onModeChange: (LibraryMode) -> Unit, onExpand: (AppCategory?) -> Unit) {
    val arabic = isArabicUi()
    val list = rememberLazyListState()
    val opened = state.expandedCategory
    // An opened category's chip may be off the row (opened from its card): bring it into view,
    // and leave the row alone when it is already in full view.
    LaunchedEffect(opened) {
        val index = state.categories.indexOfFirst { it.category == opened }
        if (index < 0) return@LaunchedEffect
        val target = LibraryMode.entries.size + 1 + index
        val info = list.layoutInfo
        val shown = info.visibleItemsInfo.firstOrNull { it.index == target }
        val whole = shown != null && shown.offset >= info.viewportStartOffset && shown.offset + shown.size <= info.viewportEndOffset
        if (!whole) list.scrollToItem(target)
    }
    LazyRow(
        state = list,
        contentPadding = PaddingValues(horizontal = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        items(LibraryMode.entries, key = { "mode_${it.name}" }) { mode ->
            NoorChip(
                stringResource(if (mode == LibraryMode.CATEGORIES) R.string.library_categories else R.string.library_alphabetical),
                onClick = {
                    onExpand(null)
                    onModeChange(mode)
                },
                selected = opened == null && state.mode == mode,
            )
        }
        item(key = "divider") {
            Box(Modifier.padding(horizontal = NoorSpacing.xs).width(1.dp).height(ChipDividerHeight).background(Noor.colors.divider))
        }
        items(state.categories, key = { "category_${it.category.name}" }) { group ->
            NoorChip(
                if (arabic) group.category.arabicLabel else group.category.englishLabel,
                onClick = { onExpand(group.category) },
                selected = opened == group.category,
            )
        }
    }
}

private val ChipDividerHeight = 20.dp

@Composable
private fun HistoryChips(history: List<String>, onPick: (String) -> Unit, onDelete: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = NoorSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        modifier = Modifier.padding(vertical = NoorSpacing.xs),
    ) {
        items(history, key = { it }) { entry ->
            Row(
                Modifier.glass(Noor.colors, NoorShapes.pill).clickable { onPick(entry) }.padding(start = NoorSpacing.md, end = NoorSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NoorIcons.Clock, null, tint = Noor.colors.textTertiary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(NoorSpacing.xs))
                Text(entry, style = Noor.type.bodySmall, color = Noor.colors.textPrimary)
                val remove = stringResource(R.string.library_history_remove, entry)
                Box(
                    Modifier.size(32.dp).clip(NoorShapes.pill).clickable(role = Role.Button, onClickLabel = remove) { onDelete(entry) },
                    contentAlignment = Alignment.Center,
                ) { Icon(NoorIcons.Close, remove, tint = Noor.colors.textTertiary, modifier = Modifier.size(14.dp)) }
            }
        }
    }
}

@Composable
private fun RecentsRow(state: AppLibraryUiState, onLaunch: (LauncherApp, Rect?) -> Unit, onLongPress: (LauncherApp) -> Unit) {
    Column {
        GroupTitle(stringResource(R.string.library_recent))
        LazyRow(contentPadding = PaddingValues(horizontal = NoorSpacing.sm)) {
            items(state.recents, key = { it.key.flatten() }) { app ->
                AppTile(
                    appKey = app.key, label = app.label, iconSize = 52.dp, showLabel = state.showLabels,
                    longClickLabel = stringResource(UiR.string.menu_options),
                    onClick = { b -> onLaunch(app, b) }, onLongClick = { onLongPress(app) },
                    modifier = Modifier.width(84.dp),
                )
            }
        }
    }
}

@Composable
internal fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Noor.type.label,
        color = Noor.colors.textSecondary,
        modifier = modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm).semantics { heading() },
    )
}

@Composable
private fun CategoriesGrid(
    state: AppLibraryUiState,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    onExpand: (AppCategory) -> Unit,
    nested: NestedScrollConnection,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(NoorSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        modifier = Modifier.fillMaxSize().nestedScroll(nested),
    ) {
        if (state.recents.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "recents") { RecentsRow(state, onLaunch, onLongPress) }
        }
        items(state.categories, key = { it.category.name }) { group ->
            CategoryCard(group, state, onLaunch, onLongPress) { onExpand(group.category) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryCard(
    group: CategoryGroup,
    state: AppLibraryUiState,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    onExpand: () -> Unit,
) {
    val arabic = isArabicUi()
    val title = if (arabic) group.category.arabicLabel else group.category.englishLabel
    Column(Modifier.glass(Noor.colors, NoorShapes.large).padding(NoorSpacing.md)) {
        Text(
            title, style = Noor.type.label, color = Noor.colors.textPrimary, maxLines = 1,
            modifier = Modifier.clip(NoorShapes.small).clickable(onClickLabel = title, onClick = onExpand).padding(bottom = NoorSpacing.sm).semantics { heading() },
        )
        // Always a 2 × 2 grid, so every card in a row has the same height.
        val cells: List<Any?> = if (group.apps.size > 4) {
            group.apps.take(3) + MoreCell
        } else {
            group.apps + List(4 - group.apps.size) { null }
        }
        Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            cells.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                    pair.forEach { cell ->
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            when (cell) {
                                is LauncherApp -> AppTile(
                                    appKey = cell.key, label = cell.label, iconSize = 56.dp, showLabel = false,
                                    badge = cell.key in state.newApps,
                                    longClickLabel = stringResource(UiR.string.menu_options),
                                    onClick = { b -> onLaunch(cell, b) }, onLongClick = { onLongPress(cell) },
                                )
                                MoreCell -> MoreCluster(group.apps.drop(3), onExpand)
                                else -> Unit // empty slot
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The fourth cell of a category with more than four apps: a mini-grid that opens the category. */
private object MoreCell

@Composable
private fun MoreCluster(apps: List<LauncherApp>, onExpand: () -> Unit) {
    val label = stringResource(R.string.library_show_all, apps.size + 3)
    Box(
        Modifier.size(56.dp).clip(NoorShapes.medium).background(Noor.colors.glass)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onExpand)
            .semantics { contentDescription = label }
            .padding(6.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            apps.take(4).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { pair.forEach { AppIcon(it.key, 20.dp) } }
            }
        }
    }
}

/** One category's apps, all of them: its chip above says which. */
@Composable
private fun CategoryApps(
    state: AppLibraryUiState,
    category: AppCategory,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    nested: NestedScrollConnection,
) {
    val apps = state.categories.firstOrNull { it.category == category }?.apps.orEmpty()
    AppsGrid(apps, state, onLaunch, onLongPress, nested)
}

@Composable
private fun AppsGrid(
    apps: List<LauncherApp>,
    state: AppLibraryUiState,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    nested: NestedScrollConnection,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(state.columns),
        contentPadding = PaddingValues(horizontal = NoorSpacing.sm, vertical = NoorSpacing.md),
        modifier = Modifier.fillMaxSize().nestedScroll(nested),
    ) {
        items(apps, key = { it.key.flatten() }) { app ->
            AppTile(
                appKey = app.key, label = app.label, iconSize = NoorSizes.appIcon, showLabel = state.showLabels,
                badge = app.key in state.newApps,
                longClickLabel = stringResource(UiR.string.menu_options),
                onClick = { b -> onLaunch(app, b) }, onLongClick = { onLongPress(app) },
            )
        }
    }
}

@Composable
private fun LettersGrid(
    state: AppLibraryUiState,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    nested: NestedScrollConnection,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(state.columns),
        contentPadding = PaddingValues(horizontal = NoorSpacing.sm, vertical = NoorSpacing.md),
        modifier = Modifier.fillMaxSize().nestedScroll(nested),
    ) {
        state.letters.forEach { group ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "h_${group.letter}") {
                Text(
                    group.letter,
                    style = Noor.type.titleSmall,
                    color = Noor.colors.accentGlow,
                    modifier = Modifier.padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm).semantics { heading() },
                )
            }
            items(group.apps, key = { it.key.flatten() }) { app ->
                AppTile(
                    appKey = app.key, label = app.label, iconSize = NoorSizes.appIcon, showLabel = state.showLabels,
                    badge = app.key in state.newApps,
                    longClickLabel = stringResource(UiR.string.menu_options),
                    onClick = { b -> onLaunch(app, b) }, onLongClick = { onLongPress(app) },
                )
            }
        }
    }
}

/** Copies [text]. Android 13 and later confirm a copy on screen themselves; before that, NOOR does. */
private fun Context.copyToClipboard(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(getString(R.string.search_section_calculator), text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, getString(R.string.search_copied, text), Toast.LENGTH_SHORT).show()
    }
}

internal fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
