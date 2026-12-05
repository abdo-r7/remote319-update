package com.noor.launcher.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.performance.StartKind
import com.noor.launcher.core.data.performance.StartupRecord
import com.noor.launcher.core.data.performance.StartupSummary
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.PerformanceSettings
import com.noor.launcher.core.model.RefreshRateMode
import com.noor.launcher.core.ui.NoorFormat

/**
 * Performance & battery: first what Android measured on this phone (NOOR's own starts), then the
 * refresh rate and motion, then what NOOR does not do. Nothing here is a number NOOR made up.
 */
@Composable
internal fun PerformancePage(
    settings: NoorSettings,
    startups: StartupSummary?,
    update: ((NoorSettings) -> NoorSettings) -> Unit,
) = SettingsList {
    val pf = settings.performance
    fun set(block: (PerformanceSettings) -> PerformanceSettings) = update { it.copy(performance = block(it.performance)) }
    // Read in a few milliseconds when the page opens; nothing shows until then, so nothing flickers.
    if (startups != null) {
        item { SectionHeader(stringResource(R.string.performance_measured)) }
        item { MeasuredStarts(startups, settings.appearance.numerals) }
        item { Caption(stringResource(R.string.performance_measured_note)) }
    }
    item { SectionHeader(stringResource(R.string.performance_refresh)) }
    item {
        GlassGroup {
            RefreshRateMode.entries.forEachIndexed { i, mode ->
                if (i > 0) GroupDivider()
                ChoiceRow(stringResource(mode.labelRes()), pf.refreshRateMode == mode, { set { it.copy(refreshRateMode = mode) } }, subtitle = stringResource(mode.subtitleRes()))
            }
        }
    }
    item { SectionHeader(stringResource(R.string.performance_motion)) }
    item {
        GlassGroup {
            ToggleRow(stringResource(R.string.performance_reduce_motion), pf.reduceMotion, { v -> set { it.copy(reduceMotion = v) } }, subtitle = stringResource(R.string.performance_reduce_motion_sub))
        }
    }
    item { Caption(stringResource(R.string.performance_note)) }
}

/** The latest start of each kind, or why there is none yet. */
@Composable
private fun MeasuredStarts(summary: StartupSummary, numerals: NumeralStyle) = GlassGroup {
    when {
        !summary.supported -> MessageRow(stringResource(R.string.performance_measured_unsupported))
        !summary.measured -> MessageRow(stringResource(R.string.performance_measured_none))
        else -> {
            val rows = listOfNotNull(summary.cold, summary.warm, summary.hot)
            rows.forEachIndexed { i, record ->
                if (i > 0) GroupDivider()
                StartRow(record, numerals)
            }
        }
    }
}

@Composable
private fun StartRow(record: StartupRecord, numerals: NumeralStyle) {
    val (title, explanation) = when (record.kind) {
        StartKind.COLD -> R.string.performance_start_cold to R.string.performance_start_cold_sub
        StartKind.WARM -> R.string.performance_start_warm to R.string.performance_start_warm_sub
        StartKind.HOT -> R.string.performance_start_hot to R.string.performance_start_hot_sub
    }
    val firstFrame = stringResource(R.string.performance_millis, NoorFormat.number(record.firstFrameMillis, numerals))
    val complete = record.fullyDrawnMillis?.let { stringResource(R.string.performance_fully_drawn, NoorFormat.number(it, numerals)) }
    // One stop for TalkBack: what kind of start, when it happens, and its times.
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = NoorSpacing.md)) {
            Text(stringResource(title), style = Noor.type.body, color = Noor.colors.textPrimary)
            Text(stringResource(explanation), style = Noor.type.caption, color = Noor.colors.textSecondary)
            if (complete != null) Text(complete, style = Noor.type.caption, color = Noor.colors.accentGlow)
        }
        Text(firstFrame, style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
    }
}

@Composable
private fun MessageRow(text: String) {
    Text(
        text,
        style = Noor.type.bodySmall,
        color = Noor.colors.textSecondary,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.lg),
    )
}

@Composable
private fun Caption(text: String) {
    Text(
        text, style = Noor.type.caption, color = Noor.colors.textTertiary,
        modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
    )
}

private fun RefreshRateMode.labelRes() = when (this) {
    RefreshRateMode.SYSTEM -> R.string.refresh_system
    RefreshRateMode.SMOOTH -> R.string.refresh_smooth
    RefreshRateMode.BATTERY -> R.string.refresh_battery
}

private fun RefreshRateMode.subtitleRes() = when (this) {
    RefreshRateMode.SYSTEM -> R.string.refresh_system_sub
    RefreshRateMode.SMOOTH -> R.string.refresh_smooth_sub
    RefreshRateMode.BATTERY -> R.string.refresh_battery_sub
}
