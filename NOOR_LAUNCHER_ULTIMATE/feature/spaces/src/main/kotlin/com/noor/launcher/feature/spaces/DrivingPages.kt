package com.noor.launcher.feature.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.use24HourClock

/**
 * Driving mode: the time, the next prayer and big buttons for what a driver needs, all within a
 * thumb's reach. Every button opens an app the user has (behind NOOR's lock when it is locked);
 * a button with no app yet asks the user to pick one instead of doing nothing.
 */
@Composable
internal fun DrivingPage(
    state: SpacesUiState,
    onClose: () -> Unit,
    onSetup: () -> Unit,
    onPick: (DrivingSlot) -> Unit,
    actions: SpacesActions,
) {
    val colors = Noor.colors
    KeepScreenOn(state.driving.keepScreenOn)
    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = NoorSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoorIconButton(NoorIcons.Close, stringResource(R.string.spaces_close), glass = true, onClick = onClose)
            Text(
                stringResource(R.string.space_driving),
                style = Noor.type.titleSmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f).padding(horizontal = NoorSpacing.md).semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NoorIconButton(NoorIcons.Settings, stringResource(R.string.driving_setup_title), glass = true, onClick = onSetup)
        }
        SpaceList {
            item { DrivingClock(state) }
            item {
                Box(Modifier.fillMaxWidth().padding(top = NoorSpacing.md, bottom = NoorSpacing.xl), contentAlignment = Alignment.Center) {
                    NextPrayerLine(state.prayer)
                }
            }
            item {
                TileRow(
                    { m -> SlotTile(DrivingSlot.NAVIGATION, state, onPick, actions, m) },
                    { m -> SlotTile(DrivingSlot.CAR, state, onPick, actions, m) },
                    modifier = Modifier.height(IntrinsicSize.Max),
                )
            }
            item {
                MediaCard(state.nowPlaying, state.media?.app, actions, Modifier.padding(top = NoorSpacing.md), large = true)
            }
            item {
                val call: @Composable (Modifier) -> Unit = { m ->
                    GridTile(
                        NoorIcons.Phone, colors.accentGlow, stringResource(R.string.driving_call), stringResource(R.string.driving_call_sub),
                        onClick = actions.onDial, modifier = m, minHeight = 112.dp, strong = true,
                    )
                }
                val assistant: @Composable (Modifier) -> Unit = { m ->
                    GridTile(
                        NoorIcons.Mic, colors.accentGlow, stringResource(R.string.driving_assistant), stringResource(R.string.driving_assistant_sub),
                        onClick = actions.onVoiceAssistant, modifier = m, minHeight = 112.dp, strong = true,
                    )
                }
                val row = Modifier.padding(top = NoorSpacing.md).height(IntrinsicSize.Max)
                // The assistant only where the phone has one: no button that would open nothing.
                if (state.hasVoiceAssistant) TileRow(call, assistant, modifier = row) else TileRow(call, modifier = row)
            }
            item { Note(stringResource(R.string.driving_car_note), Modifier.padding(top = NoorSpacing.sm)) }
        }
    }
}

/** Keeps the screen on while the page shows, if the user wants it so; Android's own timeout after. */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun DrivingClock(state: SpacesUiState) {
    val now = state.now ?: return Spacer(Modifier.height(120.dp))
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val use24h = use24HourClock()
    val locale = currentLocale()
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(NoorFormat.clock(now, use24h, numerals), style = Noor.type.clock, color = colors.textPrimary)
            if (!use24h) {
                Spacer(Modifier.width(NoorSpacing.xs))
                Text(NoorFormat.dayPeriod(now, locale), style = Noor.type.title, color = colors.textSecondary, modifier = Modifier.padding(bottom = NoorSpacing.md))
            }
        }
        val date = now.toLocalDate()
        Text(
            stringResource(R.string.driving_date, NoorFormat.weekday(date, locale), NoorFormat.gregorian(date, locale, numerals)),
            style = Noor.type.body,
            color = colors.textSecondary,
        )
    }
}

