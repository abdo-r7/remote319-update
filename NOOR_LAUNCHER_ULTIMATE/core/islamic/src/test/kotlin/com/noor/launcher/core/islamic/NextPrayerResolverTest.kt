package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class NextPrayerResolverTest {
    private val calculator = PrayerTimesCalculator()
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val settings = PrayerSettings(method = PrayerMethod.EGYPTIAN)
    private val zone = ZoneId.of("Africa/Cairo")
    private val thursday = LocalDate.parse("2026-12-03")
    private val today = calculator.compute(thursday, cairo, settings)!!
    private val tomorrow = calculator.compute(thursday.plusDays(1), cairo, settings)!!

    @Test
    fun `before fajr the next prayer is today's fajr`() {
        val now = thursday.atTime(3, 0).atZone(zone)
        val next = NextPrayerResolver.resolve(now, today, tomorrow)!!
        assertThat(next.prayer).isEqualTo(Prayer.FAJR)
        assertThat(next.time).isEqualTo(today[Prayer.FAJR])
    }

    @Test
    fun `sunrise is skipped as a next prayer`() {
        val now = today[Prayer.FAJR]!!.plusMinutes(1)
        assertThat(NextPrayerResolver.resolve(now, today, tomorrow)!!.prayer).isEqualTo(Prayer.DHUHR)
    }

    @Test
    fun `after isha the next prayer is tomorrow's fajr`() {
        val now = today[Prayer.ISHA]!!.plusMinutes(5)
        val next = NextPrayerResolver.resolve(now, today, tomorrow)!!
        assertThat(next.prayer).isEqualTo(Prayer.FAJR)
        assertThat(next.time).isEqualTo(tomorrow[Prayer.FAJR])
    }

    @Test
    fun `friday noon prayer is flagged as jumuah`() {
        val now = tomorrow[Prayer.FAJR]!!.plusHours(2)
        val next = NextPrayerResolver.resolve(now, tomorrow, null)!!
        assertThat(next.prayer).isEqualTo(Prayer.DHUHR)
        assertThat(next.isFriday).isTrue()
        assertThat(Prayer.DHUHR.arabicNameOn(next.isFriday)).isEqualTo("الجمعة")
    }

    @Test
    fun `remaining minutes are rounded up`() {
        val dhuhr = today[Prayer.DHUHR]!!
        val now = dhuhr.minusSeconds(61)
        assertThat(NextPrayerResolver.resolve(now, today, tomorrow)!!.minutesRemaining).isEqualTo(2)
    }
}
