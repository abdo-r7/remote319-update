package com.noor.launcher.core.data.controls

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The eye sees a step at the dark end of the brightness range far more than one at the bright
 * end, so a slider that moved the level in equal steps would spend most of its travel on the
 * glare. Android's own slider (AOSP SettingsLib, BrightnessUtils) maps its position through the
 * HLG transfer curve, normalised to 0..12; NOOR's slider uses the same curve, so the same position
 * gives the same light on both.
 */
object BrightnessCurve {
    private const val R = 0.5f
    private const val A = 0.17883277f
    private const val B = 0.28466892f
    private const val C = 0.55991073f
    private const val HLG_MAX = 12f

    /** The slider position (0..1) of brightness [level] in [min]..[max]. */
    fun position(level: Int, min: Int = Brightness.MIN_LEVEL, max: Int = Brightness.MAX_LEVEL): Float {
        if (max <= min) return 0f
        val linear = ((level - min).toFloat() / (max - min)).coerceIn(0f, 1f) * HLG_MAX
        val position = if (linear <= 1f) sqrt(linear) * R else A * ln(linear - B) + C
        return position.coerceIn(0f, 1f)
    }

    /** The brightness level in [min]..[max] at slider [position] (0..1). */
    fun level(position: Float, min: Int = Brightness.MIN_LEVEL, max: Int = Brightness.MAX_LEVEL): Int {
        if (max <= min) return min
        val p = position.coerceIn(0f, 1f)
        val linear = if (p <= R) (p / R) * (p / R) else exp((p - C) / A) + B
        return (min + (max - min) * (linear / HLG_MAX)).roundToInt().coerceIn(min, max)
    }
}
