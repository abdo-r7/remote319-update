package com.noor.launcher.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.GestureAction

/**
 * The name of a gesture action, for actions other than [GestureAction.LaunchApp] (which names
 * its app: see [gestureActionLabel]).
 */
@StringRes
fun GestureAction.labelRes(): Int = when (this) {
    GestureAction.None -> R.string.gesture_action_none
    GestureAction.OpenAppLibrary -> R.string.gesture_action_app_library
    GestureAction.OpenSearch -> R.string.gesture_action_search
    GestureAction.OpenSmartTools -> R.string.gesture_action_smart_tools
    GestureAction.OpenNoorAi -> R.string.gesture_action_noor_ai
    GestureAction.OpenNotifications -> R.string.gesture_action_notifications
    GestureAction.OpenQuickSettings -> R.string.gesture_action_quick_settings
    GestureAction.LockScreen -> R.string.gesture_action_lock_screen
    GestureAction.HomeCustomization -> R.string.gesture_action_customize
    GestureAction.PageOverview -> R.string.gesture_action_page_overview
    GestureAction.OpenNoorSettings -> R.string.gesture_action_noor_settings
    is GestureAction.LaunchApp -> R.string.gesture_action_launch_app
    GestureAction.OpenIslamicCenter -> R.string.gesture_action_islamic_center
    GestureAction.OpenQibla -> R.string.gesture_action_qibla
    GestureAction.OpenNightScreen -> R.string.gesture_action_night_screen
    // These arrive with their features in later phases. Until then they are never offered, and a
    // stored one reads back as the gesture's default (SettingsDataSource), so none is ever shown.
    GestureAction.OpenControlCenter, GestureAction.ToggleFlashlight -> R.string.gesture_action_none
}

/** How the settings and the home screen name a gesture's action; [appLabel] is null for an app that is gone. */
@Composable
fun gestureActionLabel(action: GestureAction, appLabel: String? = null): String = when (action) {
    is GestureAction.LaunchApp ->
        if (appLabel != null) stringResource(R.string.gesture_action_launch_named, appLabel) else stringResource(R.string.gesture_action_app_missing)
    else -> stringResource(action.labelRes())
}

/**
 * What NOOR's optional gesture service does and does not do. Shown before the user goes to
 * Android's settings, where Android has only a general warning for every accessibility service.
 */
@Composable
fun GestureServiceExplanation(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        ExplanationPoint(NoorIcons.Gesture, stringResource(R.string.gesture_service_point_does))
        ExplanationPoint(NoorIcons.EyeOff, stringResource(R.string.gesture_service_point_never))
        ExplanationPoint(NoorIcons.Shield, stringResource(R.string.gesture_service_point_warning))
        ExplanationPoint(NoorIcons.Settings, stringResource(R.string.gesture_service_point_off))
    }
}

/** How to turn the service on, Android's restriction on apps installed from an APK file included. */
@Composable
fun GestureServiceSteps(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        Text(stringResource(R.string.gesture_service_steps), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        Text(stringResource(R.string.gesture_service_restricted), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
    }
}

@Composable
private fun ExplanationPoint(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Text(text, style = Noor.type.bodySmall, color = Noor.colors.textPrimary)
    }
}

/**
 * Offered when a gesture needs NOOR's gesture service and it is off: what the service is, how to
 * turn it on, and the way to Android's settings. [reason] names what the gesture was meant to do.
 */
@Composable
fun GestureServiceSheet(
    reason: String?,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    NoorBottomSheet(onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NoorSpacing.xl)
                .padding(bottom = NoorSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        ) {
            Text(
                stringResource(R.string.gesture_service_title),
                style = Noor.type.title,
                color = Noor.colors.textPrimary,
                modifier = Modifier.padding(top = NoorSpacing.sm).semantics { heading() },
            )
            if (reason != null) {
                Text(stringResource(R.string.gesture_service_needed, reason), style = Noor.type.body, color = Noor.colors.textPrimary)
            }
            GestureServiceExplanation()
            GestureServiceSteps()
            NoorPrimaryButton(
                stringResource(R.string.gesture_service_open_settings),
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.fillMaxWidth(),
                icon = NoorIcons.Settings,
            )
            NoorSecondaryButton(
                stringResource(R.string.menu_app_info),
                onClick = onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
                icon = NoorIcons.Info,
            )
        }
    }
}
