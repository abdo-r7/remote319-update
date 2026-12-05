package com.noor.launcher.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing

/**
 * Asks before something that cannot be undone from where the user is ([confirmLabel] does it), as an
 * iOS alert does: the question centred, then the two answers under a hairline, side by side, or one
 * above the other when either is too long to share the width (the way out then last). The answer
 * that destroys is in red; the way out is in NOOR's blue. A press lights the answer under the finger.
 */
@Composable
fun NoorConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Sized here rather than by the platform, so the alert keeps its narrow, centred shape.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val colors = Noor.colors
        Column(
            Modifier
                .padding(horizontal = NoorSpacing.xxl)
                .widthIn(max = AlertMaxWidth)
                .fillMaxWidth()
                .clip(NoorShapes.large)
                .background(colors.sheet),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    title,
                    style = Noor.type.titleSmall,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(message, style = Noor.type.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
            }
            AlertActions(
                dismissLabel = dismissLabel,
                onDismiss = onDismiss,
                confirmLabel = confirmLabel,
                onConfirm = onConfirm,
                hairline = colors.divider,
            )
        }
    }
}

@Composable
private fun AlertActions(
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    hairline: Color,
) {
    val colors = Noor.colors
    val style = Noor.type.titleSmall
    val measurer = rememberTextMeasurer()
    val line = with(LocalDensity.current) { 1.toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = with(LocalDensity.current) { ((maxWidth - line) / 2 - NoorSpacing.md * 2).roundToPx() }
        val sideBySide = listOf(dismissLabel, confirmLabel).all { label ->
            measurer.measure(label, style, softWrap = false, maxLines = 1).size.width <= room
        }
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(line).background(hairline))
            if (sideBySide) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    AlertAction(dismissLabel, colors.accentGlow, Modifier.weight(1f), onDismiss)
                    Box(Modifier.fillMaxHeight().width(line).background(hairline))
                    AlertAction(confirmLabel, colors.danger, Modifier.weight(1f), onConfirm)
                }
            } else {
                AlertAction(confirmLabel, colors.danger, Modifier.fillMaxWidth(), onConfirm)
                Box(Modifier.fillMaxWidth().height(line).background(hairline))
                AlertAction(dismissLabel, colors.accentGlow, Modifier.fillMaxWidth(), onDismiss)
            }
        }
    }
}

@Composable
private fun AlertAction(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = ActionHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Noor.type.titleSmall, color = color, textAlign = TextAlign.Center)
    }
}

/** About the width of an iOS alert, a little wider for Arabic. */
private val AlertMaxWidth = 300.dp

/** Taller than the 48 dp touch target, as an alert's answers are. */
private val ActionHeight = 52.dp