/** A tile for an app the user picks: it opens the app, or asks for one until there is one. */
@Composable
private fun SlotTile(slot: DrivingSlot, state: SpacesUiState, onPick: (DrivingSlot) -> Unit, actions: SpacesActions, modifier: Modifier) {
    val colors = Noor.colors
    val app = state.slot(slot)?.app
    val (icon, title, pick) = when (slot) {
        DrivingSlot.NAVIGATION -> Triple(NoorIcons.Navigation, R.string.driving_maps, R.string.driving_maps_pick)
        DrivingSlot.CAR -> Triple(NoorIcons.Car, R.string.driving_car, R.string.driving_car_pick)
        DrivingSlot.MEDIA -> Triple(NoorIcons.Music, R.string.driving_audio, R.string.driving_audio_pick)
    }
    GridTile(
        icon = icon,
        tint = if (app != null) colors.accentGlow else colors.textSecondary,
        title = stringResource(title),
        subtitle = app?.label ?: stringResource(pick),
        onClick = { if (app != null) actions.onOpenApp(app) else onPick(slot) },
        modifier = modifier,
        minHeight = 136.dp,
        strong = true,
    )
}

/** Driving mode's settings: the apps of its buttons and the screen. Nothing leaves the phone. */
@Composable
internal fun DrivingSetupPage(state: SpacesUiState, onBack: () -> Unit, onPick: (DrivingSlot) -> Unit, actions: SpacesActions) {
    SpacePage(stringResource(R.string.driving_setup_title), onBack) {
        SpaceList {
            item { SectionHeader(stringResource(R.string.driving_setup_apps)) }
            item {
                GlassGroup {
                    DrivingSlot.entries.forEachIndexed { i, slot ->
                        if (i > 0) GroupDivider()
                        NavigationRow(
                            title = stringResource(slot.titleRes()),
                            icon = slot.icon(),
                            value = slotValue(state.slot(slot)),
                            onClick = { onPick(slot) },
                        )
                    }
                }
            }
            item { Note(stringResource(R.string.driving_setup_apps_note)) }
            item { SectionHeader(stringResource(R.string.driving_setup_screen)) }
            item {
                GlassGroup {
                    ToggleRow(
                        stringResource(R.string.driving_keep_on),
                        state.driving.keepScreenOn,
                        actions.onKeepScreenOn,
                        subtitle = stringResource(R.string.driving_keep_on_sub),
                    )
                }
            }
            item { Note(stringResource(R.string.driving_car_note)) }
        }
    }
}

@Composable
private fun slotValue(slot: SlotApp?): String = when {
    slot == null -> stringResource(R.string.driving_setup_none)
    slot.chosen -> slot.app.label
    else -> stringResource(R.string.driving_setup_automatic, slot.app.label)
}

private fun DrivingSlot.titleRes(): Int = when (this) {
    DrivingSlot.NAVIGATION -> R.string.driving_maps
    DrivingSlot.MEDIA -> R.string.driving_audio
    DrivingSlot.CAR -> R.string.driving_car
}

private fun DrivingSlot.icon() = when (this) {
    DrivingSlot.NAVIGATION -> NoorIcons.Navigation
    DrivingSlot.MEDIA -> NoorIcons.Music
    DrivingSlot.CAR -> NoorIcons.Car
}

/** Where a slot's likely apps sit in the App Library: shown first, under "Suggested". */
private fun DrivingSlot.suggestedCategories(): Set<AppCategory> = when (this) {
    DrivingSlot.NAVIGATION -> setOf(AppCategory.NAVIGATION_TRAVEL)
    DrivingSlot.MEDIA -> setOf(AppCategory.ENTERTAINMENT)
    DrivingSlot.CAR -> setOf(AppCategory.NAVIGATION_TRAVEL, AppCategory.PRODUCTIVITY)
}

