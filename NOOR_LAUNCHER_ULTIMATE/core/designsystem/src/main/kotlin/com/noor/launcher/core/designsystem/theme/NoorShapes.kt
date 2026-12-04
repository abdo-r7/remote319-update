package com.noor.launcher.core.designsystem.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Rounded rectangle with *continuous* corners (curvature eases into the straight edges instead of
 * jumping, as on Apple hardware). [smoothing] 0 = circular arc, 0.6 = the NOOR default.
 * Geometry follows the published "Figma corner smoothing" construction.
 */
@Immutable
class ContinuousRoundedShape(private val radius: Dp, private val smoothing: Float = 0.6f) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val budget = min(size.width, size.height) / 2f
        val r = min(with(density) { radius.toPx() }, budget)
        if (r <= 0f) return Outline.Rectangle(size.toRect())
        val s = min(smoothing, max(0f, budget / r - 1f))
        val p = min((1 + s) * r, budget)
        val arcMeasure = 90f * (1 - s)
        val arcLen = sin(Math.toRadians(arcMeasure / 2.0)).toFloat() * r * sqrt(2f)
        val alpha = (90f - arcMeasure) / 2f
        val p3p4 = r * tan(Math.toRadians(alpha / 2.0)).toFloat()
        val beta = 45f * s
        val c = p3p4 * kotlin.math.cos(Math.toRadians(beta.toDouble())).toFloat()
        val d = c * tan(Math.toRadians(beta.toDouble())).toFloat()
        val b = (p - arcLen - c - d) / 3f
        val a = 2f * b
        val w = size.width
        val h = size.height
        val path = PathBuilder().apply {
            moveTo(w - p, 0f)
            // top-right
            curveToRelative(a, 0f, a + b, 0f, a + b + c, d)
            arcToRelative(r, r, 0f, false, true, arcLen, arcLen)
            curveToRelative(d, c, d, b + c, d, a + b + c)
            lineTo(w, h - p)
            // bottom-right
            curveToRelative(0f, a, 0f, a + b, -d, a + b + c)
            arcToRelative(r, r, 0f, false, true, -arcLen, arcLen)
            curveToRelative(-c, d, -(b + c), d, -(a + b + c), d)
            lineTo(p, h)
            // bottom-left
            curveToRelative(-a, 0f, -(a + b), 0f, -(a + b + c), -d)
            arcToRelative(r, r, 0f, false, true, -arcLen, -arcLen)
            curveToRelative(-d, -c, -d, -(b + c), -d, -(a + b + c))
            lineTo(0f, p)
            // top-left
            curveToRelative(0f, -a, 0f, -(a + b), d, -(a + b + c))
            arcToRelative(r, r, 0f, false, true, arcLen, -arcLen)
            curveToRelative(c, -d, b + c, -d, a + b + c, -d)
            close()
        }.nodes.toPath()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?) =
        other is ContinuousRoundedShape && other.radius == radius && other.smoothing == smoothing

    override fun hashCode() = 31 * radius.hashCode() + smoothing.hashCode()

    private fun Size.toRect() = androidx.compose.ui.geometry.Rect(0f, 0f, width, height)
}

object NoorShapes {
    val small: Shape = ContinuousRoundedShape(NoorRadius.sm)
    val medium: Shape = ContinuousRoundedShape(NoorRadius.md)
    val large: Shape = ContinuousRoundedShape(NoorRadius.lg)
    val extraLarge: Shape = ContinuousRoundedShape(NoorRadius.xl)
    val pill: CornerBasedShape = RoundedCornerShape(percent = 50)

    /** Bottom sheets: the top corners round, the bottom ones sit on the screen edge. */
    val sheet: Shape = RoundedCornerShape(topStart = NoorRadius.xl, topEnd = NoorRadius.xl)

    /** Material components need corner-based shapes; radii match the continuous ones. */
    internal val material = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(NoorRadius.sm),
        medium = RoundedCornerShape(NoorRadius.md),
        large = RoundedCornerShape(NoorRadius.lg),
        extraLarge = RoundedCornerShape(NoorRadius.xl),
    )
}
