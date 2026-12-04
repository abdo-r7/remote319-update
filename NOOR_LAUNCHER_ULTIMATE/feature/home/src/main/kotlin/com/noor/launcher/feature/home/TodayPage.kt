package com.noor.launcher.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.prayer.displayDay
import com.noor.launcher.core.data.prayer.isFriday
import com.noor.launcher.core.data.prayer.isNext
import com.noor.launcher.core.data.prayer.showsTomorrow
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.onWallpaper
import com.noor.launcher.core.designsystem.wallpaper.secondaryOnWallpaper
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.ui.AppTile
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock

/** Page 1: time, both calendars, the next prayer and on-device suggestions. */
@Composable
internal fun TodayPage(state: HomeUiState, callbacks: HomeCallbacks, iconSize: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    Column(
        modifier
            .fillMaxSize()
            // Scrolls only when the content is taller than the page (very large text or display
            // size). Otherwise it never takes a touch, so swipe up/down still open library/search.
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .padding(horizontal = NoorSpacing.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(NoorSpacing.lg))
        ClockBlock(state, callbacks)
        Spacer(Modifier.height(NoorSpacing.xxl))
        if (state.settings.home.showPrayerCard) {
            PrayerCard(state.prayer, onClick = callbacks.onPrayerCardClick, onSetLocation = callbacks.onSetLocation)
        }
        if (!state.settings.onboardingCompleted) {
            Spacer(Modifier.height(NoorSpacing.md))
            WelcomeCard(
                isDefaultHome = state.isDefaultHome,
                onMakeDefault = callbacks.onMakeDefault,
                onDismiss = callbacks.onDismissWelcome,
            )
        }
        if (state.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(NoorSpacing.md))
            SuggestionsRow(state.suggestions, iconSize, state.settings.appearance.showLabels, callbacks)
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ClockBlock(state: HomeUiState, callbacks: HomeCallbacks) {
    val now = state.now ?: return
    val appearance = LocalAppearance.current
    val locale = currentLocale()
    val is24 = use24HourClock()
    val arabic = isArabicUi()
    val clock = NoorFormat.clock(now, is24, appearance.numerals)
    val weekday = NoorFormat.weekday(now.toLocalDate(), locale)
    val hijriLine = state.hijri?.let { "$weekday ${NoorFormat.hijri(it, arabic, appearance.numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}" } ?: weekday
    val gregorianLine = "${NoorFormat.gregorian(now.toLocalDate(), locale, appearance.numerals)} ${stringResource(UiR.string.noor_gregorian_suffix)}"
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.clip(NoorShapes.large).clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_open_clock), onClick = callbacks.onClockClick)
                .padding(horizontal = NoorSpacing.md),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(clock, style = Noor.type.clock.onWallpaper(), color = Noor.colors.textPrimary)
            if (!is24) {
                Text(
                    NoorFormat.dayPeriod(now, locale),
                    style = Noor.type.titleSmall.onWallpaper(),
                    color = Noor.colors.secondaryOnWallpaper(),
                    modifier = Modifier.padding(start = NoorSpacing.xs, bottom = NoorSpacing.lg),
                )
            }
        }
        Column(
            Modifier.clip(NoorShapes.medium).clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_open_calendar), onClick = callbacks.onDateClick)
                .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(hijriLine, style = Noor.type.titleSmall.onWallpaper(), color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
            Text(gregorianLine, style = Noor.type.bodySmall.onWallpaper(), color = Noor.colors.secondaryOnWallpaper(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun PrayerCard(prayer: PrayerState, onClick: () -> Unit, onSetLocation: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    when (prayer) {
        PrayerState.NeedsLocation -> Column(
            modifier.fillMaxWidth().glass(colors, NoorShapes.large).padding(NoorSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(NoorIcons.Mosque, null, tint = colors.islamic, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(NoorSpacing.sm))
                Text(stringResource(R.string.home_prayer_times), style = Noor.type.titleSmall, color = colors.textPrimary)
            }
            Text(stringResource(R.string.home_set_location_body), style = Noor.type.bodySmall, color = colors.textSecondary)
            NoorSecondaryButton(stringResource(R.string.home_set_location_action), onSetLocation, icon = NoorIcons.Location, contentColor = colors.islamic)
        }
        is PrayerState.Unavailable -> Column(
            modifier.fillMaxWidth().glass(colors, NoorShapes.large).clickable(onClick = onClick).padding(NoorSpacing.lg),
        ) {
            Text(stringResource(R.string.home_prayer_times), style = Noor.type.titleSmall, color = colors.textPrimary)
            Text(stringResource(R.string.home_prayer_unavailable), style = Noor.type.bodySmall, color = colors.textSecondary)
        }
        is PrayerState.Ready -> ReadyPrayerCard(prayer, onClick, modifier)
    }
}

@Composable
private fun ReadyPrayerCard(state: PrayerState.Ready, onClick: () -> Unit, modifier: Modifier) {
    val colors = Noor.colors
    val appearance = LocalAppearance.current
    val locale = currentLocale()
    val arabic = isArabicUi()
    val is24 = use24HourClock()
    val next = state.next
    val name = if (arabic) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
    val time = NoorFormat.time(next.time, is24, appearance.numerals, locale)
    val remaining = remainingText(next.minutesRemaining)
    val description = "${stringResource(R.string.home_next_prayer)}: $name, $time, $remaining"
    Column(
        modifier
            .fillMaxWidth()
            .glass(colors, NoorShapes.large, islamicTint = true)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(NoorSpacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_next_prayer), style = Noor.type.label, color = colors.textSecondary)
                Text(name, style = Noor.type.headline, color = colors.islamic)
                Text(remaining, style = Noor.type.bodySmall, color = colors.textSecondary)
            }
            Text(time, style = Noor.type.display, color = colors.textPrimary)
        }
        Spacer(Modifier.height(NoorSpacing.md))
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        Spacer(Modifier.height(NoorSpacing.sm))
        val day = state.displayDay
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Prayer.entries.filter { it.isObligatoryPrayer }.forEach { p ->
                val t = day[p]
                val isNext = state.isNext(p)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (arabic) p.arabicNameOn(day.isFriday) else p.englishNameOn(day.isFriday),
                        style = Noor.type.caption,
                        color = if (isNext) colors.islamic else colors.textSecondary,
                    )
                    Text(
                        t?.let { NoorFormat.clock(it, is24, appearance.numerals) } ?: "—",
                        style = Noor.type.label,
                        color = if (isNext) colors.islamic else colors.textPrimary,
                    )
                }
            }
        }
        val place = state.today.location.displayName().ifEmpty { stringResource(R.string.home_current_location) }
        val method = if (arabic) state.today.method.arabicLabel else state.today.method.englishLabel
        val prefix = if (state.showsTomorrow) stringResource(R.string.home_tomorrow) + " · " else ""
        Text(
            "$prefix$place · $method",
            style = Noor.type.caption,
            color = colors.textTertiary,
            maxLines = 1,
            modifier = Modifier.padding(top = NoorSpacing.sm),
        )
    }
}

