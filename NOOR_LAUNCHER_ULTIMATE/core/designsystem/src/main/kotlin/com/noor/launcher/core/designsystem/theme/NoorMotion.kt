package com.noor.launcher.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Motion tokens. When [reduced] is true (user setting, Battery Saver or system animations off)
 * every spec collapses to an instant snap: performance and comfort beat decoration.
 *
 * There is no looping spec: nothing in NOOR moves for decoration alone. What animates on its own
 * explains a state while it lasts (NOOR AI listening or thinking), and stops with it.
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

    /** Items gliding to new places while the home is edited, with a slight settle. */
    fun <T> settle(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)

    /** A fast, unbouncy answer to the finger: an icon lifting, or growing under a drop. */
    fun <T> responsive(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(stiffness = Spring.StiffnessMedium)

    /** A touch highlight fading once the finger lifts (it comes on at once, as on iOS). */
    fun <T> release(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_RELEASE, easing = EaseOutQuint)

    /** A card or button giving under the finger: short, so the press is felt at once. */
    fun <T> press(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_PRESS, easing = EaseOutQuint)

    /** A page arriving in a stack: a fade with a short drift ([pagePush]). */
    fun <T> pageEnter(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_PAGE_ENTER, easing = EaseOutQuint)

    /** The page it covers, leaving: a little quicker, so the two never compete. */
    fun <T> pageExit(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(DURATION_PAGE_EXIT, easing = EaseOutQuint)

    companion object {
        const val DURATION_QUICK = 140
        const val DURATION_STANDARD = 240
        const val DURATION_EMPHASIZED = 360
        const val DURATION_RELEASE = 260
        const val DURATION_PRESS = 100
        const val DURATION_PAGE_ENTER = 220
        const val DURATION_PAGE_EXIT = 180
        val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        val EaseInOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    }
}

val LocalNoorMotion = staticCompositionLocalOf { NoorMotion() }
