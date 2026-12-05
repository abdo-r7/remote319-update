package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes

/**
 * NOOR's dock: one floating capsule, a single quiet surface with a top-lit edge, whatever sits in it.
 * Its one state is [active]: while something dragged over it would drop into it, the capsule lifts a
 * tone and a short mark lights at its top edge, so the drop is announced by shape as well as colour.
 * The caller lays out the content (the home screen places its apps in slots).
 */
@Composable
fun NoorDock(modifier: Modifier = Modifier, active: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val colors = Noor.colors
    val lift by animateFloatAsState(if (active) 1f else 0f, Noor.motion.quick(), label = "dockLift")
    Box(
        modifier
            .glass(colors, NoorShapes.pill, floating = true)
            .drawWithContent {
                if (lift > 0f) drawRect(colors.pressHighlight, alpha = lift)
                drawContent()
                if (lift > 0f) {
                    val width = DockMarkWidth.toPx()
                    val height = DockMarkHeight.toPx()
                    drawRoundRect(
                        colors.accentGlow,
                        topLeft = Offset((size.width - width) / 2f, DockMarkInset.toPx()),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(height / 2f),
                        alpha = lift,
                    )
                }
            },
        content = content,
    )
}

private val DockMarkWidth = 28.dp
private val DockMarkHeight = 3.dp
private val DockMarkInset = 5.dp
