package com.noor.launcher.core.designsystem.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * The move between two pages of a stack, as on iOS: the new page comes in from the end side while
 * the one it covers drifts back a little; going back plays it the other way. Every NOOR page stack
 * uses it (settings, privacy, the Islamic Center, alarms, spaces). With Reduce Motion each spec is a
 * snap, so the pages simply change.
 */
fun NoorMotion.pagePush(forward: Boolean, rtl: Boolean): ContentTransform {
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val enter = slideInHorizontally(emphasized()) { width -> sign * width / 3 } + fadeIn(standard())
    val exit = slideOutHorizontally(emphasized()) { width -> -sign * width / 8 } + fadeOut(quick())
    return enter togetherWith exit
}
