package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** What NOOR AI's orb is showing. */
enum class OrbState { Idle, Listening, Thinking, Writing }

/**
 * NOOR AI's light: a sphere of NOOR's blues with an eight-pointed star (two squares, a motif of
 * Islamic geometry) inside it. While idle it holds still: it moves only to show what NOOR AI is
 * doing. It breathes and swells with the voice while it listens ([level], 0 to 1), and its star
 * turns and a ring runs round it while it thinks and writes. With Reduce Motion or Battery Saver it
 * holds still, as it does when not [animated] (a widget): a full ring shows thinking and writing,
 * and it still grows with the voice while it listens. The animation only redraws the orb; nothing
 * around it is recomposed.
 */
@Composable
fun NoorOrb(state: OrbState, modifier: Modifier = Modifier, level: Float = 0f, animated: Boolean = true) {
    val colors = Noor.colors
    val motion = Noor.motion
    val still = motion.reduced || !animated || state == OrbState.Idle
    val voice by animateFloatAsState(if (state == OrbState.Listening) level.coerceIn(0f, 1f) else 0f, motion.responsive(), label = "orbVoice")
    val breath: State<Float>
    val turn: State<Float>
    val sweep: State<Float>
    if (still) {
        breath = remember { mutableFloatStateOf(0.5f) }
        turn = remember { mutableFloatStateOf(0f) }
        sweep = remember { mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "orb")
        breath = transition.animateFloat(
            0f, 1f, infiniteRepeatable(tween(BREATH_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "orbBreath",
        )
        turn = transition.animateFloat(
            0f, 360f, infiniteRepeatable(tween(if (state == OrbState.Thinking) TURN_THINKING_MS else TURN_SLOW_MS, easing = LinearEasing)),
            label = "orbTurn",
        )
        sweep = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing)), label = "orbSweep")
    }
    val busy = state == OrbState.Thinking || state == OrbState.Writing
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        val swell = 1f + 0.05f * breath.value + 0.22f * voice
        val core = r * 0.6f * swell
        // The halo: NOOR's cyan fading into the night.
        drawCircle(
            Brush.radialGradient(listOf(colors.accentGlow.copy(alpha = 0.32f + 0.2f * voice), colors.accent.copy(alpha = 0.1f), Color.Transparent), c, r),
            radius = r, center = c,
        )
        // The sphere, lit from above at the start side.
        drawCircle(
            Brush.radialGradient(
                listOf(colors.accentGlow, colors.accent, NoorPalette.NavyRaised),
                center = c + Offset(-core * 0.35f, -core * 0.45f),
                radius = core * 1.6f,
            ),
            radius = core, center = c,
        )
        rotate(turn.value, c) { star(c, core * 0.64f, NoorPalette.PearlWhite.copy(alpha = 0.5f), core * 0.045f) }
        rotate(-turn.value / 2f, c) { star(c, core * 0.34f, NoorPalette.PearlWhite.copy(alpha = 0.34f), core * 0.03f) }
        // The light on its surface.
        drawCircle(
            Brush.radialGradient(
                listOf(NoorPalette.PearlWhite.copy(alpha = 0.55f), Color.Transparent),
                center = c + Offset(-core * 0.38f, -core * 0.5f),
                radius = core * 0.55f,
            ),
            radius = core * 0.55f, center = c + Offset(-core * 0.38f, -core * 0.5f),
        )
        if (busy) {
            val ring = core * 1.22f
            rotate(sweep.value, c) {
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, colors.accentGlow, Color.Transparent), c),
                    startAngle = 0f, sweepAngle = if (still) 360f else 300f, useCenter = false,
                    topLeft = c - Offset(ring, ring), size = Size(ring * 2, ring * 2),
                    style = Stroke(width = core * 0.06f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/** The eight-pointed star of two squares, centred on [c], with corners at [radius]. */
private fun DrawScope.star(c: Offset, radius: Float, color: Color, width: Float) {
    for (offset in listOf(0.0, PI / 4)) {
        val square = Path()
        for (i in 0 until 4) {
            val a = offset + i * PI / 2 - PI / 2
            val p = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
            if (i == 0) square.moveTo(p.x, p.y) else square.lineTo(p.x, p.y)
        }
        square.close()
        drawPath(square, color, style = Stroke(width = width, join = StrokeJoin.Round))
    }
}

/**
 * The voice as NOOR AI hears it: bars that rise with [level] (0 to 1), the middle ones most. They
 * follow the voice even with Reduce Motion, which only stops their idle shimmer.
 */
@Composable
fun NoorVoiceWave(level: Float, modifier: Modifier = Modifier, bars: Int = 5) {
    val colors = Noor.colors
    val motion = Noor.motion
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), motion.responsive(), label = "voiceLevel")
    val phase: State<Float> = if (motion.reduced) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "voice").animateFloat(
            0f, (2 * PI).toFloat(), infiniteRepeatable(tween(SHIMMER_MS, easing = LinearEasing)), label = "voicePhase",
        )
    }
    Canvas(modifier) {
        val slot = size.width / (bars * 2 - 1)
        val middle = (bars - 1) / 2f
        for (i in 0 until bars) {
            val weight = 1f - abs(i - middle) / (middle + 1f) * 0.6f
            val wobble = 0.5f + 0.5f * sin(phase.value + i * 1.3f)
            val h = size.height * (0.16f + 0.84f * shown * weight * (0.65f + 0.35f * wobble))
            drawRoundRect(
                Brush.verticalGradient(listOf(colors.accentGlow, colors.accent)),
                topLeft = Offset(i * 2 * slot, (size.height - h) / 2f),
                size = Size(slot, h),
                cornerRadius = CornerRadius(slot / 2f),
            )
        }
    }
}

private const val BREATH_MS = 2_800
private const val TURN_SLOW_MS = 48_000
private const val TURN_THINKING_MS = 4_800
private const val SWEEP_MS = 1_300
private const val SHIMMER_MS = 1_100
