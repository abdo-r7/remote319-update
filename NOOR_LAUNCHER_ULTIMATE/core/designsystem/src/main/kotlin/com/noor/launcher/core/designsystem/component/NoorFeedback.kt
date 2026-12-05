package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * NOOR's touch feedback, as on iOS: a soft highlight over what the finger presses, there at once and
 * fading once it lifts, in place of Material's ripple. Keyboard focus and a hovering pointer show a
 * lighter one, so the control in focus can always be seen. NoorTheme provides it to every clickable.
 */
@Immutable
internal class NoorHighlightIndication(private val color: Color, private val motion: NoorMotion) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode = HighlightNode(interactionSource, color, motion)

    override fun equals(other: Any?) = other is NoorHighlightIndication && other.color == color && other.motion == motion

    override fun hashCode() = 31 * color.hashCode() + motion.hashCode()
}

private class HighlightNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
    private val motion: NoorMotion,
) : Modifier.Node(), DrawModifierNode {

    private val level = Animatable(0f)
    private var presses = 0
    private var focused = false
    private var hovered = false
    private var change = 0

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses = (presses - 1).coerceAtLeast(0)
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    is HoverInteraction.Enter -> hovered = true
                    is HoverInteraction.Exit -> hovered = false
                    else -> return@collect
                }
                val target = when {
                    presses > 0 -> PRESSED_LEVEL
                    focused -> FOCUSED_LEVEL
                    hovered -> HOVERED_LEVEL
                    else -> 0f
                }
                val current = ++change
                if (target >= level.value) {
                    // On at once, even for a tap that lifts in the same frame.
                    level.snapTo(target)
                } else {
                    launch {
                        if (motion.reduced) {
                            // No fade with Reduce Motion, but a tap still shows for a moment.
                            delay(REDUCED_HOLD_MS)
                            if (current == change) level.snapTo(target)
                        } else {
                            level.animateTo(target, motion.release())
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val shown = level.value
        if (shown > 0f) drawRect(color, alpha = shown)
    }
}

/**
 * Shrinks a little while pressed and springs back once the finger lifts, the way a card or a button
 * answers on iOS. Pass the [interactionSource] of the clickable it belongs to.
 */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = PRESSED_SCALE): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = Noor.motion
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) motion.press() else motion.bouncySpring(),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** How far a pressed card or button shrinks: enough to feel, too little to shift the layout around it. */
const val PRESSED_SCALE = 0.98f

private const val PRESSED_LEVEL = 1f
private const val FOCUSED_LEVEL = 0.7f
private const val HOVERED_LEVEL = 0.5f
private const val REDUCED_HOLD_MS = 90L
