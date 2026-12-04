package com.noor.launcher.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.gestureActionLabel

/** The settings name of each home gesture. */
@StringRes
internal fun HomeGesture.nameRes(): Int = when (this) {
    HomeGesture.SWIPE_UP -> R.string.gesture_swipe_up
    HomeGesture.SWIPE_DOWN -> R.string.gesture_swipe_down
    HomeGesture.TWO_FINGER_SWIPE_DOWN -> R.string.gesture_two_finger_down
    HomeGesture.DOUBLE_TAP -> R.string.gesture_double_tap
    HomeGesture.LONG_PRESS -> R.string.gesture_long_press
    HomeGesture.PINCH_IN -> R.string.gesture_pinch
    HomeGesture.EDGE_SWIPE_RIGHT -> R.string.gesture_edge_right
    HomeGesture.EDGE_SWIPE_LEFT -> R.string.gesture_edge_left
}

/**
 * How to make the gesture. The sideways ones are named by the finger; where the pages end for
 * that finger follows the direction of writing.
 */
@StringRes
internal fun HomeGesture.howRes(rtl: Boolean): Int = when (this) {
    HomeGesture.SWIPE_UP -> R.string.gesture_swipe_up_how
    HomeGesture.SWIPE_DOWN -> R.string.gesture_swipe_down_how
    HomeGesture.TWO_FINGER_SWIPE_DOWN -> R.string.gesture_two_finger_down_how
    HomeGesture.DOUBLE_TAP -> R.string.gesture_double_tap_how
    HomeGesture.LONG_PRESS -> R.string.gesture_long_press_how
    HomeGesture.PINCH_IN -> R.string.gesture_pinch_how
    HomeGesture.EDGE_SWIPE_RIGHT -> if (rtl) R.string.gesture_edge_right_how_rtl else R.string.gesture_edge_right_how_ltr
    HomeGesture.EDGE_SWIPE_LEFT -> if (rtl) R.string.gesture_edge_left_how_rtl else R.string.gesture_edge_left_how_ltr
}

/** An action's name; a chosen app by its label (or as gone, when it is no longer installed). */
@Composable
private fun actionName(action: GestureAction, labels: Map<AppKey, String>): String =
    gestureActionLabel(action, (action as? GestureAction.LaunchApp)?.let { labels[it.app] })

/** Every home gesture with what it does, NOOR's optional gesture service, and touch feedback. */
@Composable
internal fun GesturesPage(
    state: SettingsUiState,
    onGesture: (HomeGesture) -> Unit,
    onTurnOnService: () -> Unit,
    onTurnOffService: () -> Unit,
    update: ((NoorSettings) -> NoorSettings) -> Unit,
) {
    val gestures = state.settings.gestures
    val labels = remember(state.apps) { state.apps.associate { it.key to it.label } }
    SettingsList {
        item { SectionHeader(stringResource(R.string.gestures_section_home)) }
        item {
            GlassGroup {
                HomeGesture.entries.forEachIndexed { i, gesture ->
                    if (i > 0) GroupDivider()
                    NavigationRow(
                        title = stringResource(gesture.nameRes()),
                        subtitle = actionName(gestures.actionFor(gesture), labels),
                        onClick = { onGesture(gesture) },
                    )
                }
            }
        }
        item { SectionHeader(stringResource(R.string.gestures_section_service)) }
        item {
            GlassGroup {
                ServiceStatusRow(state.gestureServiceOn)
                GroupDivider()
                if (state.gestureServiceOn) {
                    NavigationRow(
                        stringResource(UiR.string.gesture_service_turn_off),
                        subtitle = stringResource(R.string.gestures_service_turn_off_sub),
                        onClick = onTurnOffService,
                    )
                } else {
                    NavigationRow(
                        stringResource(R.string.gestures_service_turn_on),
                        subtitle = stringResource(R.string.gestures_service_turn_on_sub),
                        onClick = onTurnOnService,
                    )
                }
            }
        }
        item {
            val neededBy = HomeGesture.entries.filter { gestures.actionFor(it).needsGestureService }
            val separator = stringResource(R.string.gestures_list_separator)
            val names = neededBy.map { stringResource(it.nameRes()) }.joinToString(separator)
            Note(if (neededBy.isEmpty()) stringResource(R.string.gestures_service_not_needed) else stringResource(R.string.gestures_service_needed_by, names))
        }
        item { SectionHeader(stringResource(R.string.gestures_section_touch)) }
        item {
            GlassGroup {
                ToggleRow(
                    stringResource(R.string.gestures_haptics),
                    gestures.haptics,
                    { on -> update { it.copy(gestures = it.gestures.copy(haptics = on)) } },
                    subtitle = stringResource(R.string.gestures_haptics_sub),
                )
            }
        }
        item { Note(stringResource(R.string.gestures_system_note)) }
    }
}

