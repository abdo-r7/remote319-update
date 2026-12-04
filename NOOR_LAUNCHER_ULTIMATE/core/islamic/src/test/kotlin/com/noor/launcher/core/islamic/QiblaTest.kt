package com.noor.launcher.core.islamic

import com.batoulapps.adhan.Coordinates
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class QiblaTest {

    @Test
    fun `bearing agrees with the adhan library for cities worldwide`() {
        val cities = listOf(
            30.0444 to 31.2357, // Cairo
            51.5074 to -0.1278, // London
            40.7128 to -74.0060, // New York
            -6.2088 to 106.8456, // Jakarta
            -33.8688 to 151.2093, // Sydney
            24.7136 to 46.6753, // Riyadh
        )
        for ((lat, lon) in cities) {
            val reference = com.batoulapps.adhan.Qibla(Coordinates(lat, lon)).direction
            assertThat(Qibla.bearing(lat, lon)).isWithin(0.05).of(reference)
        }
    }

    @Test
    fun `well known qibla directions`() {
        assertThat(Qibla.bearing(30.0444, 31.2357)).isWithin(0.5).of(136.1) // Cairo ≈ 136°
        assertThat(Qibla.bearing(51.5074, -0.1278)).isWithin(0.5).of(119.0) // London ≈ 119°
    }

    @Test
    fun `distance from cairo to makkah is about 1280 km`() {
        assertThat(Qibla.distanceKm(30.0444, 31.2357)).isWithin(20.0).of(1280.0)
    }

    @Test
    fun `delta takes the shortest rotation`() {
        assertThat(Qibla.delta(heading = 350.0, target = 10.0)).isWithin(1e-9).of(20.0)
        assertThat(Qibla.delta(heading = 10.0, target = 350.0)).isWithin(1e-9).of(-20.0)
        assertThat(Qibla.delta(heading = 0.0, target = 180.0)).isWithin(1e-9).of(180.0)
    }
}
