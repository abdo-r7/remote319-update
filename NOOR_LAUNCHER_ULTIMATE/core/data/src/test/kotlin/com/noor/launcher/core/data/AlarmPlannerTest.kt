package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.alarm.AlarmPlanner
import com.noor.launcher.core.data.alarm.AlarmRing
import com.noor.launcher.core.data.alarm.SnoozeBlock
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.JumuahAlarm
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WorkAlarm
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmPlannerTest {
    private val cairoZone = ZoneId.of("Africa/Cairo")
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)
    private val calculator = PrayerTimesCalculator(JavaTimeHijriConverter())
    private val dayFor: (LocalDate) -> PrayerDay? = { calculator.compute(it, cairo, prayer) }

    /** Egypt's work week: the weekend is Friday and Saturday. */
    private val egyptWeek = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)

    /** Thursday 3 December 2026, 10:22 in Cairo. */
    private val thursday = ZonedDateTime.of(2026, 12, 3, 10, 22, 0, 0, cairoZone)

    private fun day(y: Int, m: Int, d: Int) = checkNotNull(dayFor(LocalDate.of(y, m, d)))

    private fun next(kind: AlarmKind, alarms: AlarmSettings, now: ZonedDateTime = thursday, prayer: PrayerSettings = this.prayer): AlarmRing? =
        AlarmPlanner.next(kind, now, alarms, prayer, egyptWeek, dayFor)

    private val fajrOn = AlarmSettings(fajr = FajrAlarm(enabled = true))

    @Test
    fun `an alarm that is off never rings`() {
        AlarmKind.entries.forEach { assertThat(next(it, AlarmSettings())).isNull() }
    }

    @Test
    fun `the prayer alarms never ring at a guessed time without a location`() {
        val all = AlarmSettings(fajr = FajrAlarm(enabled = true), jumuah = JumuahAlarm(enabled = true))
        assertThat(next(AlarmKind.FAJR, all, prayer = PrayerSettings())).isNull()
        assertThat(next(AlarmKind.JUMUAH, all, prayer = PrayerSettings())).isNull()
    }

    @Test
    fun `Fajr rings at tomorrow's Fajr, with sunrise and a snooze that ends before it`() {
        val ring = checkNotNull(next(AlarmKind.FAJR, fajrOn))
        val friday = day(2026, 12, 4)
        assertThat(ring.at).isEqualTo(friday[Prayer.FAJR])
        assertThat(ring.day).isEqualTo(LocalDate.of(2026, 12, 4))
        assertThat(ring.prayerTime).isEqualTo(friday[Prayer.FAJR])
        assertThat(ring.sunrise).isEqualTo(friday[Prayer.SUNRISE])
        assertThat(ring.snoozeDeadline).isEqualTo(friday[Prayer.SUNRISE]?.minusMinutes(AlarmPlanner.SUNRISE_MARGIN_MINUTES))
    }

    @Test
    fun `Fajr can ring before the adhan or after it`() {
        val fajr = checkNotNull(day(2026, 12, 4)[Prayer.FAJR])
        val before = next(AlarmKind.FAJR, AlarmSettings(fajr = FajrAlarm(enabled = true, offsetMinutes = -20)))
        val after = next(AlarmKind.FAJR, AlarmSettings(fajr = FajrAlarm(enabled = true, offsetMinutes = 10)))
        assertThat(before?.at).isEqualTo(fajr.minusMinutes(20))
        assertThat(after?.at).isEqualTo(fajr.plusMinutes(10))
    }

    @Test
    fun `before Fajr the alarm rings the same morning`() {
        val night = ZonedDateTime.of(2026, 12, 3, 2, 0, 0, 0, cairoZone)
        assertThat(next(AlarmKind.FAJR, fajrOn, night)?.day).isEqualTo(LocalDate.of(2026, 12, 3))
    }

    @Test
    fun `Fajr rings only on its days, and skipping the next one moves it a day`() {
        val saturdays = AlarmSettings(fajr = FajrAlarm(enabled = true, days = setOf(DayOfWeek.SATURDAY)))
        assertThat(next(AlarmKind.FAJR, saturdays)?.day).isEqualTo(LocalDate.of(2026, 12, 5))

        val skipped = fajrOn.copy(skippedDays = mapOf(AlarmKind.FAJR to LocalDate.of(2026, 12, 4).toEpochDay()))
        assertThat(next(AlarmKind.FAJR, skipped)?.day).isEqualTo(LocalDate.of(2026, 12, 5))
    }

    @Test
    fun `Fajr follows the seasons on its own`() {
        val winter = checkNotNull(next(AlarmKind.FAJR, fajrOn, ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, cairoZone)))
        val summer = checkNotNull(next(AlarmKind.FAJR, fajrOn, ZonedDateTime.of(2026, 6, 14, 12, 0, 0, 0, cairoZone)))
        assertThat(winter.at).isEqualTo(day(2026, 12, 15)[Prayer.FAJR])
        assertThat(summer.at).isEqualTo(day(2026, 6, 15)[Prayer.FAJR])
        // Fajr in Cairo is past 5 in December and near 4 in June, summer time included.
        assertThat(winter.at.toLocalTime()).isGreaterThan(LocalTime.of(4, 45))
        assertThat(summer.at.toLocalTime()).isLessThan(LocalTime.of(4, 30))
    }

    @Test
    fun `the day Egypt moves its clocks the alarm keeps the real Fajr`() {
        val rules = cairoZone.rules
        // The planner works in instants: across a clock change it still rings at the computed Fajr.
        for (date in LocalDate.of(2026, 4, 20)..LocalDate.of(2026, 5, 2)) {
            val now = ZonedDateTime.of(date.minusDays(1), LocalTime.NOON, cairoZone)
            val ring = checkNotNull(next(AlarmKind.FAJR, fajrOn, now))
            assertThat(ring.at.toInstant()).isEqualTo(day(date.year, date.monthValue, date.dayOfMonth)[Prayer.FAJR]?.toInstant())
            assertThat(ring.at.offset).isEqualTo(rules.getOffset(ring.at.toInstant()))
        }
    }

    @Test
    fun `Jumu'ah rings on Friday before Dhuhr, and its snooze ends before the adhan`() {
        val alarms = AlarmSettings(jumuah = JumuahAlarm(enabled = true, minutesBefore = 60))
        val ring = checkNotNull(next(AlarmKind.JUMUAH, alarms))
        val dhuhr = checkNotNull(day(2026, 12, 4)[Prayer.DHUHR])
        assertThat(ring.at).isEqualTo(dhuhr.minusMinutes(60))
        assertThat(ring.prayerTime).isEqualTo(dhuhr)
        assertThat(ring.snoozeDeadline).isEqualTo(dhuhr.minusMinutes(AlarmPlanner.DHUHR_MARGIN_MINUTES))

        // Once Friday's ring has passed, the next is a week later.
        val fridayNoon = ZonedDateTime.of(2026, 12, 4, 11, 30, 0, 0, cairoZone)
        assertThat(next(AlarmKind.JUMUAH, alarms, fridayNoon)?.day).isEqualTo(LocalDate.of(2026, 12, 11))
        val three = AlarmPlanner.upcoming(AlarmKind.JUMUAH, thursday, alarms, prayer, egyptWeek, dayFor, count = 3)
        assertThat(three.map { it.day }).containsExactly(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 18)).inOrder()
        assertThat(three.map { it.at.dayOfWeek }.toSet()).containsExactly(DayOfWeek.FRIDAY)
    }

    @Test
    fun `the work alarm follows the region's work week unless days are chosen`() {
        val work = AlarmSettings(work = WorkAlarm(enabled = true, timeOfDay = 7 * 60))
        // Thursday 10:22: Friday and Saturday are the weekend in Egypt, so Sunday 07:00.
        assertThat(next(AlarmKind.WORK, work)?.at).isEqualTo(ZonedDateTime.of(2026, 12, 6, 7, 0, 0, 0, cairoZone))

        val fridays = AlarmSettings(work = WorkAlarm(enabled = true, timeOfDay = 6 * 60 + 30, days = setOf(DayOfWeek.FRIDAY)))
        assertThat(next(AlarmKind.WORK, fridays)?.at).isEqualTo(ZonedDateTime.of(2026, 12, 4, 6, 30, 0, 0, cairoZone))

        val skipped = work.copy(skippedDays = mapOf(AlarmKind.WORK to LocalDate.of(2026, 12, 6).toEpochDay()))
        assertThat(next(AlarmKind.WORK, skipped)?.day).isEqualTo(LocalDate.of(2026, 12, 7))
    }

    @Test
    fun `a work time a clock change skips rings just after the gap`() {
        val berlin = ZoneId.of("Europe/Berlin")
        // 29 March 2026: Berlin's clocks go from 02:00 straight to 03:00.
        val alarms = AlarmSettings(work = WorkAlarm(enabled = true, timeOfDay = 2 * 60 + 30, days = DayOfWeek.entries.toSet()))
        val ring = checkNotNull(AlarmPlanner.next(AlarmKind.WORK, ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, berlin), alarms, prayer, egyptWeek, dayFor))
        assertThat(ring.at.toLocalDateTime()).isEqualTo(LocalDate.of(2026, 3, 29).atTime(3, 30))
    }

    @Test
    fun `every alarm's next ring, soonest first`() {
        val all = AlarmSettings(
            fajr = FajrAlarm(enabled = true),
            jumuah = JumuahAlarm(enabled = true),
            work = WorkAlarm(enabled = true, timeOfDay = 8 * 60, days = DayOfWeek.entries.toSet()),
        )
        val rings = AlarmPlanner.nextOfEach(thursday, all, prayer, egyptWeek, dayFor)
        assertThat(rings.map { it.kind }).containsExactly(AlarmKind.FAJR, AlarmKind.WORK, AlarmKind.JUMUAH).inOrder()
    }

    @Test
    fun `a ring delivered more than ten minutes late is missed`() {
        val at = thursday.toInstant()
        assertThat(AlarmPlanner.isTimely(at, at.plusSeconds(9 * 60))).isTrue()
        assertThat(AlarmPlanner.isTimely(at, at.plusSeconds(11 * 60))).isFalse()
    }

    @Test
    fun `snooze is limited by count and by sunrise`() {
        val now = thursday.toInstant()
        assertThat(AlarmPlanner.snoozeBlock(used = 0, max = 2, minutes = 5, deadline = null, now = now)).isNull()
        assertThat(AlarmPlanner.snoozeBlock(used = 2, max = 2, minutes = 5, deadline = null, now = now)).isEqualTo(SnoozeBlock.NONE_LEFT)
        assertThat(AlarmPlanner.snoozeBlock(used = 0, max = 0, minutes = 5, deadline = null, now = now)).isEqualTo(SnoozeBlock.NONE_LEFT)
        val deadline = now.plus(Duration.ofMinutes(4))
        assertThat(AlarmPlanner.snoozeBlock(used = 0, max = 2, minutes = 5, deadline = deadline, now = now)).isEqualTo(SnoozeBlock.DEADLINE)
        assertThat(AlarmPlanner.snoozeBlock(used = 0, max = 2, minutes = 3, deadline = deadline, now = now)).isNull()
    }

    @Test
    fun `bedtime comes the chosen hours before the next morning alarm`() {
        val evening = ZonedDateTime.of(2026, 12, 3, 20, 0, 0, 0, cairoZone)
        val rings = AlarmPlanner.nextOfEach(evening, fajrOn.copy(jumuah = JumuahAlarm(enabled = true)), prayer, egyptWeek, dayFor)
        val fajr = rings.first { it.kind == AlarmKind.FAJR }
        val (at, morning) = checkNotNull(AlarmPlanner.bedtime(rings, 7, evening))
        assertThat(morning).isEqualTo(fajr)
        assertThat(at).isEqualTo(fajr.at.minusHours(7))

        assertThat(AlarmPlanner.bedtime(rings, 0, evening)).isNull()
        assertThat(AlarmPlanner.bedtime(rings, 7, fajr.at.minusHours(6))).isNull()
        // The Jumu'ah alarm is not a morning alarm.
        assertThat(AlarmPlanner.bedtime(rings.filter { it.kind == AlarmKind.JUMUAH }, 7, evening)).isNull()
    }

    @Test
    fun `the Kahf reminder comes on Friday at its time`() {
        assertThat(AlarmPlanner.kahfReminder(thursday, 10 * 60)).isEqualTo(ZonedDateTime.of(2026, 12, 4, 10, 0, 0, 0, cairoZone))
        val fridayLate = ZonedDateTime.of(2026, 12, 4, 11, 0, 0, 0, cairoZone)
        assertThat(AlarmPlanner.kahfReminder(fridayLate, 10 * 60)?.toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(AlarmPlanner.kahfReminder(thursday, null)).isNull()
    }

    private operator fun LocalDate.rangeTo(end: LocalDate): List<LocalDate> =
        generateSequence(this) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
}
