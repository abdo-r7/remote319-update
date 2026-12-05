package com.noor.launcher.feature.controlcenter

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.BrightnessCurve
import com.noor.launcher.core.data.controls.Connectivity
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.WifiState
import com.noor.launcher.core.data.prayer.PrayerState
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
import kotlin.math.roundToInt

/** What the Control Center's controls do; the route fills it in. */
@Immutable
class ControlCenterActions(
    val onClose: () -> Unit,
    val onAirplane: () -> Unit,
    val onMobileData: () -> Unit,
    val onWifi: () -> Unit,
    val onBluetooth: () -> Unit,
    val onTorch: () -> Unit,
    val onDarkTheme: () -> Unit,
    val onRotationLock: () -> Unit,
    val onLocation: () -> Unit,
    val onBatterySaver: () -> Unit,
    /** A new brightness from the slider; false when NOOR may not set it. */
    val onBrightness: (position: Float) -> Boolean,
    val onVolume: (fraction: Float) -> Boolean,
    /** A slider NOOR may not move was touched: the route explains and opens Android's page. */
    val onBrightnessLocked: () -> Unit,
    val onVolumeLocked: () -> Unit,
    val onMedia: (MediaCommand) -> Unit,
    val onOpenPlayer: () -> Unit,
    val onMediaAccess: () -> Unit,
    val onPrayer: () -> Unit,
    val onQuickApp: (app: LauncherApp, bounds: Rect?) -> Unit,
    val onCustomize: () -> Unit,
    val onSystemQuickSettings: () -> Unit,
)

/**
 * NOOR's Control Center: the phone's switches, sliders, media, the next prayer and four apps on
 * one screen, laid out on a four-column grid of glass modules that always fits the screen (the
 * grid unit shrinks rather than scroll). A tap on the space between modules, a swipe up or Back
 * closes it.
 */
@Composable
fun ControlCenterScreen(state: ControlCenterUiState, actions: ControlCenterActions, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val title = stringResource(R.string.cc_title)
    val close by rememberUpdatedState(actions.onClose)
    val swipeToClose = with(LocalDensity.current) { SWIPE_TO_CLOSE.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .fillMaxSize()
            // NOOR's night sky, opaque, as behind Smart Tools: without a blur (a full-screen render
            // pass on every frame), a see-through veil leaves the home's clock and icons as ghosts
            // behind the modules. A soft light from the top gives it depth.
            .drawWithCache {
                val sky = Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom))
                val glow = Brush.radialGradient(
                    listOf(colors.accentGlow.copy(alpha = GLOW_ALPHA), colors.accentGlow.copy(alpha = 0f)),
                    center = Offset(size.width / 2, 0f),
                    radius = size.maxDimension * GLOW_REACH,
                )
                onDrawBehind {
                    drawRect(sky)
                    drawRect(glow)
                }
            }
            .pointerInput(Unit) { detectTapGestures { close() } }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -swipeToClose) close() },
                    onDragCancel = { dragged = 0f },
                ) { _, amount -> dragged += amount }
            }
            .semantics { paneTitle = title }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.lg)) {
            val gap = NoorSpacing.md
            val unit = minOf((maxWidth - gap * 3) / 4, (maxHeight - FOOTER_HEIGHT - gap * 6) / 6, MAX_UNIT)
            val double = unit * 2 + gap
            Column(
                Modifier.align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    ConnectivityModule(state.connectivity, actions, Modifier.size(double))
                    MediaModule(state.media, state.mediaApp, actions, Modifier.size(double))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            TorchTile(state, actions, Modifier.size(unit))
                            DarkThemeTile(state, actions, Modifier.size(unit))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            SwitchTile(
                                icon = NoorIcons.RotationLock,
                                label = stringResource(R.string.cc_rotation_lock),
                                on = state.switches.rotationLocked,
                                onClick = actions.onRotationLock,
                                modifier = Modifier.size(unit),
                            )
                            SwitchTile(
                                icon = NoorIcons.Location,
                                label = stringResource(R.string.cc_location),
                                on = state.switches.location,
                                onClick = actions.onLocation,
                                modifier = Modifier.size(unit),
                                opensAndroid = true,
                            )
                        }
                    }
                    VerticalSlider(
                        fraction = state.brightness.position,
                        icon = NoorIcons.Sun,
                        label = stringResource(R.string.cc_brightness),
                        note = if (state.brightness.auto) stringResource(R.string.cc_auto) else null,
                        enabled = state.brightness.canWrite,
                        onChange = actions.onBrightness,
                        onLocked = actions.onBrightnessLocked,
                        valueText = { percentText(it) },
                        modifier = Modifier.width(unit).height(double),
                    )
                    VerticalSlider(
                        fraction = state.volume.fraction,
                        icon = NoorIcons.Speaker,
                        label = stringResource(R.string.cc_volume),
                        note = null,
                        enabled = !state.volume.fixed,
                        onChange = actions.onVolume,
                        onLocked = actions.onVolumeLocked,
                        valueText = { percentText(it) },
                        modifier = Modifier.width(unit).height(double),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    SwitchTile(
                        icon = NoorIcons.BatterySaver,
                        label = stringResource(R.string.cc_battery_saver),
                        on = state.switches.batterySaver,
                        onClick = actions.onBatterySaver,
                        modifier = Modifier.size(unit),
                        opensAndroid = true,
                    )
                    PrayerCard(state.prayer, actions.onPrayer, Modifier.width(unit * 3 + gap * 2).height(unit))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    state.quickApps.forEach { app -> QuickAppTile(app, actions.onQuickApp, Modifier.size(unit)) }
                    if (state.quickApps.size < 4) AddAppsTile(actions.onCustomize, Modifier.size(unit))
                }
                Footer(state.gestureServiceOn, actions, Modifier.width(unit * 4 + gap * 3).height(FOOTER_HEIGHT))
            }
        }
    }
}