/** Whether Android has the service on; Android's settings are where it is switched. */
@Composable
private fun ServiceStatusRow(on: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(NoorShapes.small).background(Noor.colors.accentGlow.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(NoorIcons.Gesture, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        }
        Spacer(Modifier.width(NoorSpacing.md))
        Text(stringResource(UiR.string.gesture_service_title), style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        Box(Modifier.size(8.dp).clip(NoorShapes.pill).background(if (on) Noor.colors.accentGlow else Noor.colors.textTertiary))
        Spacer(Modifier.width(NoorSpacing.sm))
        Text(
            stringResource(if (on) UiR.string.gesture_service_on else UiR.string.gesture_service_off),
            style = Noor.type.bodySmall,
            color = if (on) Noor.colors.textPrimary else Noor.colors.textSecondary,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text, style = Noor.type.caption, color = Noor.colors.textTertiary,
        modifier = Modifier.padding(horizontal = NoorSpacing.xl).padding(top = NoorSpacing.sm),
    )
}

/** What one gesture does: NOOR's actions, or an app. */
@Composable
internal fun GestureActionPage(
    state: SettingsUiState,
    gesture: HomeGesture,
    onChoose: (GestureAction) -> Unit,
    onChooseApp: () -> Unit,
) {
    val current = state.settings.gestures.actionFor(gesture)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val labels = remember(state.apps) { state.apps.associate { it.key to it.label } }
    SettingsList {
        item { Note(stringResource(gesture.howRes(rtl))) }
        item { SectionHeader(stringResource(R.string.gestures_section_actions)) }
        item {
            GlassGroup {
                GestureAction.offered.forEachIndexed { i, action ->
                    if (i > 0) GroupDivider()
                    ChoiceRow(
                        title = gestureActionLabel(action),
                        selected = current == action,
                        onSelect = { onChoose(action) },
                        subtitle = if (action.needsGestureService) {
                            stringResource(if (state.gestureServiceOn) R.string.gestures_needs_service else R.string.gestures_needs_service_off)
                        } else {
                            null
                        },
                    )
                }
                GroupDivider()
                NavigationRow(
                    title = stringResource(UiR.string.gesture_action_launch_app),
                    subtitle = (current as? GestureAction.LaunchApp)?.let { actionName(it, labels) },
                    icon = if (current is GestureAction.LaunchApp) NoorIcons.Check else null,
                    onClick = onChooseApp,
                )
            }
        }
    }
}

/** Picks the app a gesture opens. Apps hidden from NOOR are not offered. */
@Composable
internal fun GestureAppPage(state: SettingsUiState, onChoose: (LauncherApp) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val hidden = remember(state.hiddenApps) { state.hiddenApps.mapTo(HashSet()) { it.key } }
    val shown = remember(state.apps, hidden, query) {
        val wanted = ArabicText.normalize(query)
        state.apps.filter { it.key !in hidden && (wanted.isBlank() || ArabicText.normalize(it.label).contains(wanted)) }
    }
    Column(Modifier.fillMaxSize()) {
        SearchBox(query, { query = it }, stringResource(R.string.gestures_app_search_hint))
        if (shown.isEmpty()) {
            Note(stringResource(R.string.gestures_no_apps))
        } else {
            SettingsList {
                items(shown, key = { it.key.toString() }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable(role = Role.Button, onClick = { onChoose(app) })
                            .padding(horizontal = NoorSpacing.xl),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.key, 40.dp)
                        Spacer(Modifier.width(NoorSpacing.md))
                        Text(app.label, style = Noor.type.body, color = Noor.colors.textPrimary)
                    }
                }
            }
        }
    }
}
