package com.noor.launcher.core.data.apps

import android.graphics.Path
import com.noor.launcher.core.model.IconShape
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Icon mask geometry. Returns `null` for [IconShape.SYSTEM_DEFAULT] (use the device mask). */
object IconShapes {

    fun path(shape: IconShape, size: Float): Path? = when (shape) {
        IconShape.SYSTEM_DEFAULT -> null
        IconShape.CIRCLE -> Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) }
        IconShape.ROUNDED_SQUARE -> Path().apply {
            val r = size * 0.24f
            addRoundRect(0f, 0f, size, size, r, r, Path.Direction.CW)
        }
        IconShape.TEARDROP -> Path().apply {
            val r = size / 2f
            val s = size * 0.16f
            // Rounded everywhere except a softer, tighter bottom-end corner.
            addRoundRect(0f, 0f, size, size, floatArrayOf(r, r, r, r, s, s, r, r), Path.Direction.CW)
        }
        IconShape.SQUIRCLE -> superellipse(size, exponent = 5.0)
    }

    /** |x|^n + |y|^n = 1 sampled densely: the continuous-curvature "squircle". */
    fun superellipse(size: Float, exponent: Double, samples: Int = 96): Path {
        val half = size / 2.0
        val path = Path()
        for (i in 0 until samples) {
            val t = 2 * Math.PI * i / samples
            val c = cos(t)
            val s = sin(t)
            val x = half + half * sign(c) * abs(c).pow(2.0 / exponent)
            val y = half + half * sign(s) * abs(s).pow(2.0 / exponent)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat()) else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return path
    }
}
