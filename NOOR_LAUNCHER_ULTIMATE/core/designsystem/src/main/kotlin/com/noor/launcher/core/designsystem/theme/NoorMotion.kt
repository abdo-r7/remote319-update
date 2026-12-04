package com.noor.launcher.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion tokens. When [reduced] is true (user setting, Battery Saver or system animations off)
 * every spec collapses to an instant snap: performance and comfort beat decoration.
 */
@Immutable
data class NoorMotion(val reduced: Boolean = false) {
    fun <T> quick(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_QUICK, easing = EaseOutQuint)
    fun <T> standard(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_STANDARD, easing = EaseOutQuint)
    fun <T> emphasized(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_EMPHASIZED, easing = EaseInOutCubic)
    fun <T> gentleSpring(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> bouncySpring(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)

    companion object {
        const val DURATION_QUICK = 140
        const val DURATION_STANDARD = 240
        const val DURATION_EMPHASIZED = 360
        val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        val EaseInOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    }
}

val LocalNoorMotion = staticCompositionLocalOf { NoorMotion() }
