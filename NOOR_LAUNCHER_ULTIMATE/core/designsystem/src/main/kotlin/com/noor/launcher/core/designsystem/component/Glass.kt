package com.noor.launcher.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.Noor

/**
 * NOOR glass: a translucent layered fill plus a light-catching hairline border. No real-time blur
 * (RenderEffect blur re-renders every frame and costs battery); depth comes from layering only.
 */
fun Modifier.glass(
    colors: NoorColors,
    shape: Shape = NoorShapes.large,
    strong: Boolean = false,
    tint: Color? = null,
    borderWidth: Dp = 1.dp,
): Modifier {
    val base = if (strong) colors.glassStrong else colors.glass
    // Three cheap layers instead of a backdrop blur (no RenderEffect, no offscreen buffer):
    // a frosted navy body, a top-lit sheen, and an optional faint accent tint.
    val sheen = Brush.verticalGradient(listOf(base.copy(alpha = base.alpha * 1.25f), base.copy(alpha = base.alpha * 0.55f)))
    val tinted = tint?.let { Brush.verticalGradient(listOf(it.copy(alpha = 0.13f), it.copy(alpha = 0.02f))) }
    val border = Brush.verticalGradient(listOf(colors.glassBorderTop, colors.glassBorderBottom))
    return this
        .clip(shape)
        .background(colors.glassBody, shape)
        .background(sheen, shape)
        .then(if (tinted != null) Modifier.background(tinted, shape) else Modifier)
        .border(borderWidth, border, shape)
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = NoorShapes.large,
    strong: Boolean = false,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(Noor.colors, shape, strong, tint), content = content)
}
