package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.AsrMadhab
import com.noor.launcher.core.model.CustomAngles
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerOffsets
import com.noor.launcher.core.model.PrayerSettings
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class PrayerTimesCalculatorTest {

    private val calculator = PrayerTimesCalculator()

    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val makkah = PrayerLocation("مكة المكرمة", 21.4225, 39.8262, "Asia/Riyadh", LocationSource.CITY_LIST)
    private val jakarta = PrayerLocation("جاكرتا", -6.2088, 106.8456, "Asia/Jakarta", LocationSource.CITY_LIST)
    private val london = PrayerLocation("لندن", 51.5074, -0.1278, "Europe/London", LocationSource.CITY_LIST)
    private val cities = listOf(cairo, makkah, jakarta, london)
    private val dates = listOf("2026-12-03", "2026-03-20", "2026-06-21", "2026-09-23", "2027-01-15").map(LocalDate::parse)

    private fun egyptian() = PrayerSettings(method = PrayerMethod.EGYPTIAN)

    @Test
    fun `prayers are strictly ordered for every city and season`() {
        for (city in cities) for (date in dates) {
            val day = calculator.compute(date, city, egyptian()) ?: continue
            val ordered = Prayer.entries.map { day[it]!! }
            assertThat(ordered).isInStrictOrder()
            assertThat(ordered.first().toLocalDate()).isEqualTo(date)
        }
    }

    @Test
    fun `egyptian fajr and isha sit at the published 19_5 and 17_5 degree depressions`() {
        for (city in listOf(cairo, makkah, jakarta)) for (date in dates) {
            val day = calculator.compute(date, city, egyptian())!!
            val fajr = NoaaSolar.elevation(day[Prayer.FAJR]!!.toInstant(), city.latitude, city.longitude)
            val isha = NoaaSolar.elevation(day[Prayer.ISHA]!!.toInstant(), city.latitude, city.longitude)
            assertThat(fajr).isWithin(TOLERANCE_DEG).of(-19.5)
            assertThat(isha).isWithin(TOLERANCE_DEG).of(-17.5)
        }
    }

    @Test
    fun `sunrise and maghrib are at the standard horizon of minus 0_833 degrees`() {
        for (city in cities) for (date in dates) {
            val day = calculator.compute(date, city, egyptian())!!
            for (p in listOf(Prayer.SUNRISE, Prayer.MAGHRIB)) {
                val elevation = NoaaSolar.elevation(day[p]!!.toInstant(), city.latitude, city.longitude)
                assertThat(elevation).isWithin(TOLERANCE_DEG).of(-0.833)
            }
        }
    }

    @Test
    fun `dhuhr follows solar noon by the method's one-minute safety margin`() {
        for (city in cities) for (date in dates) {
            val day = calculator.compute(date, city, egyptian())!!
            val noon = NoaaSolar.solarNoon(date, city.longitude)
            val diffSeconds = Duration.between(noon, day[Prayer.DHUHR]!!.toInstant()).seconds
            assertThat(diffSeconds).isIn(0L..120L)
        }
    }

    @Test
    fun `asr matches the shadow ratio of each madhab`() {
        for (city in listOf(cairo, makkah, jakarta)) for (date in dates) {
            for ((madhab, factor) in listOf(AsrMadhab.STANDARD to 1, AsrMadhab.HANAFI to 2)) {
                val day = calculator.compute(date, city, egyptian().copy(madhab = madhab))!!
                val asr = day[Prayer.ASR]!!.toInstant()
                val noonDeclination = NoaaSolar.declinationAt(NoaaSolar.solarNoon(date, city.longitude))
                val expected = NoaaSolar.asrAltitude(city.latitude, noonDeclination, factor)
                val actual = NoaaSolar.elevation(asr, city.latitude, city.longitude)
                assertThat(actual).isWithin(TOLERANCE_DEG).of(expected)
            }
        }
    }

    @Test
    fun `hanafi asr is always later than the standard asr`() {
        for (city in cities) for (date in dates) {
            val standard = calculator.compute(date, city, egyptian())!![Prayer.ASR]!!
            val hanafi = calculator.compute(date, city, egyptian().copy(madhab = AsrMadhab.HANAFI))!![Prayer.ASR]!!
            assertThat(hanafi).isGreaterThan(standard)
        }
    }

    @Test
    fun `umm al-qura isha is maghrib plus 90 minutes, and plus 120 minutes during ramadan`() {
        val settings = PrayerSettings(method = PrayerMethod.UMM_AL_QURA)
        val normal = calculator.compute(LocalDate.parse("2026-12-03"), makkah, settings)!!
        // 1447-09-15 (Ramadan) = 2026-03-04 in the Umm al-Qura calendar.
        val ramadan = calculator.compute(LocalDate.parse("2026-03-04"), makkah, settings)!!
        assertThat(Duration.between(normal[Prayer.MAGHRIB], normal[Prayer.ISHA]).toMinutes()).isEqualTo(90)
        assertThat(Duration.between(ramadan[Prayer.MAGHRIB], ramadan[Prayer.ISHA]).toMinutes()).isEqualTo(120)
    }

    @Test
    fun `user offsets move each time by exactly the requested minutes`() {
        val date = LocalDate.parse("2026-12-03")
        val base = calculator.compute(date, cairo, egyptian())!!
        val offsets = PrayerOffsets(fajr = 2, sunrise = -1, dhuhr = 3, asr = 0, maghrib = 4, isha = -5)
        val shifted = calculator.compute(date, cairo, egyptian().copy(offsets = offsets))!!
        for (p in Prayer.entries) {
            assertThat(Duration.between(base[p], shifted[p]).toMinutes()).isEqualTo(offsets.of(p).toLong())
        }
    }

    @Test
    fun `custom isha interval places isha after maghrib`() {
        val settings = PrayerSettings(
            method = PrayerMethod.CUSTOM,
            customAngles = CustomAngles(fajrAngle = 18.0, ishaIntervalMinutes = 75),
        )
        val day = calculator.compute(LocalDate.parse("2026-12-03"), cairo, settings)!!
        assertThat(Duration.between(day[Prayer.MAGHRIB], day[Prayer.ISHA]).toMinutes()).isEqualTo(75)
        val fajr = NoaaSolar.elevation(day[Prayer.FAJR]!!.toInstant(), cairo.latitude, cairo.longitude)
        assertThat(fajr).isWithin(TOLERANCE_DEG).of(-18.0)
    }

    @Test
    fun `missing method falls back to the time-zone recommendation`() {
        val day = calculator.compute(LocalDate.parse("2026-12-03"), cairo, PrayerSettings(method = null))!!
        assertThat(day.method).isEqualTo(PrayerMethod.EGYPTIAN)
    }

    @Test
    fun `invalid time zone yields no times instead of guessed ones`() {
        val broken = cairo.copy(zoneId = "Mars/Olympus_Mons")
        assertThat(calculator.compute(LocalDate.parse("2026-12-03"), broken, egyptian())).isNull()
    }

    @Test
    fun `every method produces a complete ordered day for cairo`() {
        for (method in PrayerMethod.entries) {
            val day = calculator.compute(LocalDate.parse("2026-12-03"), cairo, PrayerSettings(method = method))
            assertThat(day).isNotNull()
            assertThat(Prayer.entries.map { day!![it]!! }).isInStrictOrder()
        }
    }

    private companion object {
        /** Times are rounded to the minute; the sun moves < 0.25° per minute at these latitudes. */
        const val TOLERANCE_DEG = 0.3
    }
}

