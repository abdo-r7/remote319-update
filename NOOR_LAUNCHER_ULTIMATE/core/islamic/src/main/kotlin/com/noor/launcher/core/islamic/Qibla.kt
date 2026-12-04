package com.noor.launcher.core.islamic

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Great-circle direction and distance to the Kaaba. */
object Qibla {
    /** Kaaba, Masjid al-Haram, Makkah (WGS84). */
    const val KAABA_LATITUDE = 21.4225241
    const val KAABA_LONGITUDE = 39.8261818
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Initial bearing from true north, clockwise, in [0, 360). */
    fun bearing(latitude: Double, longitude: Double): Double {
        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LATITUDE)
        val dLambda = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** Haversine distance in kilometres. */
    fun distanceKm(latitude: Double, longitude: Double): Double {
        val phi1 = Math.toRadians(latitude)
        val phi2 = Math.toRadians(KAABA_LATITUDE)
        val dPhi = phi2 - phi1
        val dLambda = Math.toRadians(KAABA_LONGITUDE - longitude)
        val a = sin(dPhi / 2) * sin(dPhi / 2) + cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_RADIUS_KM * atan2(Math.sqrt(a), Math.sqrt(1 - a))
    }

    /** Signed smallest rotation (−180, 180] from [heading] to [target]. */
    fun delta(heading: Double, target: Double): Double {
        var d = (target - heading) % 360.0
        if (d <= -180.0) d += 360.0
        if (d > 180.0) d -= 360.0
        return d
    }
}
