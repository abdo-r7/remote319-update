package com.noor.launcher.core.islamic

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Independent test oracle: NOAA Solar Calculator equations (Meeus-based spreadsheet published by
 * NOAA's Global Monitoring Laboratory). Deliberately written separately from the Adhan library so
 * the production engine is checked against a second implementation.
 */
object NoaaSolar {
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)

    private data class Sun(val declination: Double, val equationOfTimeMinutes: Double)

    private fun sun(instant: Instant): Sun {
        val jd = instant.toEpochMilli() / 86_400_000.0 + 2440587.5
        val jc = (jd - 2451545.0) / 36525.0
        val l0 = (280.46646 + jc * (36000.76983 + jc * 0.0003032)) % 360.0
        val m = 357.52911 + jc * (35999.05029 - 0.0001537 * jc)
        val e = 0.016708634 - jc * (0.000042037 + 0.0000001267 * jc)
        val c = sin(rad(m)) * (1.914602 - jc * (0.004817 + 0.000014 * jc)) +
            sin(rad(2 * m)) * (0.019993 - 0.000101 * jc) + sin(rad(3 * m)) * 0.000289
        val trueLong = l0 + c
        val appLong = trueLong - 0.00569 - 0.00478 * sin(rad(125.04 - 1934.136 * jc))
        val meanObliq = 23 + (26 + ((21.448 - jc * (46.815 + jc * (0.00059 - jc * 0.001813)))) / 60) / 60
        val obliqCorr = meanObliq + 0.00256 * cos(rad(125.04 - 1934.136 * jc))
        val decl = deg(asin(sin(rad(obliqCorr)) * sin(rad(appLong))))
        val y = tan(rad(obliqCorr / 2)).let { it * it }
        val eqTime = 4 * deg(
            y * sin(2 * rad(l0)) - 2 * e * sin(rad(m)) + 4 * e * y * sin(rad(m)) * cos(2 * rad(l0)) -
                0.5 * y * y * sin(4 * rad(l0)) - 1.25 * e * e * sin(2 * rad(m)),
        )
        return Sun(decl, eqTime)
    }

    /** Geometric solar elevation in degrees (no refraction) at [instant] for the given place. */
    fun elevation(instant: Instant, latitude: Double, longitude: Double): Double {
        val s = sun(instant)
        val utc = instant.atZone(ZoneOffset.UTC)
        val minutes = utc.hour * 60 + utc.minute + utc.second / 60.0
        val trueSolarTime = ((minutes + s.equationOfTimeMinutes + 4 * longitude) % 1440 + 1440) % 1440
        val hourAngle = if (trueSolarTime / 4 < 0) trueSolarTime / 4 + 180 else trueSolarTime / 4 - 180
        val cosZenith = sin(rad(latitude)) * sin(rad(s.declination)) +
            cos(rad(latitude)) * cos(rad(s.declination)) * cos(rad(hourAngle))
        return 90 - deg(acos(cosZenith.coerceIn(-1.0, 1.0)))
    }

    /** Solar noon (UTC) for a calendar date at the given longitude. */
    fun solarNoon(date: LocalDate, longitude: Double): Instant {
        var guess = date.atTime(12, 0).toInstant(ZoneOffset.UTC)
        repeat(3) {
            val eq = sun(guess).equationOfTimeMinutes
            val noonMinutes = 720 - 4 * longitude - eq
            guess = date.atStartOfDay().toInstant(ZoneOffset.UTC).plusMillis((noonMinutes * 60_000).toLong())
        }
        return guess
    }

    fun declinationAt(instant: Instant): Double = sun(instant).declination

    /** Solar altitude at which an object's shadow is [shadowFactor]× its length plus the noon shadow. */
    fun asrAltitude(latitude: Double, declination: Double, shadowFactor: Int): Double =
        deg(atan(1.0 / (shadowFactor + tan(rad(kotlin.math.abs(latitude - declination))))))
}
