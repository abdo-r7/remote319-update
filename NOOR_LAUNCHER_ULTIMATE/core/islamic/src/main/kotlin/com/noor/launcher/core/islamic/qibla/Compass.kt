package com.noor.launcher.core.islamic.qibla

import com.noor.launcher.core.islamic.Qibla
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooths compass headings. Headings wrap at 360°, so they are averaged as unit vectors: a plain
 * average of 359° and 1° would point south.
 */
class HeadingSmoother(private val factor: Double = 0.18) {
    private var x = Double.NaN
    private var y = Double.NaN

    /** Feeds a heading (degrees from north) and returns the smoothed one in [0, 360). */
    fun add(degrees: Double): Double {
        val r = Math.toRadians(degrees)
        if (x.isNaN()) {
            x = cos(r)
            y = sin(r)
        } else {
            x += factor * (cos(r) - x)
            y += factor * (sin(r) - y)
        }
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun reset() {
        x = Double.NaN
        y = Double.NaN
    }
}

/**
 * Whether the phone points at the Qibla. Hysteresis keeps it from flickering at the edge: it turns
 * on within [enterDegrees] and off only beyond [exitDegrees].
 */
class QiblaAlignment(private val enterDegrees: Double = 3.0, private val exitDegrees: Double = 6.0) {
    var aligned: Boolean = false
        private set

    /** Returns true when this reading newly aligns (the moment to give a haptic tick). */
    fun update(heading: Double, qiblaBearing: Double): Boolean {
        val off = abs(Qibla.delta(heading, qiblaBearing))
        val was = aligned
        aligned = if (aligned) off <= exitDegrees else off <= enterDegrees
        return aligned && !was
    }
}

/** How much to trust the magnetometer, from Android's sensor accuracy. */
enum class CompassAccuracy { UNRELIABLE, LOW, MEDIUM, HIGH;

    /** Below medium the reading can be tens of degrees off: ask for calibration. */
    val needsCalibration: Boolean get() = this == UNRELIABLE || this == LOW
}
