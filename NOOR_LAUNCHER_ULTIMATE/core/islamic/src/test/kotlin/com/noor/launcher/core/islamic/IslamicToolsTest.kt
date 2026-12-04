package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlertPlanner
import com.noor.launcher.core.islamic.calendar.HijriMonth
import com.noor.launcher.core.islamic.qibla.HeadingSmoother
import com.noor.launcher.core.islamic.qibla.QiblaAlignment
import com.noor.launcher.core.islamic.tasbih.TasbihCounter
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.islamic.tasbih.TasbihTick
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class IslamicToolsTest {

    // Tasbih --------------------------------------------------------------------------------------

    @Test
    fun `tasbih counts to the target, then starts a new round`() {
        var state = TasbihState(target = 3)
        val ticks = (1..4).map { TasbihCounter.tap(state).also { state = it.first }.second }
        assertThat(ticks).containsExactly(TasbihTick.COUNT, TasbihTick.COUNT, TasbihTick.ROUND_COMPLETE, TasbihTick.COUNT).inOrder()
        assertThat(state.count).isEqualTo(1)
        assertThat(state.total).isEqualTo(4)
    }

    @Test
    fun `tasbih without a target never completes a round`() {
        var state = TasbihState(target = 0)
        repeat(1500) { state = TasbihCounter.tap(state).first.also { s -> assertThat(s.reachedTarget).isFalse() } }
        assertThat(state.count).isEqualTo(1500)
        assertThat(state.progress).isEqualTo(0f)
    }

    @Test
    fun `reset keeps the lifetime total and a lower target caps the count`() {
        val state = TasbihState(count = 20, target = 33, total = 120)
        assertThat(TasbihCounter.reset(state)).isEqualTo(TasbihState(count = 0, target = 33, total = 120))
        assertThat(TasbihCounter.withTarget(state, 10).reachedTarget).isTrue()
        assertThat(TasbihPhrase.fromId("unknown")).isEqualTo(TasbihPhrase.FREE)
        assertThat(TasbihPhrase.entries.map { it.id }).containsNoDuplicates()
    }

    // Hijri month ---------------------------------------------------------------------------------

    private val converter = JavaTimeHijriConverter()

    @Test
    fun `ramadan 1445 starts on 11 march 2024 and lays out in weeks`() {
        val month = HijriMonth.build(1445, 9, converter, 0, DayOfWeek.SATURDAY, LocalDate.parse("2024-03-20"))
        assertThat(month.length).isAnyOf(29, 30)
        assertThat(month.days.first().gregorian).isEqualTo(LocalDate.parse("2024-03-11"))
        // 11 March 2024 was a Monday: Saturday-first weeks have two empty cells before it.
        assertThat(month.weeks.first().take(3)).containsExactly(null, null, month.days.first()).inOrder()
        assertThat(month.weeks.all { it.size == 7 }).isTrue()
        assertThat(month.days.single { it.isToday }.hijri.day).isEqualTo(10)
        assertThat(month.events.map { it.hijri.day }).containsExactly(1)
        assertThat(month.next()).isEqualTo(1445 to 10)
        assertThat(HijriMonth.build(1445, 1, converter, 0, DayOfWeek.SUNDAY, LocalDate.MIN).previous()).isEqualTo(1444 to 12)
    }

    @Test
    fun `the adjustment moves the whole month`() {
        val plain = HijriMonth.build(1445, 12, converter, 0, DayOfWeek.MONDAY, LocalDate.MIN)
        val shifted = HijriMonth.build(1445, 12, converter, 1, DayOfWeek.MONDAY, LocalDate.MIN)
        assertThat(shifted.days.first().gregorian).isEqualTo(plain.days.first().gregorian.minusDays(1))
        // Eid al-Adha (10 Dhu al-Hijjah) is marked; Arafah the day before.
        assertThat(plain.events.map { it.hijri.day }).containsAtLeast(9, 10, 11, 12, 13)
    }

    // Compass -------------------------------------------------------------------------------------

    @Test
    fun `headings average across north instead of through south`() {
        val smoother = HeadingSmoother(factor = 0.5)
        smoother.add(359.0)
        val heading = smoother.add(1.0)
        assertThat(heading < 2.0 || heading > 358.0).isTrue()
    }

    @Test
    fun `alignment turns on within 3 degrees and off only beyond 6`() {
        val alignment = QiblaAlignment()
        assertThat(alignment.update(heading = 130.0, qiblaBearing = 136.0)).isFalse()
        assertThat(alignment.update(heading = 134.0, qiblaBearing = 136.0)).isTrue() // newly aligned
        assertThat(alignment.update(heading = 135.0, qiblaBearing = 136.0)).isFalse() // still aligned, no second tick
        assertThat(alignment.update(heading = 131.0, qiblaBearing = 136.0)).isFalse()
        assertThat(alignment.aligned).isTrue() // 5° off: inside the exit band
        alignment.update(heading = 129.0, qiblaBearing = 136.0)
        assertThat(alignment.aligned).isFalse()
        // Across north: 358° heading, 2° bearing is 4° off.
        assertThat(QiblaAlignment(enterDegrees = 5.0).update(358.0, 2.0)).isTrue()
    }

    // Prayer alerts -------------------------------------------------------------------------------

    private val cairo = PrayerLocation("Cairo", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val calculator = PrayerTimesCalculator(converter)

    private fun settings(alerts: PrayerAlerts) =
        PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN, alerts = alerts)

    private fun at(text: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(text), ZoneId.of("Africa/Cairo"))

    @Test
    fun `no alerts while they are off, without a location or without prayers`() {
        val now = at("2026-12-04T10:00")
        val dayFor = { d: LocalDate -> calculator.compute(d, cairo, settings(PrayerAlerts())) }
        assertThat(PrayerAlertPlanner.upcoming(now, settings(PrayerAlerts(masterEnabled = false)), dayFor)).isEmpty()
        assertThat(PrayerAlertPlanner.upcoming(now, settings(PrayerAlerts(masterEnabled = true, enabled = emptySet())), dayFor)).isEmpty()
        assertThat(PrayerAlertPlanner.upcoming(now, PrayerSettings(alerts = PrayerAlerts(masterEnabled = true)), dayFor)).isEmpty()
    }

    @Test
    fun `the next alert is the next chosen prayer, never sunrise`() {
        val s = settings(PrayerAlerts(masterEnabled = true))
        val dayFor = { d: LocalDate -> calculator.compute(d, cairo, s) }
        val alerts = PrayerAlertPlanner.upcoming(at("2026-12-04T10:00"), s, dayFor)
        assertThat(alerts.first().prayer).isEqualTo(Prayer.DHUHR)
        assertThat(alerts.first().kind).isEqualTo(AlertKind.PRAYER_TIME)
        assertThat(alerts.first().isFriday).isTrue() // 4 December 2026 is a Friday: Jumu'ah
        assertThat(alerts.map { it.prayer }).doesNotContain(Prayer.SUNRISE)
        // Sorted and strictly in the future.
        assertThat(alerts.map { it.at.toInstant() }).isInOrder()
        // After Isha the next alert is tomorrow's Fajr.
        val late = PrayerAlertPlanner.next(at("2026-12-04T23:30"), s, dayFor)!!
        assertThat(late.prayer).isEqualTo(Prayer.FAJR)
        assertThat(late.at.toLocalDate()).isEqualTo(LocalDate.parse("2026-12-05"))
    }

    @Test
    fun `a reminder comes the chosen minutes before, and only chosen prayers alert`() {
        val s = settings(PrayerAlerts(masterEnabled = true, enabled = setOf(Prayer.ASR), reminderMinutesBefore = 10))
        val dayFor = { d: LocalDate -> calculator.compute(d, cairo, s) }
        val (reminder, adhan) = PrayerAlertPlanner.upcoming(at("2026-12-04T10:00"), s, dayFor).take(2)
        assertThat(reminder.kind).isEqualTo(AlertKind.REMINDER)
        assertThat(adhan.kind).isEqualTo(AlertKind.PRAYER_TIME)
        assertThat(reminder.prayer).isEqualTo(Prayer.ASR)
        assertThat(java.time.Duration.between(reminder.at, adhan.at).toMinutes()).isEqualTo(10)
        assertThat(PrayerAlertPlanner.upcoming(at("2026-12-04T10:00"), s, dayFor).map { it.prayer }.toSet()).containsExactly(Prayer.ASR)
    }

    @Test
    fun `a late alarm is shown only while it still means something`() {
        val s = settings(PrayerAlerts(masterEnabled = true, enabled = setOf(Prayer.ASR), reminderMinutesBefore = 10))
        val dayFor = { d: LocalDate -> calculator.compute(d, cairo, s) }
        val (reminder, adhan) = PrayerAlertPlanner.upcoming(at("2026-12-04T10:00"), s, dayFor).take(2)
        val prayer = adhan.prayerTime
        val limit = PrayerAlertPlanner.LATE_LIMIT_MINUTES
        assertThat(PrayerAlertPlanner.isTimely(reminder, reminder.at)).isTrue()
        assertThat(PrayerAlertPlanner.isTimely(reminder, prayer.minusSeconds(1))).isTrue()
        // Once the prayer has begun, "Asr in 10 minutes" would be wrong.
        assertThat(PrayerAlertPlanner.isTimely(reminder, prayer)).isFalse()
        assertThat(PrayerAlertPlanner.isTimely(adhan, prayer)).isTrue()
        assertThat(PrayerAlertPlanner.isTimely(adhan, prayer.plusMinutes(limit))).isTrue()
        assertThat(PrayerAlertPlanner.isTimely(adhan, prayer.plusMinutes(limit).plusSeconds(1))).isFalse()
        // The phone's zone does not matter, only the instant.
        assertThat(PrayerAlertPlanner.isTimely(adhan, prayer.withZoneSameInstant(ZoneId.of("Asia/Tokyo")))).isTrue()
    }

    @Test
    fun `alerts follow the location's zone whatever zone now is given in`() {
        val s = settings(PrayerAlerts(masterEnabled = true))
        val dayFor = { d: LocalDate -> calculator.compute(d, cairo, s) }
        val inCairo = PrayerAlertPlanner.next(at("2026-12-04T10:00"), s, dayFor)!!
        val sameInstantInTokyo = at("2026-12-04T10:00").withZoneSameInstant(ZoneId.of("Asia/Tokyo"))
        assertThat(PrayerAlertPlanner.next(sameInstantInTokyo, s, dayFor)!!.at.toInstant()).isEqualTo(inCairo.at.toInstant())
    }
}
