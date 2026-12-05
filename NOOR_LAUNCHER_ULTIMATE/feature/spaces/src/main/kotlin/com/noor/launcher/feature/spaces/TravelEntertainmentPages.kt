package com.noor.launcher.feature.spaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock
import java.time.format.TextStyle as ZoneNameStyle

/**
 * Travel: the next prayer where the user is, the local time, the Qibla and the prayer times one tap
 * away, and the user's own maps and travel apps. NOOR adds no rulings of its own.
 */
@Composable
internal fun TravelPage(state: SpacesUiState, onBack: () -> Unit, actions: SpacesActions) {
    val colors = Noor.colors
    val apps = state.appsOf(NoorSpace.TRAVEL)
    SpacePage(stringResource(R.string.space_travel), onBack) {
        SpaceList {
            item { TravelHero(state, actions, Modifier.padding(top = NoorSpacing.sm)) }
            item {
                TileRow(
                    { m ->
                        GridTile(
                            NoorIcons.Qibla, colors.islamic, stringResource(R.string.travel_qibla), stringResource(R.string.travel_qibla_sub),
                            onClick = { actions.onOpenIslamic(SpacesLinks.ISLAMIC_QIBLA) }, modifier = m, minHeight = 112.dp,
                        )
                    },
                    { m ->
                        GridTile(
                            NoorIcons.Mosque, colors.islamic, stringResource(R.string.travel_prayers), stringResource(R.string.travel_prayers_sub),
                            onClick = { actions.onOpenIslamic(SpacesLinks.ISLAMIC_PRAYERS) }, modifier = m, minHeight = 112.dp,
                        )
                    },
                    modifier = Modifier.padding(top = NoorSpacing.md).height(IntrinsicSize.Max),
                )
            }
            item { SectionHeader(stringResource(R.string.travel_apps)) }
            if (apps.isEmpty()) {
                item { Note(stringResource(R.string.travel_apps_empty)) }
            } else {
                appGrid(apps, actions.onOpenApp)
            }
        }
    }
}

@Composable
private fun TravelHero(state: SpacesUiState, actions: SpacesActions, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val openLocation = { actions.onOpenSettings(SpacesLinks.SETTINGS_LOCATION) }
    Column(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(colors, NoorShapes.extraLarge, strong = true, islamicTint = true)
            .padding(NoorSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
    ) {
        when (val prayer = state.prayer) {
            is PrayerState.Ready -> {
                val next = prayer.next
                val name = if (isArabicUi()) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
                val time = NoorFormat.time(next.time, use24HourClock(), LocalAppearance.current.numerals, currentLocale())
                val tomorrow = next.time.toLocalDate().isAfter(prayer.now.toLocalDate())
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(
                        if (tomorrow) "${stringResource(R.string.travel_next_prayer)} · ${stringResource(R.string.travel_tomorrow)}" else stringResource(R.string.travel_next_prayer),
                        style = Noor.type.label,
                        color = colors.islamic,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text(name, style = Noor.type.display, color = colors.textPrimary, modifier = Modifier.weight(1f))
                        Text(time, style = Noor.type.number, color = colors.textPrimary)
                    }
                    Text(remainingText(next.minutesRemaining), style = Noor.type.body, color = colors.accentGlow)
                }
                Spacer(Modifier.height(NoorSpacing.sm))
                state.settings.prayer.location?.let { location -> InfoLine(NoorIcons.Location, location.displayName()) }
                InfoLine(NoorIcons.Clock, stringResource(R.string.travel_timezone, prayer.now.zone.getDisplayName(ZoneNameStyle.FULL, currentLocale())))
                Spacer(Modifier.height(NoorSpacing.sm))
                NoorSecondaryButton(stringResource(R.string.travel_change_location), openLocation, icon = NoorIcons.Location, contentColor = colors.islamic)
            }
            PrayerState.NeedsLocation -> {
                Text(stringResource(R.string.travel_location_title), style = Noor.type.title, color = colors.textPrimary)
                Text(stringResource(R.string.travel_location_message), style = Noor.type.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(NoorSpacing.sm))
                NoorSecondaryButton(stringResource(R.string.travel_set_location), openLocation, icon = NoorIcons.Location, contentColor = colors.islamic)
            }
            is PrayerState.Unavailable -> Text(stringResource(R.string.travel_unavailable), style = Noor.type.body, color = colors.textSecondary)
            null -> Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Noor.colors.textTertiary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(NoorSpacing.xs))
        Text(text, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Entertainment: what plays, with its buttons, and the user's entertainment apps and games. */
@Composable
internal fun EntertainmentPage(state: SpacesUiState, onBack: () -> Unit, actions: SpacesActions) {
    val apps = state.appsOf(NoorSpace.ENTERTAINMENT)
    SpacePage(stringResource(R.string.space_entertainment), onBack) {
        SpaceList {
            item { SectionHeader(stringResource(R.string.entertainment_now)) }
            item { MediaCard(state.nowPlaying, state.media?.app, actions) }
            item { SectionHeader(stringResource(R.string.entertainment_apps)) }
            if (apps.isEmpty()) {
                item { Note(stringResource(R.string.entertainment_apps_empty)) }
            } else {
                appGrid(apps, actions.onOpenApp)
            }
        }
    }
}
