package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing

@Composable
fun NoorIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = Noor.colors.textPrimary,
    glass: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(NoorSizes.touchTarget)
            .clip(NoorShapes.pill)
            .then(if (glass) Modifier.glass(Noor.colors, NoorShapes.pill) else Modifier)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(NoorSizes.icon))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Noor.type.label,
        color = Noor.colors.textSecondary,
        modifier = modifier
            .padding(start = NoorSpacing.screen, end = NoorSpacing.screen, top = NoorSpacing.xl, bottom = NoorSpacing.sm)
            .semantics { heading() },
    )
}

/** Whether a group's rows lead with an icon: its dividers then start where the text does. */
@Stable
internal class GroupRows {
    var leadWithIcons by mutableStateOf(false)
}

internal val LocalGroupRows = staticCompositionLocalOf<GroupRows?> { null }

/** A group of rows on one glass card, like grouped settings on iOS. */
@Composable
fun GlassGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val rows = remember { GroupRows() }
    Column(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large),
    ) {
        CompositionLocalProvider(LocalGroupRows provides rows) { content() }
    }
}

/**
 * The icon a row leads with: the glyph on a soft chip of its own colour, as in iOS settings. Rows of
 * a [GlassGroup] that lead with one have their dividers start at the text, past the icons.
 */
@Composable
fun RowIcon(icon: ImageVector?, tint: Color) {
    if (icon == null) return
    val rows = LocalGroupRows.current
    if (rows != null) SideEffect { rows.leadWithIcons = true }
    Box(
        Modifier.size(RowIconSize).clip(NoorShapes.small).background(tint.copy(alpha = ROW_ICON_CHIP_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
    }
    Spacer(Modifier.width(NoorSpacing.md))
}

private val RowIconSize = 34.dp

/** The icon chip's colour strength (ContrastTest measures icons on it). */
const val ROW_ICON_CHIP_ALPHA = 0.16f

@Composable
private fun RowTexts(title: String, subtitle: String?, modifier: Modifier, enabled: Boolean = true) {
    // A disabled row reads as disabled: both lines drop to the third text level, which still
    // meets 4.5:1, so the explanation in the subtitle stays readable.
    val titleColor = if (enabled) Noor.colors.textPrimary else Noor.colors.textTertiary
    val subtitleColor = if (enabled) Noor.colors.textSecondary else Noor.colors.textTertiary
    Column(modifier) {
        Text(title, style = Noor.type.body, color = titleColor)
        if (!subtitle.isNullOrEmpty()) {
            Text(subtitle, style = Noor.type.bodySmall, color = subtitleColor)
        }
    }
}

/** Navigational row: title, optional value, chevron. */
@Composable
fun NavigationRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Noor.colors.accentGlow,
    value: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, iconTint)
        RowTexts(title, subtitle, Modifier.weight(1f))
        if (value != null) {
            Text(
                value, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp).padding(horizontal = NoorSpacing.sm),
            )
        } else {
            Spacer(Modifier.width(NoorSpacing.sm))
        }
        Icon(NoorIcons.Forward, contentDescription = null, tint = Noor.colors.textTertiary, modifier = Modifier.size(NoorSizes.iconSmall))
    }
}

/**
 * A row that acts where it is, such as checking a key: its title in the accent and no chevron,
 * as a button in a grouped list on iOS. [value] reports the outcome at the end of the row.
 */
@Composable
fun ButtonRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    value: String? = null,
    valueColor: Color = Noor.colors.textSecondary,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, if (enabled) Noor.colors.accentGlow else Noor.colors.textTertiary)
        Text(
            title,
            style = Noor.type.body,
            color = if (enabled) Noor.colors.accentGlow else Noor.colors.textTertiary,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                value, style = Noor.type.bodySmall, color = valueColor, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp).padding(start = NoorSpacing.sm),
            )
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Noor.colors.accentGlow,
    enabled: Boolean = true,
) {
    // Pressing anywhere on the row stretches the switch's thumb, as on iOS.
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Switch,
            ) { on ->
                haptics.toggleTick(on)
                onCheckedChange(on)
            }
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, if (enabled) iconTint else Noor.colors.textTertiary)
        RowTexts(title, subtitle, Modifier.weight(1f), enabled)
        // A long subtitle must not run into the switch.
        Spacer(Modifier.width(NoorSpacing.md))
        NoorSwitch(checked = checked, onCheckedChange = null, enabled = enabled, interactionSource = interaction)
    }
}

/**
 * NOOR's switch, drawn as on iOS: a pill track, accent when on, and a round thumb that slides across
 * on a spring and stretches while pressed. For a toggle that is not a whole row (on a card); pass a
 * null [onCheckedChange] when the row around it does the toggling, as [ToggleRow] does, with the
 * row's [interactionSource] so a press on the row stretches the thumb. A switch that toggles by
 * itself says what it switches through [label], as TalkBack reads it.
 */