/** "45٪" in Arabic, "45%" in English, in the numerals the user chose. */
@Composable
private fun percentText(fraction: Float): String =
    stringResource(R.string.cc_percent, NoorFormat.number((fraction * 100).roundToInt().toLong(), LocalAppearance.current.numerals))

/** The slider position of the state's brightness, on Android's own curve. */
private val Brightness.position: Float get() = BrightnessCurve.position(level)

/** A tap inside a module is the module's: only the space between modules closes the panel. */
private fun Modifier.keepTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
private fun ConnectivityModule(connectivity: Connectivity, actions: ControlCenterActions, modifier: Modifier) {
    val colors = Noor.colors
    val on = stringResource(R.string.cc_on)
    val off = stringResource(R.string.cc_off)
    Box(modifier.keepTaps().glass(colors, NoorShapes.large)) {
        Column(Modifier.fillMaxSize().padding(NoorSpacing.sm), verticalArrangement = Arrangement.SpaceEvenly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundToggle(NoorIcons.Airplane, stringResource(R.string.cc_airplane), connectivity.airplane, if (connectivity.airplane) on else off, actions.onAirplane)
                val data = connectivity.mobileData
                RoundToggle(
                    icon = NoorIcons.Cellular,
                    label = stringResource(R.string.cc_mobile_data),
                    on = data == true,
                    state = when (data) {
                        null -> stringResource(R.string.cc_no_sim)
                        true -> on
                        false -> off
                    },
                    onClick = actions.onMobileData,
                    dimmed = data == null,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundToggle(
                    icon = NoorIcons.Wifi,
                    label = stringResource(R.string.cc_wifi),
                    on = connectivity.wifi != WifiState.OFF,
                    state = when (connectivity.wifi) {
                        WifiState.CONNECTED -> stringResource(R.string.cc_connected)
                        WifiState.ON -> on
                        WifiState.OFF -> off
                    },
                    onClick = actions.onWifi,
                )
                val bluetooth = connectivity.bluetooth
                RoundToggle(
                    icon = NoorIcons.Bluetooth,
                    label = stringResource(R.string.cc_bluetooth),
                    on = bluetooth == true,
                    state = when (bluetooth) {
                        null -> stringResource(R.string.cc_unavailable)
                        true -> on
                        false -> off
                    },
                    onClick = actions.onBluetooth,
                    dimmed = bluetooth == null,
                )
            }
        }
        // These four open Android's own panel: since Android 10 only the user switches them there.
        OpensAndroidMark(Modifier.align(Alignment.TopEnd).padding(NoorSpacing.md))
    }
}

@Composable
private fun RoundToggle(icon: ImageVector, label: String, on: Boolean, state: String, onClick: () -> Unit, dimmed: Boolean = false) {
    val colors = Noor.colors
    val hint = stringResource(R.string.cc_opens_android)
    Box(
        Modifier
            .size(ROUND_TOGGLE)
            .alpha(if (dimmed) DIMMED else 1f)
            .clip(NoorShapes.pill)
            .background(if (on) colors.accent else colors.glassStrong)
            .clickable(role = Role.Button, onClickLabel = hint, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) colors.onAccent else colors.textPrimary, modifier = Modifier.size(ICON))
    }
}

