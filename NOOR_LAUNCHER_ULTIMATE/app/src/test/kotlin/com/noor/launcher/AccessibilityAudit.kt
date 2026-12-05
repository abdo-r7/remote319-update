package com.noor.launcher

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.google.common.truth.Truth.assertWithMessage
import kotlin.math.roundToInt

/**
 * Android's accessibility rules for what a screen shows: every control a finger or TalkBack can
 * reach says what it is (in its own words or a description), and its touch area is at least 48 dp
 * each way, the minimum Android and Material set.
 */
internal fun ComposeContentTestRule.assertAccessible(screen: String) {
    waitForIdle()
    val problems = onAllNodes(hasClickAction() or isToggleable() or hasSetTextAction())
        .fetchSemanticsNodes(atLeastOneRootRequired = false)
        .mapNotNull { problem(it) }
    assertWithMessage("$screen: controls without a name, or smaller than ${MIN_DP.toInt()} dp").that(problems).isEmpty()
}

private fun ComposeContentTestRule.problem(node: SemanticsNode): String? {
    val config = node.config
    if (SemanticsProperties.HideFromAccessibility in config) return null
    if (node.boundsInRoot.width <= 0f || node.boundsInRoot.height <= 0f) return null // scrolled out of sight
    val name = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
        ?: config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() }
        ?: config.getOrNull(SemanticsProperties.EditableText)?.text?.takeIf { it.isNotBlank() }
    // Part of it scrolled out of sight: its size is checked once it is scrolled in.
    val clipped = node.boundsInRoot.width < node.size.width - 1f || node.boundsInRoot.height < node.size.height - 1f
    // The node's own size, or the larger touch area Compose gives a small control.
    val width = with(density) { maxOf(node.size.width.toFloat(), node.touchBoundsInRoot.width).toDp().value }
    val height = with(density) { maxOf(node.size.height.toFloat(), node.touchBoundsInRoot.height).toDp().value }
    val issues = buildList {
        if (name == null) add("no name")
        if (!clipped && (width < MIN_DP - 0.5f || height < MIN_DP - 0.5f)) add("${width.roundToInt()}×${height.roundToInt()} dp")
    }
    return if (issues.isEmpty()) null else "${name ?: "(unnamed)"} at ${node.boundsInRoot}: ${issues.joinToString()}"
}

private const val MIN_DP = 48f
