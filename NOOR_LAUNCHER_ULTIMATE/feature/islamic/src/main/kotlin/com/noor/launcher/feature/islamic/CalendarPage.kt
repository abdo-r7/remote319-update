package com.noor.launcher.feature.islamic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.HijriNames
import com.noor.launcher.core.islamic.calendar.CalendarDay
import com.noor.launcher.core.islamic.calendar.HijriMonth
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.isArabicUi
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun CalendarPage(
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
    viewModel: IslamicViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    IslamicPageScaffold(stringResource(R.string.calendar_title), onBack) {
        val s = settings ?: return@IslamicPageScaffold LoadingBlock()
        val locale = currentLocale()
        val today = remember(s.prayer) { viewModel.hijriToday(s.prayer) }
        var year by rememberSaveable { mutableIntStateOf(today.year) }
        var month by rememberSaveable { mutableIntStateOf(today.month) }
        val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
        val shown = remember(year, month, s.prayer, firstDay) { viewModel.month(year, month, s.prayer, firstDay) }
        val years = IslamicViewModel.calendarYears
        IslamicList {
            item {
                MonthHeader(
                    month = shown,
                    canGoBack = !(year == years.first && month == 1),
                    canGoForward = !(year == years.last && month == 12),
                    onPrevious = { shown.previous().let { (y, m) -> year = y; month = m } },
                    onNext = { shown.next().let { (y, m) -> year = y; month = m } },
                )
            }
            item { MonthGrid(shown, firstDay) }
            if (year != today.year || month != today.month) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        NavigationChip(stringResource(R.string.calendar_today)) {
                            year = today.year
                            month = today.month
                        }
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.calendar_events)) }
            item { EventsList(shown) }
            item {
                Text(
                    stringResource(R.string.calendar_note),
                    style = Noor.type.caption,
                    color = Noor.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
                )
            }
            item {
                GlassGroup {
                    NavigationRow(
                        stringResource(R.string.calendar_adjust),
                        icon = NoorIcons.Tune,
                        iconTint = Noor.colors.islamic,
                        onClick = { onOpenSettings(IslamicSettingsLinks.PRAYER) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(month: HijriMonth, canGoBack: Boolean, canGoForward: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    val arabic = isArabicUi()
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val name = if (arabic) HijriNames.monthArabic(month.month) else HijriNames.monthEnglish(month.month)
    val title = "$name ${NoorFormat.number(month.year.toLong(), numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}"
    val first = month.days.first().gregorian
    val last = month.days.last().gregorian
    val pattern = DateTimeFormatter.ofPattern("MMMM y", locale)
    val span = if (first.month == last.month) {
        first.format(pattern)
    } else {
        "${first.format(DateTimeFormatter.ofPattern(if (first.year == last.year) "MMMM" else "MMMM y", locale))} – ${last.format(pattern)}"
    }
    Row(
        Modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoorIconButton(
            NoorIcons.Back,
            stringResource(R.string.calendar_previous),
            tint = if (canGoBack) Noor.colors.textPrimary else Noor.colors.textTertiary,
            glass = true,
        ) { if (canGoBack) onPrevious() }
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = Noor.type.title, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(Numerals.format(span, numerals), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        NoorIconButton(
            NoorIcons.Forward,
            stringResource(R.string.calendar_next),
            tint = if (canGoForward) Noor.colors.textPrimary else Noor.colors.textTertiary,
            glass = true,
        ) { if (canGoForward) onNext() }
    }
}

@Composable
private fun MonthGrid(month: HijriMonth, firstDay: DayOfWeek) {
    val locale = currentLocale()
    val arabic = isArabicUi()
    val numerals = LocalAppearance.current.numerals
    val weekdays = remember(firstDay, locale) { (0 until 7).map { firstDay.plus(it.toLong()) } }
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.extraLarge)
            .padding(NoorSpacing.sm),
    ) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            weekdays.forEach { day ->
                Text(
                    // Arabic short names are the full names; the narrow ones (س، ح…) fit a column.
                    day.getDisplayName(if (arabic) TextStyle.NARROW_STANDALONE else TextStyle.SHORT_STANDALONE, locale),
                    style = Noor.type.caption,
                    color = Noor.colors.textTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(vertical = NoorSpacing.xs),
                )
            }
        }
        month.weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f).height(56.dp), contentAlignment = Alignment.Center) {
                        if (cell != null) DayCell(cell, arabic, numerals, locale)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: CalendarDay, arabic: Boolean, numerals: NumeralStyle, locale: Locale) {
    val event = day.events.firstOrNull()
    val hijriText = NoorFormat.hijri(day.hijri, arabic, numerals)
    val gregorianText = NoorFormat.gregorian(day.gregorian, locale, numerals)
    val description = stringResource(R.string.calendar_day_description, hijriText, gregorianText) +
        (event?.let { ". " + if (arabic) it.arabicName else it.englishName } ?: "")
    Column(
        Modifier
            .size(48.dp)
            .clip(NoorShapes.pill)
            .then(if (day.isToday) Modifier.background(Noor.colors.accent) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            NoorFormat.number(day.hijri.day.toLong(), numerals),
            style = Noor.type.titleSmall,
            color = if (day.isToday) Noor.colors.onAccent else Noor.colors.textPrimary,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                NoorFormat.number(day.gregorian.dayOfMonth.toLong(), numerals),
                style = Noor.type.caption,
                color = if (day.isToday) Noor.colors.onAccent else Noor.colors.textTertiary,
            )
            if (event != null) {
                Spacer(Modifier.width(2.dp))
                Box(Modifier.size(5.dp).clip(NoorShapes.pill).background(if (day.isToday) Noor.colors.onAccent else Noor.colors.islamic))
            }
        }
    }
}

@Composable
private fun EventsList(month: HijriMonth) {
    val arabic = isArabicUi()
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val events = month.events
    if (events.isEmpty()) {
        Text(
            stringResource(R.string.calendar_no_events),
            style = Noor.type.bodySmall,
            color = Noor.colors.textSecondary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl),
        )
        return
    }
    GlassGroup {
        events.forEachIndexed { i, day ->
            if (i > 0) GroupDivider()
            day.events.forEach { event ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(NoorShapes.pill).background(Noor.colors.islamic))
                    Spacer(Modifier.width(NoorSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(if (arabic) event.arabicName else event.englishName, style = Noor.type.body, color = Noor.colors.textPrimary)
                        Text(
                            "${NoorFormat.hijri(day.hijri, arabic, numerals)} · ${NoorFormat.weekday(day.gregorian, locale)} ${NoorFormat.gregorian(day.gregorian, locale, numerals)}",
                            style = Noor.type.caption,
                            color = Noor.colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationChip(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = Noor.type.label,
        color = Noor.colors.accentGlow,
        modifier = Modifier
            .padding(top = NoorSpacing.sm)
            .clip(NoorShapes.pill)
            .glass(Noor.colors, NoorShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
    )
}