@Composable
private fun TorchTile(state: ControlCenterUiState, actions: ControlCenterActions, modifier: Modifier) {
    SwitchTile(
        icon = NoorIcons.Flashlight,
        label = stringResource(R.string.cc_flashlight),
        on = state.torch.on,
        onClick = actions.onTorch,
        modifier = modifier,
        dimmed = !state.torch.available,
    )
}

@Composable
private fun DarkThemeTile(state: ControlCenterUiState, actions: ControlCenterActions, modifier: Modifier) {
    val scheduled = state.switches.darkThemeScheduled
    SwitchTile(
        icon = NoorIcons.DarkTheme,
        label = stringResource(R.string.cc_dark_theme),
        on = state.switches.darkTheme,
        onClick = actions.onDarkTheme,
        modifier = modifier,
        stateOverride = if (scheduled) stringResource(R.string.cc_scheduled) else null,
        opensAndroid = scheduled,
    )
}

/**
 * A square tile. Ones that switch something themselves are switches to TalkBack; [opensAndroid]
 * ones are buttons, marked with an arrow, since they open Android's page instead.
 */
@Composable
private fun SwitchTile(
    icon: ImageVector,
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    opensAndroid: Boolean = false,
    dimmed: Boolean = false,
    stateOverride: String? = null,
) {
    val colors = Noor.colors
    val shape = NoorShapes.large
    val stateText = stateOverride ?: stringResource(if (on) R.string.cc_on else R.string.cc_off)
    val hint = stringResource(R.string.cc_opens_android)
    val interaction = if (opensAndroid) {
        Modifier.clickable(role = Role.Button, onClickLabel = hint, onClick = onClick)
    } else {
        Modifier.toggleable(value = on, role = Role.Switch, onValueChange = { onClick() })
    }
    Box(
        modifier
            .alpha(if (dimmed) DIMMED else 1f)
            .then(if (on) Modifier.clip(shape).background(colors.accent, shape) else Modifier.glass(colors, shape))
            .then(interaction)
            .semantics {
                contentDescription = label
                stateDescription = stateText
            }
            .padding(horizontal = NoorSpacing.xs, vertical = NoorSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (on) colors.onAccent else colors.textPrimary, modifier = Modifier.size(ICON))
            Spacer(Modifier.height(NoorSpacing.xs))
            Text(
                label,
                style = Noor.type.caption,
                color = if (on) colors.onAccent else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (opensAndroid) OpensAndroidMark(Modifier.align(Alignment.TopEnd).padding(NoorSpacing.xxs), tint = if (on) colors.onAccent else null)
    }
}

@Composable
private fun OpensAndroidMark(modifier: Modifier, tint: Color? = null) {
    Icon(NoorIcons.ArrowUpRight, contentDescription = null, tint = tint ?: Noor.colors.textTertiary, modifier = modifier.size(MARK))
}

/**
 * What plays, and its buttons. The upper part is one tap target, as on Apple's: with details it
 * opens the player app; without notification access it offers to show what plays.
 */
@Composable
private fun MediaModule(media: NowPlaying, app: String?, actions: ControlCenterActions, modifier: Modifier) {
    val colors = Noor.colors
    val (infoLabel, onInfo) = when {
        !media.detailed -> stringResource(R.string.cc_show_what_plays) to actions.onMediaAccess
        app != null -> stringResource(R.string.cc_open_player, app) to actions.onOpenPlayer
        else -> null to null
    }
    Column(modifier.keepTaps().glass(colors, NoorShapes.large).padding(NoorSpacing.md)) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(NoorShapes.small)
                .then(if (onInfo != null) Modifier.clickable(role = Role.Button, onClickLabel = infoLabel, onClick = onInfo) else Modifier),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(media)
                Spacer(Modifier.width(NoorSpacing.sm))
                Text(
                    app ?: stringResource(R.string.cc_media),
                    style = Noor.type.caption,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                media.title ?: stringResource(if (media.playing) R.string.cc_playing else R.string.cc_not_playing),
                style = Noor.type.label,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val artist = media.artist
            when {
                artist != null -> Text(artist, style = Noor.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                !media.detailed -> Text(
                    stringResource(R.string.cc_show_what_plays),
                    style = Noor.type.caption,
                    color = colors.accentGlow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(NoorSpacing.sm))
        }
        // Transport controls keep the tape's direction in Arabic too (previous on the left).
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MediaButton(NoorIcons.SkipPrevious, stringResource(R.string.cc_previous), enabled = media.canSkipPrevious) { actions.onMedia(MediaCommand.PREVIOUS) }
                MediaButton(
                    icon = if (media.playing) NoorIcons.Pause else NoorIcons.PlayFilled,
                    label = stringResource(if (media.playing) R.string.cc_pause else R.string.cc_play),
                    big = true,
                ) { actions.onMedia(MediaCommand.PLAY_PAUSE) }
                MediaButton(NoorIcons.SkipNext, stringResource(R.string.cc_next), enabled = media.canSkipNext) { actions.onMedia(MediaCommand.NEXT) }
            }
        }
    }
}

