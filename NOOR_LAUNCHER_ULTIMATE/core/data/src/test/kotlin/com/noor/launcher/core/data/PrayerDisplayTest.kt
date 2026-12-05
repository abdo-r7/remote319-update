package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.prayer.displayDay
import com.noor.launcher.core.data.prayer.hasPassed
import com.noor.launcher.core.data.prayer.isFriday
import com.noor.launcher.core.data.prayer.isNext
import com.noor.launcher.core.data.prayer.progressToNext
import com.noor.launcher.core.data.prayer.showsTomorrow
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NextPrayer
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test

class PrayerDisplayTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, zone.id, LocationSource.CITY_LIST)

    // Thursday 3 December 2026 and Friday 4 December 2026.
    private val thursday = day(LocalDate.of(2026, 12, 3))
    private val friday = day(LocalDate.of(2026, 12, 4))

    private fun day(date: LocalDate) = PrayerDay(
        date = date,
        times = mapOf(
            Prayer.FAJR to "05:05", Prayer.SUNRISE to "06:35", Prayer.DHUHR to "11:45",
            Prayer.ASR to "14:35", Prayer.MAGHRIB to "16:55", Prayer.ISHA to "18:20",
        ).mapValues { (_, t) -> ZonedDateTime.of(date, LocalTime.parse(t), zone) },
        method = PrayerMethod.EGYPTIAN,
        location = cairo,
    )

    private fun stateAt(time: String, next: Prayer, nextDay: PrayerDay) = PrayerState.Ready(
        today = thursday,
        tomorrow = friday,
        next = NextPrayer(next, nextDay[next]!!, nextDay.isFriday, minutesRemaining = 1),
        hijri = HijriDate(1448, 6, 23),
        now = ZonedDateTime.of(thursday.date, LocalTime.parse(time), zone),
    )

    @Test
    fun `before Isha the row shows today and highlights today's next prayer`() {
        val state = stateAt("10:22", Prayer.DHUHR, thursday)

        assertThat(state.displayDay).isSameInstanceAs(thursday)
        assertThat(state.showsTomorrow).isFalse()
        assertThat(state.isNext(Prayer.DHUHR)).isTrue()
        assertThat(state.isNext(Prayer.FAJR)).isFalse()
        assertThat(state.displayDay.isFriday).isFalse()
    }

    @Test
    fun `after Isha the row switches to tomorrow, so Friday's noon prayer is Jumuah`() {
        val state = stateAt("20:40", Prayer.FAJR, friday)

        assertThat(state.displayDay).isSameInstanceAs(friday)
        assertThat(state.showsTomorrow).isTrue()
        assertThat(state.isNext(Prayer.FAJR)).isTrue()
        assertThat(state.isNext(Prayer.DHUHR)).isFalse()
        assertThat(state.displayDay.isFriday).isTrue()
        assertThat(Prayer.DHUHR.arabicNameOn(state.displayDay.isFriday)).isEqualTo("الجمعة")
    }

    @Test
    fun `the timeline fills the exact share of the time from the last prayer to the next`() {
        // Asr 14:35 to Maghrib 16:55 is 140 minutes; at 15:45, 70 of them have gone.
        val state = stateAt("15:45", Prayer.MAGHRIB, thursday)

        assertThat(state.progressToNext).isWithin(1e-6f).of(0.5f)
        assertThat(state.hasPassed(Prayer.FAJR)).isTrue()
        assertThat(state.hasPassed(Prayer.ASR)).isTrue()
        assertThat(state.hasPassed(Prayer.MAGHRIB)).isFalse()
    }

    @Test
    fun `sunrise is not a prayer, so after it the timeline still counts from Fajr`() {
        // Fajr 05:05 to Dhuhr 11:45 is 400 minutes; at 06:45 (after sunrise), 100 of them have gone.
        val state = stateAt("06:45", Prayer.DHUHR, thursday)

        assertThat(state.progressToNext).isWithin(1e-6f).of(0.25f)
    }

    @Test
    fun `at a prayer's own minute it has passed and the next stretch starts empty`() {
        val state = stateAt("11:45", Prayer.ASR, thursday)

        assertThat(state.hasPassed(Prayer.DHUHR)).isTrue()
        assertThat(state.progressToNext).isWithin(1e-6f).of(0f)
    }

    @Test
    fun `before Fajr the last prayer was yesterday's, so nothing is filled or passed`() {
        val state = stateAt("03:10", Prayer.FAJR, thursday)

        assertThat(state.progressToNext).isNull()
        Prayer.entries.forEach { assertThat(state.hasPassed(it)).isFalse() }
    }

    @Test
    fun `after Isha the timeline is tomorrow's, so nothing is filled or passed`() {
        val state = stateAt("20:40", Prayer.FAJR, friday)

        assertThat(state.progressToNext).isNull()
        Prayer.entries.forEach { assertThat(state.hasPassed(it)).isFalse() }
    }

    @Test
    fun `without tomorrow's times the row stays on today`() {
        val state = stateAt("20:40", Prayer.FAJR, friday).copy(tomorrow = null)

        assertThat(state.displayDay).isSameInstanceAs(thursday)
        assertThat(state.isNext(Prayer.FAJR)).isFalse()
    }
}
