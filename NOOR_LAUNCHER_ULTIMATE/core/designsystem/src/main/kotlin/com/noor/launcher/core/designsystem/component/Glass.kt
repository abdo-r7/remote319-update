package com.noor.launcher.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorShapes

/**
 * The colours of one glass surface, top edge and bottom edge. [Modifier.glass] paints exactly
 * these layers, and ContrastTest composites the same values to check text on glass, so the two
 * cannot drift apart.
 */
@Immutable
internal data class GlassLayers(
    val body: Color,
    val sheenTop: Color,
    val sheenBottom: Color,
    val tintTop: Color?,
    val tintBottom: Color?,
) {
    companion object {
        /** The sheen is the glass colour, a little stronger at the top edge, fading downwards. */
        const val SHEEN_TOP = 1.0f
        const val SHEEN_BOTTOM = 0.55f

        /** The Islamic wash: faint at the top edge, almost gone at the bottom. */
        const val TINT_TOP = 0.08f
        const val TINT_BOTTOM = 0.02f

        fun of(colors: NoorColors, strong: Boolean, islamicTint: Boolean): GlassLayers {
            val base = if (strong) colors.glassStrong else colors.glass
            // The wash uses the deep Islamic tone: the bright one would lift the glass too far
            // for the third text level to stay readable (see ContrastTest).
            val tint = colors.islamicDeep.takeIf { islamicTint }
            return GlassLayers(
                body = colors.glassBody,
                sheenTop = base.copy(alpha = base.alpha * SHEEN_TOP),
                sheenBottom = base.copy(alpha = base.alpha * SHEEN_BOTTOM),
                tintTop = tint?.copy(alpha = TINT_TOP),
                tintBottom = tint?.copy(alpha = TINT_BOTTOM),
            )
        }
    }
}

/**
 * NOOR glass: a translucent layered fill. No real-time blur (RenderEffect blur re-renders every
 * frame and costs battery); depth comes from layering only.
 *
 * A surface is set apart by its tone, not by an outline. Only a [floating] surface, one that sits
 * above the content (the dock, the search field, the AI composer), gets a hairline edge, lit at the
 * top and fading towards the bottom.
 *
 * Text goes on normal glass. Strong glass is for icons (folders) and a lifted state.
 * [islamicTint] adds the faint Islamic wash used on the prayer and location cards.
 */
fun Modifier.glass(
    colors: NoorColors,
    shape: Shape = NoorShapes.large,
    strong: Boolean = false,
    islamicTint: Boolean = false,
    floating: Boolean = false,
): Modifier {
    val layers = GlassLayers.of(colors, strong, islamicTint)
    // Three cheap layers instead of a backdrop blur (no RenderEffect, no offscreen buffer):
    // a frosted navy body, a top-lit sheen, and an optional faint Islamic wash.
    val sheen = Brush.verticalGradient(listOf(layers.sheenTop, layers.sheenBottom))
    val tinted = if (layers.tintTop != null && layers.tintBottom != null) {
        Brush.verticalGradient(listOf(layers.tintTop, layers.tintBottom))
    } else {
        null
    }
    return this
        .clip(shape)
        .background(layers.body, shape)
        .background(sheen, shape)
        .then(if (tinted != null) Modifier.background(tinted, shape) else Modifier)
        .then(
            if (floating) {
                Modifier.border(FloatingEdgeWidth, Brush.verticalGradient(listOf(colors.glassBorderTop, colors.glassBorderBottom)), shape)
            } else {
                Modifier
            },
        )
}

/** The hairline round a floating surface. */
private val FloatingEdgeWidth = 1.dp

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = NoorShapes.large,
    strong: Boolean = false,
    islamicTint: Boolean = false,
    floating: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(Noor.colors, shape, strong, islamicTint, floating), content = content)
}
