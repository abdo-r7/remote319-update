package com.noor.launcher.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.prayer.displayDay
import com.noor.launcher.core.data.prayer.isFriday
import com.noor.launcher.core.data.prayer.isNext
import com.noor.launcher.core.data.prayer.showsTomorrow
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.WallpaperMode
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.IconMaskShape
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorBottomSheet
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.rememberSyncedTextFieldState
import com.noor.launcher.core.ui.use24HourClock

@Composable
internal fun FolderSheet(
    folder: HomeEntry.Folder,
    onLaunch: (LauncherApp, Rect?) -> Unit,
    onLongPress: (LauncherApp) -> Unit,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(folder.itemId) { mutableStateOf(folder.title) }
    val untitled = stringResource(R.string.home_folder_untitled)
    fun save() {
        onRename(draft)
        renaming = false
    }
    NoorBottomSheet(onDismiss) {
        Row(
            Modifier.fillMaxWidth().padding(start = NoorSpacing.xl, end = NoorSpacing.md, top = NoorSpacing.sm, bottom = NoorSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (renaming) {
                val focus = remember { FocusRequester() }
                val hint = stringResource(R.string.home_folder_name_hint)
                BasicTextField(
                    state = rememberSyncedTextFieldState(draft) { draft = it },
                    inputTransformation = InputTransformation.maxLengthTrim(HomeViewModel.FOLDER_TITLE_MAX),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = Noor.type.title.copy(color = Noor.colors.textPrimary),
                    cursorBrush = SolidColor(Noor.colors.accentGlow),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                    onKeyboardAction = { save() },
                    modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
                    decorator = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (draft.isEmpty()) Text(untitled, style = Noor.type.title, color = Noor.colors.textTertiary)
                            inner()
                        }
                    },
                )
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                NoorIconButton(NoorIcons.Check, stringResource(R.string.home_folder_rename_save), onClick = ::save)
            } else {
                Text(
                    folder.title.ifBlank { untitled },
                    style = Noor.type.title,
                    color = Noor.colors.textPrimary,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                NoorIconButton(NoorIcons.Edit, stringResource(R.string.home_folder_rename)) {
                    draft = folder.title
                    renaming = true
                }
            }
        }
        Column(Modifier.padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm)) {
            folder.apps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { app ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            AppTile(
                                appKey = app.key,
                                label = app.label,
                                iconSize = 56.dp,
                                longClickLabel = stringResource(UiR.string.menu_options),
                                onClick = { bounds -> onDismiss(); onLaunch(app, bounds) },
                                onLongClick = { onLongPress(app) },
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(NoorSpacing.xl))
    }
}

/**
 * The full timetable (with sunrise) of the day the next prayer belongs to — today, or tomorrow
 * after Isha — with the method, the place and a way to change them.
 */
@Composable
internal fun PrayerSheet(state: HomeUiState, onOpenCenter: () -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val prayer = state.prayer
    val appearance = LocalAppearance.current
    val arabic = isArabicUi()
    val is24 = use24HourClock()
    val locale = currentLocale()
    val tomorrow = (prayer as? PrayerState.Ready)?.showsTomorrow == true
    NoorBottomSheet(onDismiss) {
        Text(
            stringResource(if (tomorrow) R.string.home_prayer_sheet_title_tomorrow else R.string.home_prayer_sheet_title),
            style = Noor.type.title,
            color = Noor.colors.textPrimary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
        )
        when (prayer) {
            is PrayerState.Ready -> {
                val day = prayer.displayDay
                GlassGroup {
                    Prayer.entries.forEachIndexed { index, p ->
                        if (index > 0) GroupDivider()
                        val isNext = prayer.isNext(p)
                        val friday = day.isFriday
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = NoorSpacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (arabic) p.arabicNameOn(friday) else p.englishNameOn(friday),
                                style = Noor.type.body,
                                color = if (isNext) Noor.colors.islamic else Noor.colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                day[p]?.let { NoorFormat.time(it, is24, appearance.numerals, locale) } ?: "—",
                                style = Noor.type.number.copy(fontSize = Noor.type.body.fontSize),
                                color = if (isNext) Noor.colors.islamic else Noor.colors.textPrimary,
                            )
                        }
                    }
                }
                val place = prayer.today.location.displayName().ifEmpty { stringResource(R.string.home_current_location) }
                Text(
                    "${stringResource(R.string.home_prayer_sheet_method)}: ${if (arabic) prayer.today.method.arabicLabel else prayer.today.method.englishLabel}\n$place",
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
                )
            }
            PrayerState.NeedsLocation -> Text(
                stringResource(R.string.home_set_location_body),
                style = Noor.type.body,
                color = Noor.colors.textSecondary,
                modifier = Modifier.padding(horizontal = NoorSpacing.xl),
            )
            is PrayerState.Unavailable -> Text(
                stringResource(R.string.home_prayer_unavailable),
                style = Noor.type.body,
                color = Noor.colors.textSecondary,
                modifier = Modifier.padding(horizontal = NoorSpacing.xl),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        ) {
            NoorPrimaryButton(
                stringResource(R.string.home_prayer_sheet_center),
                onOpenCenter,
                icon = NoorIcons.Mosque,
                modifier = Modifier.weight(1f),
            )
            NoorSecondaryButton(
                stringResource(R.string.home_prayer_sheet_edit),
                onEdit,
                icon = NoorIcons.Settings,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(NoorSpacing.lg))
    }
}

/** Long-press on empty home space: the most used appearance controls, all of them real. */
@Composable
internal fun CustomizeSheet(
    settings: NoorSettings,
    onUpdate: ((NoorSettings) -> NoorSettings) -> Unit,
    onArrange: () -> Unit,
    onManagePages: () -> Unit,
    onGestures: () -> Unit,
    onAllSettings: () -> Unit,
    onDismiss: () -> Unit,
    onSmartTools: () -> Unit = {},
) {
    val appearance = settings.appearance
    NoorBottomSheet(onDismiss) {
        Text(
            stringResource(R.string.home_customize_title),
            style = Noor.type.title,
            color = Noor.colors.textPrimary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
        )
        GlassGroup {
            NavigationRow(
                stringResource(R.string.home_customize_arrange),
                subtitle = stringResource(R.string.home_customize_arrange_sub),
                icon = NoorIcons.Pages,
                onClick = onArrange,
            )
            GroupDivider()
            // The same as pinching the home screen, for anyone who can't or would rather not.
            NavigationRow(
                stringResource(R.string.home_customize_pages),
                subtitle = stringResource(R.string.home_customize_pages_sub),
                icon = NoorIcons.Apps,
                onClick = onManagePages,
            )
            GroupDivider()
            // Here Smart Tools opens ready to add widgets. The swipe is named only while it opens them.
            val widgetsSub = stringResource(R.string.home_customize_widgets_sub)
            NavigationRow(
                stringResource(R.string.home_customize_widgets),
                subtitle = if (settings.gestures.edgeSwipeRight == GestureAction.OpenSmartTools) {
                    "$widgetsSub. ${stringResource(R.string.home_customize_widgets_swipe)}"
                } else {
                    widgetsSub
                },
                icon = NoorIcons.Widgets,
                onClick = onSmartTools,
            )
            GroupDivider()
            NavigationRow(
                stringResource(R.string.home_customize_gestures),
                subtitle = stringResource(R.string.home_customize_gestures_sub),
                icon = NoorIcons.Gesture,
                onClick = onGestures,
            )
        }
        SectionHeader(stringResource(R.string.home_customize_wallpaper))
        GlassGroup {
            ChoiceRow(stringResource(R.string.home_wallpaper_noor), appearance.wallpaperMode == WallpaperMode.NOOR_DYNAMIC, {
                onUpdate { it.copy(appearance = it.appearance.copy(wallpaperMode = WallpaperMode.NOOR_DYNAMIC)) }
            })
            GroupDivider()
            ChoiceRow(stringResource(R.string.home_wallpaper_system), appearance.wallpaperMode == WallpaperMode.SYSTEM, {
                onUpdate { it.copy(appearance = it.appearance.copy(wallpaperMode = WallpaperMode.SYSTEM)) }
            })
        }
        SectionHeader(stringResource(R.string.home_customize_icon_shape))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconShape.entries.forEach { shape ->
                ShapeChoice(shape, selected = appearance.iconShape == shape) {
                    onUpdate { it.copy(appearance = it.appearance.copy(iconShape = shape)) }
                }
            }
        }
        SectionHeader(stringResource(R.string.home_customize_columns))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        ) {
            (3..6).forEach { n ->
                val selected = settings.home.gridColumns == n
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(NoorShapes.medium)
                        .background(if (selected) Noor.colors.accent else Noor.colors.glass)
                        .selectable(selected, role = Role.RadioButton) { onUpdate { it.copy(home = it.home.copy(gridColumns = n)) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(NoorFormat.number(n.toLong(), appearance.numerals), style = Noor.type.titleSmall, color = if (selected) Noor.colors.onAccent else Noor.colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(NoorSpacing.md))
        GlassGroup {
            ToggleRow(stringResource(R.string.home_customize_labels), appearance.showLabels, { v ->
                onUpdate { it.copy(appearance = it.appearance.copy(showLabels = v)) }
            })
            GroupDivider()
            ToggleRow(stringResource(R.string.home_customize_search_bar), settings.home.showSearchBar, { v ->
                onUpdate { it.copy(home = it.home.copy(showSearchBar = v)) }
            })
        }
        NoorSecondaryButton(
            stringResource(R.string.home_customize_all_settings),
            onAllSettings,
            icon = NoorIcons.Settings,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        )
    }
}

@Composable
private fun ShapeChoice(shape: IconShape, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        when (shape) {
            IconShape.SQUIRCLE -> R.string.shape_squircle
            IconShape.CIRCLE -> R.string.shape_circle
            IconShape.ROUNDED_SQUARE -> R.string.shape_rounded_square
            IconShape.TEARDROP -> R.string.shape_teardrop
            IconShape.SYSTEM_DEFAULT -> R.string.shape_system
        },
    )
    // The exact mask the icons get, so the choice looks like the result.
    val preview = IconMaskShape(shape)
    Column(
        Modifier.clip(NoorShapes.medium).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(NoorSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(preview)
                .background(if (selected) Noor.colors.accent else Noor.colors.glassStrong)
                .border(1.dp, if (selected) Noor.colors.accentGlow else Noor.colors.glassBorderBottom, preview),
        )
        Text(label, style = Noor.type.caption, color = if (selected) Noor.colors.textPrimary else Noor.colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}
