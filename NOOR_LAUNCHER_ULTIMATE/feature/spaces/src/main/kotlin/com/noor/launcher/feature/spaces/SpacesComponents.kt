package com.noor.launcher.feature.spaces

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock

/** A page of the spaces: NOOR's top bar over the page's content, inside the safe area. */
@Composable
internal fun SpacePage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Noor.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        NoorTopBar(title, onBack = onBack, backLabel = stringResource(R.string.spaces_back), actions = actions)
        content()
    }
}

@Composable
internal fun SpaceList(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NoorSpacing.xxxl), content = content)
}

/** Shrinks a little while pressed, the way a card answers a finger. */
@Composable
internal fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) PRESSED_SCALE else 1f, Noor.motion.quick(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private const val PRESSED_SCALE = 0.97f

/** An icon on a soft disc of its colour. */
@Composable
internal fun Glyph(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(modifier.size(size).clip(NoorShapes.pill).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/** A card the whole of which is one button: shrinks under the finger, read by TalkBack as one. */
@Composable
internal fun CardButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    islamicTint: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction)
            .glass(Noor.colors, NoorShapes.large, strong = strong, islamicTint = islamicTint)
            .clip(NoorShapes.large)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        content = content,
    )
}

/** A square-ish tile for a grid of two: glyph on top, then the name and a line under it. */
@Composable
internal fun GridTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 128.dp,
    strong: Boolean = false,
) {
    CardButton(onClick, modifier, strong = strong) {
        Column(Modifier.fillMaxWidth().heightIn(min = minHeight).padding(NoorSpacing.lg), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
            Glyph(icon, tint)
            Spacer(Modifier.weight(1f, fill = false).heightIn(min = NoorSpacing.sm))
            Text(title, style = Noor.type.titleSmall, color = Noor.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A row that fills the page's width with equal cells. */
@Composable
internal fun TileRow(vararg cells: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        cells.forEach { cell -> cell(Modifier.weight(1f).fillMaxHeight()) }
    }
}

/** A quiet caption under a section: where something comes from, or what NOOR does not do. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Noor.type.caption,
        color = Noor.colors.textTertiary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.lg),
    )
}

/** The next prayer in a word, its time and how long until it; nothing until the times are ready. */
@Composable
internal fun NextPrayerLine(prayer: PrayerState?, modifier: Modifier = Modifier) {
    val ready = prayer as? PrayerState.Ready ?: return
    val next = ready.next
    val name = if (isArabicUi()) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
    val time = NoorFormat.time(next.time, use24HourClock(), LocalAppearance.current.numerals, currentLocale())
    Row(
        modifier
            .glass(Noor.colors, NoorShapes.pill, islamicTint = true)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Mosque, null, tint = Noor.colors.islamic, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Text("$name · $time", style = Noor.type.label, color = Noor.colors.textPrimary, maxLines = 1)
        Spacer(Modifier.width(NoorSpacing.sm))
        Text(remainingText(next.minutesRemaining), style = Noor.type.label, color = Noor.colors.accentGlow, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * What plays and its buttons. The upper part is one tap target: it opens the player (or else the
 * media app the user picked); without notification access it offers to show what plays.
 */
@Composable
internal fun MediaCard(
    media: NowPlaying,
    app: LauncherApp?,
    actions: SpacesActions,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val colors = Noor.colors
    val canOpen = app != null || media.appPackage != null
    val onInfo: (() -> Unit)? = when {
        !media.detailed -> { { actions.onOpenSettings(SpacesLinks.SETTINGS_MEDIA_ACCESS) } }
        canOpen -> actions.onOpenPlayer
        else -> null
    }
    Column(modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(colors, NoorShapes.large, strong = large).padding(NoorSpacing.md)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(NoorShapes.medium)
                .then(if (onInfo != null) Modifier.clickable(role = Role.Button, onClick = onInfo) else Modifier)
                .semantics(mergeDescendants = true) {}
                .padding(NoorSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(media, if (large) 64.dp else 52.dp)
            Spacer(Modifier.width(NoorSpacing.md))
            Column(Modifier.weight(1f)) {
                val title = media.title ?: stringResource(if (media.playing) R.string.media_playing else R.string.media_not_playing)
                Text(title, style = if (large) Noor.type.title else Noor.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val second = when {
                    !media.detailed -> stringResource(R.string.media_show_what_plays)
                    media.artist != null -> media.artist
                    app != null && !media.playing -> stringResource(R.string.media_open_app, app.label)
                    else -> null
                }
                if (second != null) {
                    Text(
                        second,
                        style = Noor.type.bodySmall,
                        color = if (!media.detailed) colors.accentGlow else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(NoorSpacing.sm))
        // Transport controls keep the tape's direction in Arabic too (previous on the left).
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val button = if (large) 64.dp else 52.dp
                MediaButton(NoorIcons.SkipPrevious, stringResource(R.string.media_previous), button, enabled = media.canSkipPrevious) { actions.onMedia(MediaCommand.PREVIOUS) }
                MediaButton(
                    icon = if (media.playing) NoorIcons.Pause else NoorIcons.PlayFilled,
                    label = stringResource(if (media.playing) R.string.media_pause else R.string.media_play),
                    size = button + 12.dp,
                    filled = true,
                ) { actions.onMedia(MediaCommand.PLAY_PAUSE) }
                MediaButton(NoorIcons.SkipNext, stringResource(R.string.media_next), button, enabled = media.canSkipNext) { actions.onMedia(MediaCommand.NEXT) }
            }
        }
    }
}

@Composable
private fun Artwork(media: NowPlaying, size: Dp) {
    val colors = Noor.colors
    val art = media.art
    val image = remember(art) { art?.asImageBitmap() }
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(NoorShapes.small))
    } else {
        Box(Modifier.size(size).clip(NoorShapes.small).background(colors.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(NoorIcons.Music, contentDescription = null, tint = colors.accentGlow, modifier = Modifier.size(size * 0.45f))
        }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, label: String, size: Dp, enabled: Boolean = true, filled: Boolean = false, onClick: () -> Unit) {
    val colors = Noor.colors
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else DIMMED)
            .clip(NoorShapes.pill)
            .then(if (filled) Modifier.background(colors.accent) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) colors.onAccent else colors.textPrimary, modifier = Modifier.size(size * 0.42f))
    }
}

private const val DIMMED = 0.38f

/** The user's apps as a grid of four, NOOR's icons and names, each opening its app. */
internal fun LazyListScope.appGrid(apps: List<LauncherApp>, onOpen: (LauncherApp) -> Unit) {
    items(apps.chunked(GRID_COLUMNS), key = { row -> "apps|" + row.first().key.flatten() }) { row ->
        Row(Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().padding(vertical = NoorSpacing.xs)) {
            row.forEach { app -> AppCell(app, { onOpen(app) }, Modifier.weight(1f)) }
            repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun AppCell(app: LauncherApp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction)
            .clip(NoorShapes.medium)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = NoorSpacing.sm, horizontal = NoorSpacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app.key, 56.dp, contentDescription = null)
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(app.label, style = Noor.type.caption, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private const val GRID_COLUMNS = 4