@Composable
private fun WelcomeCard(isDefaultHome: Boolean, onMakeDefault: () -> Unit, onDismiss: () -> Unit) {
    val colors = Noor.colors
    Column(
        Modifier.fillMaxWidth().glass(colors, NoorShapes.large).padding(NoorSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(NoorIcons.Crescent, null, tint = colors.islamic, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(NoorSpacing.sm))
            Text(stringResource(R.string.home_welcome_title), style = Noor.type.titleSmall, color = colors.textPrimary)
        }
        Text(stringResource(R.string.home_welcome_body), style = Noor.type.bodySmall, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            if (!isDefaultHome) NoorPrimaryButton(stringResource(R.string.home_make_default), onMakeDefault, icon = NoorIcons.Home)
            NoorSecondaryButton(stringResource(R.string.home_got_it), onDismiss)
        }
    }
}

@Composable
private fun SuggestionsRow(apps: List<LauncherApp>, iconSize: androidx.compose.ui.unit.Dp, showLabels: Boolean, callbacks: HomeCallbacks) {
    Column(Modifier.fillMaxWidth().glass(Noor.colors, NoorShapes.large).padding(vertical = NoorSpacing.sm)) {
        Text(
            stringResource(R.string.home_suggested),
            style = Noor.type.label,
            color = Noor.colors.textSecondary,
            modifier = Modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            apps.forEach { app ->
                AppTile(
                    appKey = app.key,
                    label = app.label,
                    iconSize = iconSize * 0.86f,
                    showLabel = showLabels,
                    longClickLabel = stringResource(UiR.string.menu_options),
                    onClick = { bounds -> callbacks.onLaunch(app, bounds) },
                    onLongClick = { callbacks.onAppLongPress(app, null, HomeSurface.Suggestion) },
                )
            }
        }
    }
}
