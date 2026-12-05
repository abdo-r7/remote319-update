package com.noor.launcher.feature.controlcenter

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.LocalHapticsEnabled
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * A tall glass slider, filled from the bottom. The finger moves the level from where it is (it
 * does not jump to where the finger lands), as on Apple's Control Center. While the finger is down
 * the slider shows the finger's level, then waits briefly for Android to report the level it set,
 * so it never flickers back. A slider NOOR may not move ([enabled] false) calls [onLocked] when
 * touched instead.
 */
@Composable
internal fun VerticalSlider(
    fraction: Float,
    icon: ImageVector,
    label: String,
    note: String?,
    enabled: Boolean,
    onChange: (Float) -> Boolean,
    onLocked: () -> Unit,
    valueText: @Composable (Float) -> String,
    modifier: Modifier = Modifier,
) {
    val colors = Noor.colors
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    var held by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val shown = (held ?: fraction).coerceIn(0f, 1f)
    val change by rememberUpdatedState(onChange)
    val locked by rememberUpdatedState(onLocked)
    val current by rememberUpdatedState(shown)
    // After the finger lifts (or TalkBack sets a level): show Android's level once it has caught
    // up, or after a moment.
    LaunchedEffect(dragging, fraction, held) {
        val wanted = held ?: return@LaunchedEffect
        if (dragging) return@LaunchedEffect
        if (abs(fraction - wanted) > SETTLED) delay(SETTLE_MS)
        held = null
    }
    val stateText = valueText(shown)
    Box(
        modifier
            .alpha(if (enabled) 1f else LOCKED_ALPHA)
            .glass(colors, NoorShapes.large)
            // A tap is the slider's own: it neither closes the panel nor moves the level. On a
            // locked slider it explains why and opens Android's page.
            .pointerInput(enabled) { detectTapGestures { if (!enabled) locked() } }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = {
                        held = current
                        dragging = true
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { pointer, amount ->
                    pointer.consume()
                    val before = held ?: current
                    val next = (before - amount / size.height).coerceIn(0f, 1f)
                    held = next
                    if (!change(next)) {
                        dragging = false
                        held = null
                        locked()
                    } else if (haptics && next != before && (next == 0f || next == 1f)) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = listOfNotNull(stateText, note).joinToString(" · ")
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        val next = target.coerceIn(0f, 1f)
                        held = next
                        change(next)
                    }
                }
            },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(shown)
                .clip(NoorShapes.large)
                .background(Brush.verticalGradient(listOf(colors.accentGlow, colors.accent))),
        )
        if (note != null) {
            Text(
                note,
                style = Noor.type.caption,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = NoorSpacing.sm),
            )
        }
        Icon(
            if (enabled) icon else NoorIcons.Lock,
            contentDescription = null,
            tint = if (shown > ICON_COVERED) colors.onAccent else colors.textPrimary,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = NoorSpacing.lg).size(26.dp),
        )
    }
}

/** How close Android's level must come to the finger's to count as caught up. */
private const val SETTLED = 0.03f
private const val SETTLE_MS = 600L
private const val LOCKED_ALPHA = 0.6f

/** Above this the fill reaches the icon, which turns light to stay visible on it. */
private const val ICON_COVERED = 0.16f
