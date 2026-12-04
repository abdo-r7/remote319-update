package com.noor.launcher.feature.islamic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.MethodRecommender
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock
import java.time.DayOfWeek
import java.time.LocalDate

private val dayRange = -30..365

@Composable
fun PrayersPage(
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
    viewModel: IslamicViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val prayer by viewModel.prayer.collectAsStateWithLifecycle()
    var offset by rememberSaveable { mutableIntStateOf(0) }
    IslamicPageScaffold(stringResource(R.string.tool_prayers), onBack) {
        val s = settings
        when {
            s == null -> LoadingBlock()
            s.prayer.location == null -> EmptyState(
                title = stringResource(R.string.hub_location_title),
                message = stringResource(R.string.hub_location_message),
                icon = NoorIcons.Location,
                modifier = Modifier.fillMaxWidth(),
                action = {
                    NoorPrimaryButton(stringResource(R.string.hub_set_location), { onOpenSettings(IslamicSettingsLinks.LOCATION) }, icon = NoorIcons.Location)
                },
            )
            else -> {
                val today = viewModel.today(s.prayer)
                val date = today.plusDays(offset.toLong())
                val day = remember(date, s.prayer) { viewModel.day(date, s.prayer) }
                val hijri = remember(date, s.prayer.hijriAdjustmentDays) { viewModel.hijriOf(date, s.prayer) }
                IslamicList {
                    item {
                        DaySwitcher(
                            offset = offset,
                            date = date,
                            hijriText = NoorFormat.hijri(hijri, isArabicUi(), LocalAppearance.current.numerals) + " " + stringResource(UiR.string.noor_hijri_suffix),
                            onPrevious = { offset = (offset - 1).coerceIn(dayRange) },
                            onNext = { offset = (offset + 1).coerceIn(dayRange) },
                            onToday = { offset = 0 },
                        )
                    }
                    item {
                        if (day == null) {
                            Text(
                                stringResource(R.string.hub_unavailable),
                                style = Noor.type.body,
                                color = Noor.colors.textSecondary,
                                modifier = Modifier.padding(NoorSpacing.xl),
                            )
                        } else {
                            Timetable(day, prayer as? PrayerState.Ready, s, onAlert = viewModel::setPrayerAlert)
                        }
                    }
                    item { SectionHeader(stringResource(R.string.islamic_settings)) }
                    item {
                        GlassGroup {
                            val alerts = s.prayer.alerts
                            NavigationRow(
                                title = stringResource(R.string.prayers_alerts),
                                icon = if (alerts.masterEnabled) NoorIcons.Bell else NoorIcons.BellOff,
                                iconTint = Noor.colors.islamic,
                                value = stringResource(if (alerts.masterEnabled) R.string.prayers_alerts_on else R.string.prayers_alerts_off),
                                onClick = { onOpenSettings(IslamicSettingsLinks.ALERTS) },
                            )
                            GroupDivider()
                            val method = s.prayer.method ?: MethodRecommender.recommend(s.prayer.location?.zoneId ?: "")
                            NavigationRow(
                                title = stringResource(R.string.prayers_settings),
                                subtitle = if (isArabicUi()) method.arabicLabel else method.englishLabel,
                                icon = NoorIcons.Tune,
                                iconTint = Noor.colors.islamic,
                                onClick = { onOpenSettings(IslamicSettingsLinks.PRAYER) },
                            )
                        }
                    }
                    item {
                        s.prayer.location?.let { location ->
                            Row(
                                Modifier.fillMaxWidth().padding(top = NoorSpacing.lg),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(NoorIcons.Location, null, tint = Noor.colors.textTertiary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(NoorSpacing.xs))
                                Text(location.displayName(), style = Noor.type.caption, color = Noor.colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySwitcher(
    offset: Int,
    date: LocalDate,
    hijriText: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val locale = currentLocale()
    val numerals = LocalAppearance.current.numerals
    val title = when (offset) {
        0 -> stringResource(R.string.prayers_today)
        1 -> stringResource(R.string.prayers_tomorrow)
        -1 -> stringResource(R.string.prayers_yesterday)
        else -> NoorFormat.weekday(date, locale)
    }
    Column(Modifier.padding(top = NoorSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large).padding(NoorSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoorIconButton(NoorIcons.Back, stringResource(R.string.prayers_previous_day), onClick = onPrevious)
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
                Text(
                    if (offset in -1..1) NoorFormat.weekday(date, locale) + " · " + NoorFormat.gregorian(date, locale, numerals) else NoorFormat.gregorian(date, locale, numerals),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(hijriText, style = Noor.type.bodySmall, color = Noor.colors.islamic, textAlign = TextAlign.Center)
            }
            NoorIconButton(NoorIcons.Forward, stringResource(R.string.prayers_next_day), onClick = onNext)
        }
        if (offset != 0) {
            Text(
                stringResource(R.string.prayers_back_to_today),
                style = Noor.type.label,
                color = Noor.colors.accentGlow,
                modifier = Modifier
                    .padding(top = NoorSpacing.sm)
                    .clip(NoorShapes.pill)
                    .clickable(role = Role.Button, onClick = onToday)
                    .heightIn(min = NoorSizes.touchTarget)
                    .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
            )
        }
    }
}

@Composable
private fun Timetable(day: PrayerDay, ready: PrayerState.Ready?, settings: NoorSettings, onAlert: (Prayer, Boolean) -> Unit) {
    val arabic = isArabicUi()
    val use24 = use24HourClock()
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val friday = day.date.dayOfWeek == DayOfWeek.FRIDAY
    val alerts = settings.prayer.alerts
    GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
        Prayer.entries.forEachIndexed { index, prayer ->
            val time = day[prayer] ?: return@forEachIndexed
            val isNext = ready != null && ready.next.prayer == prayer && ready.next.time.toLocalDate() == day.date
            val name = if (arabic) prayer.arabicNameOn(friday) else prayer.englishNameOn(friday)
            if (index > 0) GroupDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .then(if (isNext) Modifier.background(Noor.colors.accent.copy(alpha = 0.14f)) else Modifier)
                    .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        style = Noor.type.titleSmall,
                        color = if (prayer.isObligatoryPrayer) Noor.colors.textPrimary else Noor.colors.textSecondary,
                    )
                    if (isNext && ready != null) {
                        Text(remainingText(ready.next.minutesRemaining), style = Noor.type.caption, color = Noor.colors.accentGlow)
                    }
                }
                Text(NoorFormat.time(time, use24, numerals, locale), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
                if (prayer.isObligatoryPrayer && alerts.masterEnabled) {
                    val on = prayer in alerts.enabled
                    val label = stringResource(R.string.prayers_alert_for, name)
                    val state = stringResource(if (on) R.string.prayers_alerts_on else R.string.prayers_alerts_off)
                    Box(Modifier.semantics { stateDescription = state }) {
                        NoorIconButton(
                            if (on) NoorIcons.Bell else NoorIcons.BellOff,
                            label,
                            tint = if (on) Noor.colors.islamic else Noor.colors.textTertiary,
                        ) { onAlert(prayer, !on) }
                    }
                } else {
                    Spacer(Modifier.width(NoorSpacing.md))
                }
            }
        }
    }
}