/**
 * Picks the app of a driving button from the user's own apps (the hidden ones never show): the
 * likely ones first, a search for the rest, and "No choice" to go back to the phone's default.
 */
@Composable
internal fun AppPickerPage(state: SpacesUiState, slot: DrivingSlot, onBack: () -> Unit, onChosen: (LauncherApp?) -> Unit) {
    val query = rememberTextFieldState()
    val text = query.text.toString().trim()
    val current = state.slot(slot)?.takeIf { it.chosen }?.app
    val matches = if (text.isEmpty()) state.apps else state.apps.filter { it.label.contains(text, ignoreCase = true) }
    val suggested = if (text.isEmpty()) matches.filter { it.category in slot.suggestedCategories() } else emptyList()
    val title = when (slot) {
        DrivingSlot.NAVIGATION -> R.string.picker_title_maps
        DrivingSlot.MEDIA -> R.string.picker_title_audio
        DrivingSlot.CAR -> R.string.picker_title_car
    }
    SpacePage(stringResource(title), onBack) {
        SearchField(query, stringResource(R.string.picker_search), Modifier.padding(bottom = NoorSpacing.sm))
        SpaceList {
            if (text.isEmpty()) {
                item {
                    GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
                        PickRow(
                            title = stringResource(R.string.picker_clear),
                            subtitle = stringResource(if (slot == DrivingSlot.CAR) R.string.picker_clear_sub_car else R.string.picker_clear_sub),
                            selected = current == null,
                            onClick = { onChosen(null) },
                        )
                    }
                }
            }
            if (suggested.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.picker_suggested)) }
                item { AppGroup(suggested, current, onChosen) }
            }
            if (matches.isEmpty()) {
                item { Note(stringResource(R.string.picker_empty), Modifier.padding(top = NoorSpacing.xl)) }
            } else {
                item { SectionHeader(stringResource(R.string.picker_all)) }
                items(matches, key = { "all|" + it.key.flatten() }) { app ->
                    AppPickRow(app, app.key == current?.key, { onChosen(app) }, Modifier.padding(horizontal = NoorSpacing.lg))
                }
            }
        }
    }
}

@Composable
private fun AppGroup(apps: List<LauncherApp>, current: LauncherApp?, onChosen: (LauncherApp) -> Unit) {
    GlassGroup {
        apps.forEachIndexed { i, app ->
            if (i > 0) GroupDivider()
            AppPickRow(app, app.key == current?.key, { onChosen(app) })
        }
    }
}

@Composable
private fun AppPickRow(app: LauncherApp, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(NoorShapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.key, 40.dp, contentDescription = null)
        Spacer(Modifier.width(NoorSpacing.md))
        Text(app.label, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) SelectedMark()
    }
}

@Composable
private fun PickRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.body, color = Noor.colors.textPrimary)
            Text(subtitle, style = Noor.type.caption, color = Noor.colors.textSecondary)
        }
        if (selected) SelectedMark()
    }
}

@Composable
private fun SelectedMark() {
    val label = stringResource(R.string.picker_selected)
    Icon(NoorIcons.Check, null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp).semantics { contentDescription = label })
}

/** NOOR's search pill: glass, a magnifier, and a clear button once something is typed. */
@Composable
private fun SearchField(state: TextFieldState, hint: String, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight)
            .glass(Noor.colors, NoorShapes.pill)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Search, null, tint = Noor.colors.textSecondary, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (state.text.isEmpty()) {
                Text(hint, style = Noor.type.body, color = Noor.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = Noor.type.body.copy(color = Noor.colors.textPrimary),
                cursorBrush = SolidColor(Noor.colors.accentGlow),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            )
        }
        if (state.text.isNotEmpty()) {
            NoorIconButton(NoorIcons.Close, stringResource(R.string.picker_clear_search), tint = Noor.colors.textSecondary, onClick = { state.clearText() })
        } else {
            Spacer(Modifier.height(NoorSizes.touchTarget))
        }
    }
}
