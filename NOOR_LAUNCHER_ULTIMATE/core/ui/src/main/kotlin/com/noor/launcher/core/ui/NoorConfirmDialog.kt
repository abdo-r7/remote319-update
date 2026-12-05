package com.noor.launcher.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import com.noor.launcher.core.designsystem.component.NoorDangerButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing

/** Asks before something that cannot be undone from where the user is ([confirmLabel] does it). */
@Composable
fun NoorConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(NoorShapes.extraLarge)
                .background(Noor.colors.sheet)
                .padding(NoorSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        ) {
            Text(title, style = Noor.type.title, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(message, style = Noor.type.body, color = Noor.colors.textSecondary)
            Row(
                Modifier.fillMaxWidth().padding(top = NoorSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NoorSecondaryButton(dismissLabel, onClick = onDismiss)
                NoorDangerButton(confirmLabel, onClick = onConfirm)
            }
        }
    }
}
