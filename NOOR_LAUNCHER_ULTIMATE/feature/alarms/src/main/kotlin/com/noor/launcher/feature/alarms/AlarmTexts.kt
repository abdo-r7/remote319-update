package com.noor.launcher.feature.alarms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.use24HourClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields

internal fun AlarmKind.nameRes(): Int = when (this) {
    AlarmKind.FAJR -> R.string.alarms_fajr
    AlarmKind.JUMUAH -> R.string.alarms_jumuah
    AlarmKind.WORK -> R.string.alarms_work
}

internal fun AlarmKind.taglineRes(): Int = when (this) {
    AlarmKind.FAJR -> R.string.alarms_fajr_tagline
    AlarmKind.JUMUAH -> R.string.alarms_jumuah_tagline
    AlarmKind.WORK -> R.string.alarms_work_tagline
}

internal fun AlarmKind.icon(): ImageVector = when (this) {
    AlarmKind.FAJR -> NoorIcons.Sunrise
    AlarmKind.JUMUAH -> NoorIcons.Mosque
    AlarmKind.WORK -> NoorIcons.Briefcase
}

internal fun AlarmChallenge.nameRes(): Int = when (this) {
    AlarmChallenge.NONE -> R.string.alarms_challenge_none
    AlarmChallenge.HOLD -> R.string.alarms_challenge_hold
    AlarmChallenge.MATH -> R.string.alarms_challenge_math
}

internal fun AlarmChallenge.hintRes(): Int = when (this) {
    AlarmChallenge.NONE -> R.string.alarms_challenge_none_hint
    AlarmChallenge.HOLD -> R.string.alarms_challenge_hold_hint
    AlarmChallenge.MATH -> R.string.alarms_challenge_math_hint
}

/** A number in the user's numerals. */
@Composable
@ReadOnlyComposable
internal fun number(value: Int): String = NoorFormat.number(value.toLong(), LocalAppearance.current.numerals)

/** "10 minutes", "an hour", "an hour and 30 minutes", with Arabic plural forms. */
@Composable
internal fun durationText(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    val h = pluralStringResource(R.plurals.alarms_hours, hours, number(hours))
    val m = pluralStringResource(R.plurals.alarms_minutes, rest, number(rest))
    return when {
        hours == 0 -> m
        rest == 0 -> h
        else -> stringResource(R.string.alarms_hours_and_minutes, h, m)
    }
}

@Composable
internal fun fajrOffsetText(minutes: Int): String = when {
    minutes == 0 -> stringResource(R.string.alarms_at_adhan)
    minutes < 0 -> stringResource(R.string.alarms_before_adhan, durationText(-minutes))
    else -> stringResource(R.string.alarms_after_adhan, durationText(minutes))
}

@Composable
internal fun jumuahBeforeText(minutes: Int): String = stringResource(R.string.alarms_before_jumuah, durationText(minutes))

/** The clock digits of [time] in [zone] ("4:10"), without the morning or evening mark. */
@Composable
internal fun clockText(time: ZonedDateTime, zone: ZoneId): String =
    NoorFormat.clock(time.withZoneSameInstant(zone), use24HourClock(), LocalAppearance.current.numerals)

/** The morning or evening mark of [time] in 12-hour time, or null in 24-hour time. */
@Composable
internal fun periodText(time: ZonedDateTime, zone: ZoneId): String? =
    if (use24HourClock()) null else NoorFormat.dayPeriod(time.withZoneSameInstant(zone), currentLocale())

/** "4:10 AM" in the user's clock and numerals. */
@Composable
internal fun timeText(time: ZonedDateTime, zone: ZoneId): String =
    NoorFormat.time(time.withZoneSameInstant(zone), use24HourClock(), LocalAppearance.current.numerals, currentLocale())

/** "Today", "Tomorrow", or the weekday within the week, or the date beyond it. */
@Composable
internal fun dayText(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.alarms_today)
    today.plusDays(1) -> stringResource(R.string.alarms_tomorrow)
    else -> if (date.isBefore(today.plusDays(WEEK))) {
        NoorFormat.weekday(date, currentLocale())
    } else {
        "${NoorFormat.weekday(date, currentLocale())} ${NoorFormat.gregorian(date, currentLocale(), LocalAppearance.current.numerals)}"
    }
}

/** The days of the week from the first day of the user's locale (Saturday in Egypt, Sunday in the US). */
@Composable
@ReadOnlyComposable
internal fun weekOrder(): List<DayOfWeek> {
    val first = WeekFields.of(currentLocale()).firstDayOfWeek
    return (0 until WEEK.toInt()).map { first.plus(it.toLong()) }
}

@Composable
@ReadOnlyComposable
internal fun dayName(day: DayOfWeek, style: TextStyle = TextStyle.FULL): String = day.getDisplayName(style, currentLocale())

/** "Every day", "Never", a run such as "Sunday to Thursday", or the days in week order. */
@Composable
internal fun daysSummary(days: Set<DayOfWeek>): String {
    val run = consecutiveRun(days)
    return when {
        days.size == DayOfWeek.entries.size -> stringResource(R.string.alarms_every_day)
        days.isEmpty() -> stringResource(R.string.alarms_never)
        run != null -> stringResource(R.string.alarms_days_range, dayName(run.first), dayName(run.second))
        else -> weekOrder().filter { it in days }.map { dayName(it) }.joinToString(stringResource(R.string.alarms_list_separator))
    }
}

/** The first and last of [days] when they are three to six days in a row (Saturday to Sunday too). */
internal fun consecutiveRun(days: Set<DayOfWeek>): Pair<DayOfWeek, DayOfWeek>? {
    if (days.size < MIN_RUN || days.size >= DayOfWeek.entries.size) return null
    val first = days.singleOrNull { it.minus(1) !in days } ?: return null
    return first to first.plus(days.size - 1L)
}

private const val MINUTES_PER_HOUR = 60
private const val WEEK = 7L
private const val MIN_RUN = 3
