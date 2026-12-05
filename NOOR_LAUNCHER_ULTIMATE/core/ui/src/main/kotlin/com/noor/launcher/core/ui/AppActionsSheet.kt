package com.noor.launcher.core.ui

import android.app.ActivityOptions
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LauncherApp

@Immutable
data class SheetAction(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Long-press menu for an app: header with icon and name, the app's own shortcuts (when Android
 * shows them to NOOR), then real actions only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionsSheet(
    app: LauncherApp,
    actions: List<SheetAction>,
    onDismiss: () -> Unit,
    shortcuts: List<AppShortcut> = emptyList(),
    onShortcut: (AppShortcut) -> Unit = {},
) {
    NoorBottomSheet(onDismiss) {
        SheetAppHeader(app)
        if (shortcuts.isNotEmpty()) {
            Column(
                Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large),
            ) {
                shortcuts.forEachIndexed { index, shortcut ->
                    if (index > 0) GroupDivider()
                    ShortcutRow(shortcut) { onDismiss(); onShortcut(shortcut) }
                }
            }
            Spacer(Modifier.size(NoorSpacing.md))
        }
        Column(
            Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large),
        ) {
            actions.forEachIndexed { index, action ->
                if (index > 0) GroupDivider()
                ActionRow(action) { onDismiss(); action.onClick() }
            }
        }
        Spacer(Modifier.size(NoorSpacing.xl))
    }
}

@Composable
private fun ShortcutRow(shortcut: AppShortcut, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        ShortcutIcon(shortcut, 26.dp)
        Text(shortcut.menuLabel, style = Noor.type.body, color = Noor.colors.textPrimary, maxLines = 2)
    }
}

/** The app's icon, name and package at the top of a sheet about it. */
@Composable
internal fun SheetAppHeader(app: LauncherApp) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.key, 52.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            Text(app.packageName, style = Noor.type.caption, color = Noor.colors.textTertiary, maxLines = 1)
        }
    }
}

@Composable
private fun ActionRow(action: SheetAction, onClick: () -> Unit) {
    val color = if (action.destructive) Noor.colors.danger else Noor.colors.textPrimary
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        Icon(action.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(action.label, style = Noor.type.body, color = color)
    }
}

/** NOOR-styled modal sheet (back and swipe-down dismiss, accessible). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoorBottomSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = FullHeightSheet),
        containerColor = Noor.colors.sheet,
        contentColor = Noor.colors.textPrimary,
        scrimColor = Noor.colors.scrim,
        shape = NoorShapes.sheet,
    ) {
        Column(Modifier.navigationBarsPadding()) { content() }
    }
}

/** A NOOR sheet opens straight to its full height: no half-open step on the way. */
@OptIn(ExperimentalMaterial3Api::class)
private val FullHeightSheet = setOf(SheetValue.Hidden, SheetValue.Expanded)

/** Mutable holder for an element's window bounds; read only inside click handlers. */
class BoundsHolder {
    var rect: Rect? = null
}

/** The clip-reveal launch animation from the tapped icon. */
fun launchOptions(view: View, bounds: Rect?): Bundle? {
    val b = bounds ?: return null
    return ActivityOptions.makeClipRevealAnimation(
        view, b.left.toInt(), b.top.toInt(), b.width.toInt(), b.height.toInt(),
    ).toBundle()
}

fun Rect.toAndroidRect(): android.graphics.Rect =
    android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
