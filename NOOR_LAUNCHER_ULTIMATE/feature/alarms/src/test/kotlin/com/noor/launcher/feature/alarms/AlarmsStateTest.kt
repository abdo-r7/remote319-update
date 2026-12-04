package com.noor.launcher.feature.alarms

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WorkAlarm
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the list says about each alarm, from the same planner that arms them. */
class AlarmsStateTest {
    private val cairo = PrayerLocation("Cairo", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)
    private val calculator = PrayerTimesCalculator(JavaTimeHijriConverter())
    private val egyptWeek = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)

    /** Thursday 3 December 2026, 10:22 in Cairo. */
    private val thursday = ZonedDateTime.of(2026, 12, 3, 10, 22, 0, 0, ZoneId.of("Africa/Cairo"))
    private val friday = LocalDate.of(2026, 12, 4)

    private fun state(alarms: AlarmSettings, prayer: PrayerSettings = this.prayer) = AlarmsState.build(
        settings = NoorSettings(prayer = prayer, alarms = alarms),
        now = thursday,
        regionWeek = egyptWeek,
        checks = AlarmChecks(),
        ringing = null,
        dayFor = { calculator.compute(it, cairo, prayer) },
    )

    private fun fajrOn(date: LocalDate) = checkNotNull(checkNotNull(calculator.compute(date, cairo, prayer))[Prayer.FAJR])

    @Test
    fun `an alarm that is off still says when it would ring, and leads nothing`() {
        val state = state(AlarmSettings())
        val fajr = state.card(AlarmKind.FAJR)
        assertThat(fajr.enabled).isFalse()
        assertThat(fajr.next?.at).isEqualTo(fajrOn(friday))
        assertThat(state.nextOverall).isNull()
    }

    @Test
    fun `the soonest alarm that is on is the next alarm`() {
        val state = state(AlarmSettings(fajr = FajrAlarm(enabled = true), work = WorkAlarm(enabled = true)))
        assertThat(state.nextOverall?.kind).isEqualTo(AlarmKind.FAJR)
        assertThat(state.nextOverall?.at).isEqualTo(fajrOn(friday))
        // Egypt works Sunday to Thursday: after Thursday morning, the work alarm is Sunday's.
        assertThat(state.card(AlarmKind.WORK).next?.at?.toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 6))
    }

    @Test
    fun `skipping the next ring shows the one after, with the skip to undo`() {
        val state = state(AlarmSettings(fajr = FajrAlarm(enabled = true), skippedDays = mapOf(AlarmKind.FAJR to friday.toEpochDay())))
        val fajr = state.card(AlarmKind.FAJR)
        assertThat(fajr.next?.day).isEqualTo(friday.plusDays(1))
        assertThat(fajr.skipCandidate?.day).isEqualTo(friday)
        assertThat(fajr.skippedDay).isEqualTo(friday)
    }

    @Test
    fun `a skip already behind is not shown`() {
        val state = state(AlarmSettings(fajr = FajrAlarm(enabled = true), skippedDays = mapOf(AlarmKind.FAJR to friday.minusDays(2).toEpochDay())))
        val fajr = state.card(AlarmKind.FAJR)
        assertThat(fajr.skippedDay).isNull()
        assertThat(fajr.next?.day).isEqualTo(friday)
    }

    @Test
    fun `the work alarm keeps the region's week unless days are chosen`() {
        val chosen = state(AlarmSettings(work = WorkAlarm(enabled = true, timeOfDay = 8 * 60 + 30, days = setOf(DayOfWeek.FRIDAY))))
        val next = checkNotNull(chosen.card(AlarmKind.WORK).next)
        assertThat(next.at.toLocalDate()).isEqualTo(friday)
        assertThat(next.at.toLocalTime()).isEqualTo(LocalTime.of(8, 30))
    }

    @Test
    fun `the prayer alarms wait for a location`() {
        val state = state(AlarmSettings(fajr = FajrAlarm(enabled = true)), prayer = PrayerSettings())
        assertThat(state.hasLocation).isFalse()
        assertThat(state.card(AlarmKind.FAJR).next).isNull()
        assertThat(state.card(AlarmKind.JUMUAH).next).isNull()
        assertThat(state.nextOverall).isNull()
    }
}