@Composable
fun NoorSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = Noor.colors
    val motion = Noor.motion
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position by animateFloatAsState(if (checked) 1f else 0f, motion.responsive(), label = "switch-thumb")
    val stretch by animateFloatAsState(if (pressed && enabled) 1f else 0f, motion.quick(), label = "switch-press")
    val track by animateColorAsState(if (checked) colors.accent else colors.switchTrackOff, motion.standard(), label = "switch-track")
    val toggle = if (onCheckedChange == null) {
        Modifier
    } else {
        // The toggle is outside the minimum size, so TalkBack's box and the touch target are 48 dp.
        Modifier
            .toggleable(value = checked, interactionSource = interaction, indication = null, enabled = enabled, role = Role.Switch) { on ->
                haptics.toggleTick(on)
                onCheckedChange(on)
            }
            .minimumInteractiveComponentSize()
    }
    Box(
        modifier
            .then(toggle)
            .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label }),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(SwitchWidth, SwitchHeight).graphicsLayer { alpha = if (enabled) 1f else SWITCH_DISABLED_ALPHA }) {
            val inset = SwitchThumbInset.toPx()
            val thumbHeight = size.height - 2 * inset
            val thumbWidth = thumbHeight + stretch * SwitchThumbStretch.toPx()
            val along = if (rtl) 1f - position else position
            val thumb = Offset(inset + along * (size.width - 2 * inset - thumbWidth), inset)
            val thumbSize = Size(thumbWidth, thumbHeight)
            val round = CornerRadius(thumbHeight / 2)
            drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
            // A soft shadow under the thumb, then the thumb, then its rim while off.
            drawRoundRect(colors.scrim, thumb + Offset(0f, SwitchShadowDrop.toPx()), thumbSize, round, alpha = SWITCH_SHADOW_ALPHA)
            drawRoundRect(colors.onAccent, thumb, thumbSize, round)
            val rim = 1f - position
            if (rim > 0f) drawRoundRect(colors.switchThumbRim, thumb, thumbSize, round, style = Stroke(SwitchRimWidth.toPx()), alpha = rim)
        }
    }
}

private val SwitchWidth = 51.dp
private val SwitchHeight = 31.dp
private val SwitchThumbInset = 2.dp
private val SwitchThumbStretch = 6.dp
private val SwitchShadowDrop = 1.dp
private val SwitchRimWidth = 1.dp
private const val SWITCH_SHADOW_ALPHA = 0.35f
private const val SWITCH_DISABLED_ALPHA = 0.45f

/** A light tick as a switch turns on or off; nothing when the user has turned haptics off. */
private fun HapticFeedback.toggleTick(on: Boolean) =
    performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

/** One option of a single-choice list. */
@Composable
fun ChoiceRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowTexts(title, subtitle, Modifier.weight(1f))
        if (selected) {
            Spacer(Modifier.width(NoorSpacing.sm))
            Icon(NoorIcons.Check, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.icon))
        }
    }
}

/**
 * The hairline between two rows of a [GlassGroup]. Where the group's rows lead with an icon it starts
 * at their text, past the icons, as on iOS; otherwise at the rows' edge padding.
 */
@Composable
fun GroupDivider() {
    val rows = LocalGroupRows.current
    val color = Noor.colors.divider
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                val inset = (if (rows?.leadWithIcons == true) NoorSpacing.lg + RowIconSize + NoorSpacing.md else NoorSpacing.lg).toPx()
                val start = if (layoutDirection == LayoutDirection.Rtl) 0f else inset
                drawRect(color, topLeft = Offset(start, 0f), size = Size(size.width - inset, size.height))
            },
    )
}

@Composable
fun NoorPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val container by animateColorAsState(if (enabled) Noor.colors.accent else Noor.colors.glassStrong, Noor.motion.quick(), label = "btn")
    // Disabled: the label stays readable on the empty glass pill instead of vanishing into it.
    val content = if (enabled) Noor.colors.onAccent else Noor.colors.textTertiary
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .heightIn(min = 52.dp)
            .clip(NoorShapes.pill)
            .background(container)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.xxl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
            Spacer(Modifier.width(NoorSpacing.sm))
        }
        Text(text, style = Noor.type.titleSmall, color = content)
    }
}

@Composable
fun NoorSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color = Noor.colors.textPrimary,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .heightIn(min = 48.dp)
            .glass(Noor.colors, NoorShapes.pill)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(NoorSizes.iconSmall))
            Spacer(Modifier.width(NoorSpacing.sm))
        }
        Text(text, style = Noor.type.body, color = contentColor)
    }
}

/** A button that removes or replaces something: red, so it is never taken for the safe choice. */
@Composable
fun NoorDangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .heightIn(min = 48.dp)
            .clip(NoorShapes.pill)
            .background(if (enabled) Noor.colors.danger else Noor.colors.glassStrong)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Noor.type.titleSmall, color = if (enabled) Noor.colors.onDanger else Noor.colors.textTertiary)
    }
}

/** Other pages' dots: 3:1 against the sky and the skyline behind them (ContrastTest). */
internal const val PAGE_DOT_IDLE_ALPHA = 0.5f

/** Dots under the home pages; the current page grows into a pill. */
@Composable
fun PageIndicator(pageCount: Int, currentPage: Int, modifier: Modifier = Modifier) {
    if (pageCount <= 1) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(if (selected) 18.dp else 6.dp, Noor.motion.standard(), label = "dot")
            Box(
                Modifier
                    .size(width = width, height = 6.dp)
                    .clip(NoorShapes.pill)
                    .background(if (selected) Noor.colors.textPrimary else Noor.colors.textPrimary.copy(alpha = PAGE_DOT_IDLE_ALPHA)),
            )
        }
    }
}

/** Calm, honest empty state: says what is missing and offers the one action that fixes it. */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = NoorIcons.EightPointStar,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.padding(PaddingValues(NoorSpacing.xxl)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        Icon(icon, contentDescription = null, tint = Noor.colors.islamic, modifier = Modifier.size(40.dp))
        // Centred like the column, with balanced lines: a wrapped message would otherwise hang to
        // the start edge, or leave one word alone on its last line.
        Text(title, style = Noor.type.titleSmall.copy(lineBreak = LineBreak.Heading), color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = Noor.type.bodySmall.copy(lineBreak = LineBreak.Heading), color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
        action?.invoke()
    }
}
