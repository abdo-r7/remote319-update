package com.noor.launcher.core.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.islamic.HijriNames
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NumeralStyle
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure formatting rules (unit-tested on the JVM). */
object NoorFormat {
    fun clock(time: ZonedDateTime, use24h: Boolean, numerals: NumeralStyle): String =
        Numerals.format(time.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm", Locale.ROOT)), numerals)

    fun dayPeriod(time: ZonedDateTime, locale: Locale): String = time.format(DateTimeFormatter.ofPattern("a", locale))

    fun time(time: ZonedDateTime, use24h: Boolean, numerals: NumeralStyle, locale: Locale): String =
        if (use24h) clock(time, true, numerals) else "${clock(time, false, numerals)} ${dayPeriod(time, locale)}"

    fun weekday(date: LocalDate, locale: Locale): String = date.format(DateTimeFormatter.ofPattern("EEEE", locale))

    fun gregorian(date: LocalDate, locale: Locale, numerals: NumeralStyle): String =
        Numerals.format(date.format(DateTimeFormatter.ofPattern("d MMMM y", locale)), numerals)

    fun hijri(date: HijriDate, arabic: Boolean, numerals: NumeralStyle): String {
        val month = if (arabic) HijriNames.monthArabic(date.month) else HijriNames.monthEnglish(date.month)
        return Numerals.format("${date.day} $month ${date.year}", numerals)
    }

    fun number(value: Long, numerals: NumeralStyle): String = Numerals.format(value.toString(), numerals)
}

/** The language the screen is shown in, read so that a change of language redraws what uses it. */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT

@Composable
@ReadOnlyComposable
fun isArabicUi(): Boolean = currentLocale().language == "ar"

/** The user's choice, or the system 12/24-hour setting when they did not choose. */
@Composable
@ReadOnlyComposable
fun use24HourClock(): Boolean = LocalAppearance.current.use24HourClock ?: DateFormat.is24HourFormat(LocalContext.current)

/** "in 6 hours and 46 minutes" with correct Arabic plural forms. */
@Composable
fun remainingText(totalMinutes: Long): String {
    val numerals = LocalAppearance.current.numerals
    if (totalMinutes <= 0) return stringResource(R.string.noor_now)
    // A day or more away (an alarm two days ahead): days and hours, as minutes no longer matter.
    if (totalMinutes >= MINUTES_PER_DAY) {
        val days = (totalMinutes / MINUTES_PER_DAY).toInt()
        val dayHours = ((totalMinutes % MINUTES_PER_DAY) / 60).toInt()
        val d = pluralStringResource(R.plurals.noor_days, days, NoorFormat.number(days.toLong(), numerals))
        if (dayHours == 0) return stringResource(R.string.noor_in_one, d)
        return stringResource(R.string.noor_in_two, d, pluralStringResource(R.plurals.noor_hours, dayHours, NoorFormat.number(dayHours.toLong(), numerals)))
    }
    val hours = (totalMinutes / 60).toInt()
    val minutes = (totalMinutes % 60).toInt()
    val h = pluralStringResource(R.plurals.noor_hours, hours, NoorFormat.number(hours.toLong(), numerals))
    val m = pluralStringResource(R.plurals.noor_minutes, minutes, NoorFormat.number(minutes.toLong(), numerals))
    return when {
        hours == 0 -> stringResource(R.string.noor_in_one, m)
        minutes == 0 -> stringResource(R.string.noor_in_one, h)
        else -> stringResource(R.string.noor_in_two, h, m)
    }
}

private const val MINUTES_PER_DAY = 24 * 60L
