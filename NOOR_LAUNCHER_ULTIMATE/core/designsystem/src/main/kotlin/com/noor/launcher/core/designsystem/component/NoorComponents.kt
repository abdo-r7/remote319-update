package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing

/** Large page title with an optional back button (mirrors automatically in RTL). */
@Composable
fun NoorTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "",
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            NoorIconButton(NoorIcons.Back, backLabel, onClick = onBack)
        } else {
            Spacer(Modifier.width(NoorSpacing.md))
        }
        Text(
            title,
            style = Noor.type.headline,
            color = Noor.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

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

/** A group of rows on one glass card, like grouped settings on iOS. */
@Composable
fun GlassGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large),
        content = content,
    )
}

@Composable
private fun RowIcon(icon: ImageVector?, tint: Color) {
    if (icon == null) return
    Box(
        Modifier.size(34.dp).clip(NoorShapes.small).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
    }
    Spacer(Modifier.width(NoorSpacing.md))
}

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
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, if (enabled) iconTint else Noor.colors.textTertiary)
        RowTexts(title, subtitle, Modifier.weight(1f), enabled)
        // A long subtitle must not run into the switch.
        Spacer(Modifier.width(NoorSpacing.md))
        NoorSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * NOOR's switch, for a toggle that is not a whole row (on a card). Pass a null
 * [onCheckedChange] when the row around it does the toggling, as [ToggleRow] does. A switch that
 * toggles by itself says what it switches through [label], as TalkBack reads it.
 */
@Composable
fun NoorSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = if (label == null) modifier else modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Noor.colors.onAccent,
            checkedTrackColor = Noor.colors.accent,
            uncheckedThumbColor = Noor.colors.textSecondary,
            uncheckedTrackColor = Noor.colors.glassStrong,
            // The outline shows where the switch is when it is off (white-on-white in the
            // light theme otherwise). textTertiary meets 4.5:1 on glass, above the 3:1 needed.
            uncheckedBorderColor = Noor.colors.textTertiary,
        ),
    )
}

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

@Composable
fun GroupDivider() {
    Box(
        Modifier
            .padding(start = NoorSpacing.lg)
            .fillMaxWidth()
            .heightIn(min = 1.dp, max = 1.dp)
            .background(Noor.colors.divider),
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
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(NoorShapes.pill)
            .background(container)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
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
    Row(
        modifier
            .heightIn(min = 48.dp)
            .glass(Noor.colors, NoorShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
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
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(NoorShapes.pill)
            .background(if (enabled) Noor.colors.danger else Noor.colors.glassStrong)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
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
