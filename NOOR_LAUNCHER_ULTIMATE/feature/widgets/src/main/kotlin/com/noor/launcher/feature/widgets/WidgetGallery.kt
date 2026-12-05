package com.noor.launcher.feature.widgets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartToolsLayout
import com.noor.launcher.core.model.WidgetFrame
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.NoorBottomSheet
import com.noor.launcher.core.ui.rememberSyncedTextFieldState
import kotlinx.coroutines.launch

/** An app in the gallery, as one string so the open page survives rotation. */
private val GalleryApp.key: String get() = "$packageName|$userSerial"

/**
 * Adding a widget, as on iOS: NOOR's own widgets first, then the apps that offer widgets, with a
 * search over both. Choosing one opens its page: each size it comes in, drawn live (NOOR's from
 * the real prayer times, Quran place and count; an app's from the preview it ships), and Add.
 */
@Composable
internal fun WidgetGallery(
    state: SmartToolsUiState,
    frame: WidgetFrame,
    host: WidgetHost,
    loadApps: suspend () -> List<GalleryApp>,
    loadPreview: suspend (WidgetProvider) -> GalleryPreview,
    onAddNoor: (NoorWidgetKind, WidgetSize) -> Unit,
    onAddApp: (WidgetProvider, WidgetSize) -> Unit,
    onDismiss: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val apps by produceState<List<GalleryApp>?>(null) { value = loadApps() }
    NoorBottomSheet(onDismiss) {
        BackHandler(enabled = page.isNotEmpty()) { page = "" }
        Column(Modifier.fillMaxWidth().fillMaxHeight(GALLERY_HEIGHT)) {
            val kind = page.takeIf { it.startsWith(NOOR_PAGE) }?.let { NoorWidgetKind.fromId(it.removePrefix(NOOR_PAGE)) }
            val app = page.takeIf { it.startsWith(APP_PAGE) }?.let { key -> apps?.firstOrNull { it.key == key.removePrefix(APP_PAGE) } }
            when {
                kind != null -> KindPage(kind, state, frame, onBack = { page = "" }) { size -> onAddNoor(kind, size) }
                app != null -> AppPage(app, frame, host, loadPreview, onBack = { page = "" }, onAdd = onAddApp)
                else -> GalleryHome(
                    query = query,
                    onQuery = { query = it },
                    apps = apps,
                    onKind = { page = NOOR_PAGE + it.id },
                    onApp = { page = APP_PAGE + it.key },
                    onClose = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun GalleryHome(
    query: String,
    onQuery: (String) -> Unit,
    apps: List<GalleryApp>?,
    onKind: (NoorWidgetKind) -> Unit,
    onApp: (GalleryApp) -> Unit,
    onClose: () -> Unit,
) {
    val colors = Noor.colors
    val needle = remember(query) { ArabicText.normalize(query.trim()) }
    fun matches(vararg texts: String?): Boolean = needle.isEmpty() || texts.any { it != null && ArabicText.normalize(it).contains(needle) }
    val kinds = NoorWidgetKind.entries.map { Triple(it, stringResource(it.nameRes), stringResource(it.aboutRes)) }
        .filter { (_, name, about) -> matches(name, about) }
    val shownApps = apps?.filter { app -> matches(app.label) || app.providers.any { matches(it.label, it.description) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NoorSpacing.xxl)) {
        item { SheetTitle(stringResource(R.string.gallery_title), leading = null, trailing = { NoorIconButton(NoorIcons.Close, stringResource(R.string.gallery_close), tint = colors.textSecondary, onClick = onClose) }) }
        item { GallerySearchField(query, onQuery, stringResource(R.string.gallery_search)) }
        if (kinds.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.gallery_noor)) }
            item {
                RowGroup {
                    kinds.forEachIndexed { index, (kind, name, about) ->
                        if (index > 0) GroupDivider()
                        GalleryRow(name, about, onClick = { onKind(kind) }) { KindTile(kind.icon, kind.isIslamic) }
                    }
                }
            }
        }
        if (needle.isEmpty()) item { Note(NoorIcons.Info, stringResource(R.string.gallery_weather_note)) }
        item { SectionHeader(stringResource(R.string.gallery_apps)) }
        when {
            shownApps == null -> item { Note(null, stringResource(R.string.gallery_loading)) }
            apps.isEmpty() -> item { Note(null, stringResource(R.string.gallery_no_apps)) }
            shownApps.isNotEmpty() -> item {
                RowGroup {
                    shownApps.forEachIndexed { index, app ->
                        if (index > 0) GroupDivider()
                        val count = pluralStringResource(R.plurals.gallery_widgets_count, app.providers.size, app.providers.size)
                        GalleryRow(app.label, count, onClick = { onApp(app) }) { AppGlyph(app) }
                    }
                }
            }
        }
        if (needle.isNotEmpty() && kinds.isEmpty() && shownApps?.isEmpty() == true) {
            item { Note(NoorIcons.Search, stringResource(R.string.gallery_no_results)) }
        }
        item { Note(NoorIcons.Shield, stringResource(R.string.gallery_consent_note)) }
    }
}

/** One of NOOR's widgets: its sizes side by side to swipe through, drawn live, and Add. */
@Composable
private fun KindPage(kind: NoorWidgetKind, state: SmartToolsUiState, frame: WidgetFrame, onBack: () -> Unit, onAdd: (WidgetSize) -> Unit) {
    val colors = Noor.colors
    val motion = Noor.motion
    val scope = rememberCoroutineScope()
    val sizes = kind.sizes
    val featured = SmartToolsLayout.defaults.firstOrNull { it.first == kind }?.second ?: sizes.first()
    val pager = rememberPagerState(initialPage = sizes.indexOf(featured).coerceAtLeast(0)) { sizes.size }
    val current = sizes[pager.currentPage.coerceIn(sizes.indices)]
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SheetTitle(stringResource(kind.nameRes), leading = { BackButton(onBack) }, trailing = null)
        Text(
            stringResource(kind.aboutRes),
            style = Noor.type.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xxl),
        )
        Spacer(Modifier.height(NoorSpacing.xl))
        HorizontalPager(pager, Modifier.fillMaxWidth().height(frame.heightOf(WidgetSize.LARGE).dp)) { index ->
            val size = sizes[index]
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NoorWidget(kind, size, state, actions = null, modifier = Modifier.size(frame.widthOf(size).dp, frame.heightOf(size).dp))
            }
        }
        Spacer(Modifier.height(NoorSpacing.lg))
        if (sizes.size > 1) {
            SizePicker(sizes, current, { size -> scope.launch { pager.animateScrollToPage(sizes.indexOf(size), animationSpec = motion.standard()) } }, Modifier.padding(horizontal = NoorSpacing.xxl))
            Spacer(Modifier.height(NoorSpacing.lg))
        }
        NoorPrimaryButton(
            stringResource(R.string.gallery_add),
            onClick = { onAdd(current) },
            icon = NoorIcons.Plus,
            modifier = Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xxl),
        )
        Spacer(Modifier.height(NoorSpacing.xxl))
    }
}