@Composable
private fun Artwork(media: NowPlaying) {
    val colors = Noor.colors
    val art = media.art
    val image = remember(art) { art?.asImageBitmap() }
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(ARTWORK).clip(NoorShapes.small))
    } else {
        Box(Modifier.size(ARTWORK).clip(NoorShapes.small).background(colors.glassStrong), contentAlignment = Alignment.Center) {
            Icon(NoorIcons.Music, contentDescription = null, tint = if (media.playing) colors.accentGlow else colors.textSecondary, modifier = Modifier.size(ICON_SMALL))
        }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, label: String, big: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(MEDIA_BUTTON)
            .alpha(if (enabled) 1f else DIMMED)
            .clip(NoorShapes.pill)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Noor.colors.textPrimary, modifier = Modifier.size(if (big) ICON else ICON_SMALL))
    }
}

@Composable
private fun PrayerCard(prayer: PrayerState, onClick: () -> Unit, modifier: Modifier) {
    val colors = Noor.colors
    Row(
        modifier
            .glass(colors, NoorShapes.large, islamicTint = true)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Mosque, contentDescription = null, tint = colors.islamic, modifier = Modifier.size(ICON))
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            when (prayer) {
                is PrayerState.Ready -> {
                    val next = prayer.next
                    val name = if (isArabicUi()) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
                    val time = NoorFormat.time(next.time, use24HourClock(), LocalAppearance.current.numerals, currentLocale())
                    Text(stringResource(R.string.cc_next_prayer), style = Noor.type.caption, color = colors.textSecondary, maxLines = 1)
                    Text("$name · $time", style = Noor.type.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(remainingText(next.minutesRemaining), style = Noor.type.caption, color = colors.islamic, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                PrayerState.NeedsLocation -> Text(
                    stringResource(R.string.cc_prayer_needs_location),
                    style = Noor.type.bodySmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                is PrayerState.Unavailable -> Text(
                    stringResource(R.string.cc_prayer_unavailable),
                    style = Noor.type.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickAppTile(app: LauncherApp, onLaunch: (LauncherApp, Rect?) -> Unit, modifier: Modifier) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Column(
        modifier
            .glass(Noor.colors, NoorShapes.large)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .clickable(role = Role.Button) { onLaunch(app, bounds) }
            .semantics(mergeDescendants = true) {}
            .padding(NoorSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(app.key, QUICK_APP_ICON)
        Spacer(Modifier.height(NoorSpacing.xxs))
        Text(app.label, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddAppsTile(onClick: () -> Unit, modifier: Modifier) {
    val colors = Noor.colors
    Column(
        modifier
            .glass(colors, NoorShapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(NoorSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(NoorIcons.Plus, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(ICON))
        Spacer(Modifier.height(NoorSpacing.xxs))
        Text(stringResource(R.string.cc_add_apps), style = Noor.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Footer(gestureServiceOn: Boolean, actions: ControlCenterActions, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        FooterButton(NoorIcons.Edit, stringResource(R.string.cc_customize), actions.onCustomize)
        if (gestureServiceOn) {
            Spacer(Modifier.width(NoorSpacing.sm))
            FooterButton(NoorIcons.Toggles, stringResource(R.string.cc_system_quick_settings), actions.onSystemQuickSettings)
        }
    }
}

@Composable
private fun FooterButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = Noor.colors
    Row(
        Modifier
            .clip(NoorShapes.pill)
            .glass(colors, NoorShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(ICON_SMALL))
        Spacer(Modifier.width(NoorSpacing.sm))
        Text(label, style = Noor.type.label, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val MAX_UNIT: Dp = 92.dp
private val FOOTER_HEIGHT: Dp = 48.dp
private val SWIPE_TO_CLOSE: Dp = 64.dp
private val ROUND_TOGGLE: Dp = 52.dp
private val MEDIA_BUTTON: Dp = 40.dp
private val ARTWORK: Dp = 40.dp
private val QUICK_APP_ICON: Dp = 36.dp
private val ICON: Dp = 24.dp
private val ICON_SMALL: Dp = 20.dp
private val MARK: Dp = 12.dp
private const val DIMMED = 0.45f
private const val GLOW_ALPHA = 0.12f
private const val GLOW_REACH = 0.7f
