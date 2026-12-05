package com.noor.launcher.feature.privacy.unlock

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.feature.privacy.R

private val KEY = 76.dp
private val DOT = 13.dp

/** One dot per digit, filled as they are typed. Shakes when [shakes] changes, as a wrong PIN does on iOS. */
@Composable
fun PinDots(length: Int, filled: Int, shakes: Int, modifier: Modifier = Modifier) {
    val offset = remember { Animatable(0f) }
    val motion = Noor.motion
    LaunchedEffect(shakes) {
        if (shakes == 0) return@LaunchedEffect
        for (x in listOf(-16f, 14f, -10f, 7f, -3f, 0f)) offset.animateTo(x, motion.quick())
    }
    val numerals = LocalAppearance.current.numerals
    val spoken = stringResource(R.string.unlock_dots, Numerals.format(filled.toString(), numerals), Numerals.format(length.toString(), numerals))
    Row(
        modifier
            .offset { IntOffset(offset.value.dp.roundToPx(), 0) }
            .semantics {
                contentDescription = spoken
                liveRegion = LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xl),
    ) {
        repeat(length) { i ->
            val on = i < filled
            Box(
                Modifier
                    .size(DOT)
                    .clip(NoorShapes.pill)
                    .then(if (on) Modifier.background(Noor.colors.textPrimary) else Modifier.border(1.5.dp, Noor.colors.textPrimary, NoorShapes.pill)),
            )
        }
    }
}

/**
 * The PIN keys, laid out as on every phone keypad (1 2 3 left to right, in Arabic too). [extra] is
 * the key left of 0, a fingerprint when it can be used; the key right of 0 deletes a digit.
 */
@Composable
fun PinKeypad(
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    canDelete: Boolean,
    enabled: Boolean = true,
    onFingerprint: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val numerals = LocalAppearance.current.numerals
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(NoorSpacing.lg)) {
            for (row in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))) {
                Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xxl)) {
                    row.forEach { d -> DigitKey(Numerals.format(d.toString(), numerals), enabled) { haptics.performHapticFeedback(HapticFeedbackType.VirtualKey); onDigit(d) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xxl)) {
                if (onFingerprint != null) {
                    IconKey(NoorIcons.Fingerprint, stringResource(R.string.unlock_fingerprint), onClick = onFingerprint)
                } else {
                    Box(Modifier.size(KEY))
                }
                DigitKey(Numerals.format("0", numerals), enabled) { haptics.performHapticFeedback(HapticFeedbackType.VirtualKey); onDigit(0) }
                if (canDelete) {
                    IconKey(NoorIcons.Backspace, stringResource(R.string.unlock_delete), plain = true) { onDelete() }
                } else {
                    Box(Modifier.size(KEY))
                }
            }
        }
    }
}

@Composable
private fun DigitKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    // Announced as "digit N", read out in the numerals the owner chose.
    val spoken = stringResource(R.string.unlock_digit, label)
    Box(
        Modifier
            .size(KEY)
            .clip(NoorShapes.pill)
            .background(Noor.colors.glassStrong)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Noor.type.display, color = if (enabled) Noor.colors.textPrimary else Noor.colors.textTertiary)
    }
}

@Composable
private fun IconKey(icon: ImageVector, label: String, plain: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(KEY)
            .clip(NoorShapes.pill)
            .then(if (plain) Modifier else Modifier.background(Noor.colors.glass))
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Noor.colors.textPrimary, modifier = Modifier.size(NoorSizes.icon + 6.dp))
    }
}
