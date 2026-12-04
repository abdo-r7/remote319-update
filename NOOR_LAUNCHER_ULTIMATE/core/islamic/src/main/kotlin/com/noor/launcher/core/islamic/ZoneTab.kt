package com.noor.launcher.core.islamic

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One row of tzdata's `zone.tab`: a country, the zone's principal location and the zone id. */
data class ZoneTabEntry(val countryCode: String, val latitude: Double, val longitude: Double, val zoneId: String)

/**
 * Parser for the IANA time zone database `zone.tab` (public domain). Coordinates are ISO 6709:
 * `±DDMM±DDDMM` or `±DDMMSS±DDDMMSS`.
 */
object ZoneTab {

    fun parse(text: String): List<ZoneTabEntry> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { line ->
            val cols = line.split('\t')
            if (cols.size < 3) return@mapNotNull null
            val (lat, lon) = parseCoordinates(cols[1]) ?: return@mapNotNull null
            ZoneTabEntry(cols[0], lat, lon, cols[2])
        }
        .toList()

    fun parseCoordinates(iso6709: String): Pair<Double, Double>? {
        val split = iso6709.indexOfAny(charArrayOf('+', '-'), startIndex = 1)
        if (split <= 0) return null
        val lat = parseComponent(iso6709.substring(0, split), degreeDigits = 2) ?: return null
        val lon = parseComponent(iso6709.substring(split), degreeDigits = 3) ?: return null
        return lat to lon
    }

    private fun parseComponent(value: String, degreeDigits: Int): Double? {
        val sign = when (value.firstOrNull()) { '+' -> 1.0; '-' -> -1.0; else -> return null }
        val digits = value.substring(1)
        if (!digits.all(Char::isDigit)) return null
        val degrees = digits.take(degreeDigits).toIntOrNull() ?: return null
        val minutes = digits.drop(degreeDigits).take(2).toIntOrNull() ?: return null
        val seconds = digits.drop(degreeDigits + 2).take(2).ifEmpty { "0" }.toIntOrNull() ?: return null
        if (minutes >= 60 || seconds >= 60) return null
        return sign * (degrees + minutes / 60.0 + seconds / 3600.0)
    }

    /** Great-circle distance (haversine, mean Earth radius 6371.0088 km). */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * 6371.0088 * asin(sqrt(a))
    }
}
