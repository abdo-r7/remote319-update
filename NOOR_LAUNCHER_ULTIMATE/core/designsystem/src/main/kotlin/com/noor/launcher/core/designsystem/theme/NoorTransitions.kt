package com.noor.launcher.core.designsystem.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * The move between two pages of a stack: the new page fades in while drifting [PageShift] from the
 * end side, and the one it covers fades out drifting the other way; going back plays it the other
 * way. A short drift, not a whole-width slide: the page arrives without sweeping the screen. Every
 * NOOR page stack uses it (settings, privacy, the Islamic Center, alarms, spaces). With Reduce
 * Motion each spec is a snap, so the pages simply change.
 */
fun NoorMotion.pagePush(forward: Boolean, rtl: Boolean, density: Density): ContentTransform {
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val shift = with(density) { PageShift.roundToPx() }
    val enter = slideInHorizontally(pageEnter()) { sign * shift } + fadeIn(pageEnter())
    val exit = slideOutHorizontally(pageExit()) { -sign * shift } + fadeOut(pageExit())
    return enter togetherWith exit
}

/** How far a page drifts as it comes and goes. */
val PageShift = 10.dp