/** One app's widgets, each with its sizes, its preview and Add. */
@Composable
private fun AppPage(
    app: GalleryApp,
    frame: WidgetFrame,
    host: WidgetHost,
    loadPreview: suspend (WidgetProvider) -> GalleryPreview,
    onBack: () -> Unit,
    onAdd: (WidgetProvider, WidgetSize) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SheetTitle(app.label, leading = { BackButton(onBack) }, trailing = null)
        app.providers.forEachIndexed { index, provider ->
            if (index > 0) Spacer(Modifier.height(NoorSpacing.xl))
            ProviderCard(provider, frame, host, loadPreview, onAdd)
        }
        Spacer(Modifier.height(NoorSpacing.xxl))
    }
}

@Composable
private fun ProviderCard(
    provider: WidgetProvider,
    frame: WidgetFrame,
    host: WidgetHost,
    loadPreview: suspend (WidgetProvider) -> GalleryPreview,
    onAdd: (WidgetProvider, WidgetSize) -> Unit,
) {
    val colors = Noor.colors
    val sizes = remember(provider, frame) { provider.spec.sizesIn(frame) }
    var size by rememberSaveable(provider.flattened) { mutableStateOf(provider.spec.defaultSizeIn(frame)) }
    val preview by produceState<GalleryPreview?>(null, provider) { value = loadPreview(provider) }
    Column(Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg)) {
        Text(provider.label, style = Noor.type.titleSmall, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
        provider.description?.let { Text(it, style = Noor.type.bodySmall, color = colors.textSecondary) }
        Spacer(Modifier.height(NoorSpacing.md))
        Box(Modifier.fillMaxWidth().height(frame.heightOf(sizes.max()).dp), contentAlignment = Alignment.Center) {
            AppWidgetPreview(provider, preview, host, Modifier.size(frame.widthOf(size).dp, frame.heightOf(size).dp))
        }
        Spacer(Modifier.height(NoorSpacing.md))
        if (sizes.size > 1) {
            SizePicker(sizes, size, { size = it })
            Spacer(Modifier.height(NoorSpacing.md))
        }
        NoorPrimaryButton(stringResource(R.string.gallery_add), onClick = { onAdd(provider, size) }, icon = NoorIcons.Plus, modifier = Modifier.fillMaxWidth())
    }
}

