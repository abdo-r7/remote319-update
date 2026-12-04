package com.noor.launcher.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.wallpaper.onWallpaper
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.model.IconShape

/** Provided once at the root of each NOOR window. */
val LocalIconRepository = staticCompositionLocalOf<IconRepository> { error("IconRepository not provided") }

/** The user's appearance settings (icon shape, numerals, clock, labels). */
val LocalAppearance = staticCompositionLocalOf { AppearanceSettings() }

/** Whether haptic feedback is enabled in NOOR's gesture settings. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

/**
 * An app icon, rendered and masked off the main thread by [IconRepository]. A soft glass
 * placeholder holds the space while the bitmap loads, so the grid never jumps.
 */
@Composable
fun AppIcon(appKey: AppKey, size: Dp, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val repository = LocalIconRepository.current
    val shape: IconShape = LocalAppearance.current.iconShape
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState(repository.peek(appKey, px, shape)?.asImageBitmap(), appKey, px, shape) {
        if (value == null) value = repository.load(appKey, px, shape)?.asImageBitmap()
    }
    Box(modifier.size(size)) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription, Modifier.fillMaxSize(), filterQuality = FilterQuality.Medium)
        } else {
            Box(Modifier.fillMaxSize().padding(size * 0.06f).clip(NoorShapes.medium).background(Noor.colors.glass))
        }
    }
}

/**
 * A shortcut's own icon, in a circle. Until it loads, or when the app gave none, the app's icon
 * stands in for it.
 */
@Composable
fun ShortcutIcon(shortcut: AppShortcut, size: Dp, modifier: Modifier = Modifier, fallback: AppKey? = shortcut.appKey) {
    val repository = LocalIconRepository.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState(repository.peekShortcut(shortcut, px)?.asImageBitmap(), shortcut.key, px) {
        if (value == null) value = repository.loadShortcut(shortcut, px)?.asImageBitmap()
    }
    val image = bitmap
    when {
        image != null -> Image(image, null, modifier.size(size), filterQuality = FilterQuality.Medium)
        fallback != null -> AppIcon(fallback, size, modifier)
        else -> Box(modifier.size(size).clip(NoorShapes.pill).background(Noor.colors.glass))
    }
}

/**
 * Icon with an optional label; tap launches, long-press opens the item menu. With
 * [detectLongPress] false the caller's own gesture handles touch long-presses (to lift the icon
 * for dragging); accessibility services still get [onLongClick] as the long-click action.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    appKey: AppKey,
    label: String,
    iconSize: Dp,
    onClick: (bounds: androidx.compose.ui.geometry.Rect?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    badge: Boolean = false,
    longClickLabel: String? = null,
    detectLongPress: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val bounds = androidx.compose.runtime.remember { BoundsHolder() }
    Column(
        modifier
            .onGloballyPositioned { bounds.rect = it.boundsInWindow() }
            .clip(NoorShapes.medium)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = label,
                onLongClickLabel = longClickLabel.takeIf { detectLongPress },
                onLongClick = if (detectLongPress) {
                    {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else {
                    null
                },
                onClick = { onClick(bounds.rect) },
            )
            .then(
                if (detectLongPress) {
                    Modifier
                } else {
                    Modifier.semantics { onLongClick(label = longClickLabel) { onLongClick(); true } }
                },
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            AppIcon(appKey, iconSize, contentDescription = if (showLabel) null else label)
            if (badge) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .clip(NoorShapes.pill)
                        .background(Noor.colors.accentGlow),
                )
            }
        }
        if (showLabel) {
            Text(
                label,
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