/** A sheet's title, centred, with room on each side for a button. */
@Composable
private fun SheetTitle(title: String, leading: (@Composable () -> Unit)?, trailing: (@Composable () -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(NoorSizes.touchTarget)) { leading?.invoke() }
        Text(
            title,
            style = Noor.type.title,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Box(Modifier.size(NoorSizes.touchTarget)) { trailing?.invoke() }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    NoorIconButton(NoorIcons.Back, stringResource(R.string.gallery_back), tint = Noor.colors.accentGlow, onClick = onBack)
}

@Composable
private fun RowGroup(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large)) { content() }
}

@Composable
private fun GalleryRow(title: String, subtitle: String?, onClick: () -> Unit, leading: @Composable () -> Unit) {
    val colors = Noor.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.body, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = Noor.type.caption, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(NoorIcons.Forward, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(NoorSizes.iconSmall))
    }
}

/** An app's icon, or the widgets glyph for an app NOOR does not list (a widget-only app). */
@Composable
private fun AppGlyph(app: GalleryApp) {
    val icon = app.icon
    if (icon != null) AppIcon(icon, 44.dp) else KindTile(NoorIcons.Widgets, islamic = false)
}

@Composable
private fun Note(icon: ImageVector?, text: String) {
    val colors = Noor.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(NoorSizes.iconSmall))
        Text(text, style = Noor.type.caption, color = colors.textSecondary, modifier = Modifier.weight(1f))
    }
}

/** NOOR's search pill, here searching the gallery. */
@Composable
private fun GallerySearchField(value: String, onValueChange: (String) -> Unit, hint: String) {
    val colors = Noor.colors
    val focus = LocalFocusManager.current
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight)
            .glass(colors, NoorShapes.pill)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, style = Noor.type.body, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                state = rememberSyncedTextFieldState(value, onValueChange),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = Noor.type.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentGlow),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            )
        }
        if (value.isNotEmpty()) {
            NoorIconButton(NoorIcons.Close, stringResource(R.string.gallery_clear), tint = colors.textSecondary) { onValueChange("") }
        } else {
            Spacer(Modifier.size(NoorSizes.touchTarget))
        }
    }
}

private const val NOOR_PAGE = "noor:"
private const val APP_PAGE = "app:"

/** The gallery is nearly the whole screen, as on iOS, so its pages do not jump in height. */
private const val GALLERY_HEIGHT = 0.94f
