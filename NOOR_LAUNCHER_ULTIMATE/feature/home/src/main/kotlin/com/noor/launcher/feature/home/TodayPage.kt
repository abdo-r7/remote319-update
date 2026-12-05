package com.noor.launcher.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.prayer.displayDay
import com.noor.launcher.core.data.prayer.hasPassed
import com.noor.launcher.core.data.prayer.isFriday
import com.noor.launcher.core.data.prayer.isNext
import com.noor.launcher.core.data.prayer.progressToNext
import com.noor.launcher.core.data.prayer.showsTomorrow
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorColors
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

/**
 * Page 1, Today: one calm view of the day. The clock is the focal point, the date sits under it on
 * one line, the next prayer is the one card, and a few on-device suggestions follow without a card
 * of their own. The rest of the page is left to the sky.
 */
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
        Spacer(Modifier.height(NoorSpacing.xxl))
        ClockBlock(state, callbacks)
        Spacer(Modifier.height(NoorSpacing.xxxl))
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
            Spacer(Modifier.height(NoorSpacing.xxl))
            SuggestionsRow(state.suggestions.take(MAX_SUGGESTIONS), iconSize, state.settings.appearance.showLabels, callbacks)
        }
        Spacer(Modifier.height(NoorSpacing.lg))
    }
}

/** At most one row of suggestions: a hint, not a second home page. */
private const val MAX_SUGGESTIONS = 4

@Composable
private fun ClockBlock(state: HomeUiState, callbacks: HomeCallbacks) {
    val now = state.now ?: return
    val appearance = LocalAppearance.current
    val locale = currentLocale()
    val is24 = use24HourClock()
    val arabic = isArabicUi()
    val clock = NoorFormat.clock(now, is24, appearance.numerals)
    val weekday = NoorFormat.weekday(now.toLocalDate(), locale)
    val hijri = state.hijri?.let { "$weekday ${NoorFormat.hijri(it, arabic, appearance.numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}" } ?: weekday
    val gregorian = "${NoorFormat.gregorian(now.toLocalDate(), locale, appearance.numerals)} ${stringResource(UiR.string.noor_gregorian_suffix)}"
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
        DateLine(
            hijri,
            gregorian,
            Modifier
                .clip(NoorShapes.medium)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_open_calendar), onClick = callbacks.onDateClick)
                .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.xs),
        )
    }
}

/**
 * The date under the clock: the Hijri date leads and the Gregorian follows in the quieter tone and
 * size, on one line when both fit. When they do not (a narrow screen, larger text) each takes a line
 * of its own, so a date is never broken in the middle and the separator never dangles at a line's end.
 */
@Composable
private fun DateLine(hijri: String, gregorian: String, modifier: Modifier = Modifier) {
    val secondary = Noor.colors.secondaryOnWallpaper()
    val quiet = Noor.type.body.onWallpaper()
    Layout(
        content = {
            Text(hijri, style = Noor.type.titleSmall.onWallpaper(), color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
            Text(DATE_SEPARATOR, style = quiet, color = secondary, modifier = Modifier.clearAndSetSemantics {})
            Text(gregorian, style = quiet, color = secondary, textAlign = TextAlign.Center)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val (first, separator, second) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val oneLine = measurables.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        if (!constraints.hasBoundedWidth || oneLine <= constraints.maxWidth) {
            val parts = listOf(first.measure(loose), separator.measure(loose), second.measure(loose))
            val baseline = parts.maxOf { it[FirstBaseline] }
            val height = parts.maxOf { baseline - it[FirstBaseline] + it.height }
            layout(parts.sumOf { it.width }.coerceAtLeast(constraints.minWidth), height) {
                var x = 0
                parts.forEach { part ->
                    part.placeRelative(x, baseline - part[FirstBaseline])
                    x += part.width
                }
            }
        } else {
            val top = first.measure(loose)
            val bottom = second.measure(loose)
            val width = maxOf(top.width, bottom.width, constraints.minWidth)
            layout(width, top.height + bottom.height) {
                top.placeRelative((width - top.width) / 2, 0)
                bottom.placeRelative((width - bottom.width) / 2, top.height)
            }
        }
    }
}

private const val DATE_SEPARATOR = "  ·  "

@Composable
internal fun PrayerCard(prayer: PrayerState, onClick: () -> Unit, onSetLocation: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    when (prayer) {
        PrayerState.NeedsLocation -> Column(
            modifier.fillMaxWidth().glass(colors, NoorShapes.extraLarge).padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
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
            modifier.fillMaxWidth().glass(colors, NoorShapes.extraLarge).clickable(onClick = onClick)
                .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        ) {
            Text(stringResource(R.string.home_prayer_times), style = Noor.type.titleSmall, color = colors.textPrimary)
            Text(stringResource(R.string.home_prayer_unavailable), style = Noor.type.bodySmall, color = colors.textSecondary)
        }
        is PrayerState.Ready -> ReadyPrayerCard(prayer, onClick, modifier)
    }
}

/**
 * The next prayer, the one card on the Today page: its name and time, the time left, then the day's
 * five prayers on a timeline, and where the times are for. Every figure comes from the prayer
 * times themselves; nothing is shown that they do not give.
 */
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
            .glass(colors, NoorShapes.extraLarge, islamicTint = true)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
    ) {
        Text(stringResource(R.string.home_next_prayer), style = Noor.type.label, color = colors.textSecondary)
        Row(Modifier.fillMaxWidth()) {
            Text(name, style = Noor.type.headline, color = colors.islamic, modifier = Modifier.weight(1f).alignByBaseline())
            Text(time, style = Noor.type.display, color = colors.textPrimary, modifier = Modifier.alignByBaseline())
        }
        Text(remaining, style = Noor.type.body, color = colors.textSecondary)
        Spacer(Modifier.height(NoorSpacing.xl))
        PrayerTimeline(state)
        val place = state.today.location.displayName().ifEmpty { stringResource(R.string.home_current_location) }
        val method = if (arabic) state.today.method.arabicLabel else state.today.method.englishLabel
        val prefix = if (state.showsTomorrow) stringResource(R.string.home_tomorrow) + " · " else ""
        Text(
            "$prefix$place · $method",
            style = Noor.type.label,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = NoorSpacing.lg),
        )
    }
}

/**
 * The five prayers of the day shown, in reading order, on one line. A dot marks each: a small solid
 * dot once it has come, a ring while it is still to come, and the next one larger with a halo, so the
 * state shows in shape as well as colour. Gold is kept for the next prayer alone; the day already
 * gone is drawn in the quiet secondary tone. The line fills up to the last prayer and then on towards
 * the next by the share of that time already gone ([progressToNext]); when that share cannot be
 * worked out from the times (before Fajr, or on tomorrow's timetable), nothing is filled.
 *
 * When the five do not fit side by side (large text, a narrow screen) they are listed one per row
 * instead, with the same marks, rather than squeezed together.
 */
@Composable
private fun PrayerTimeline(state: PrayerState.Ready) {
    val appearance = LocalAppearance.current
    val arabic = isArabicUi()
    val is24 = use24HourClock()
    val day = state.displayDay
    val prayers = remember { Prayer.entries.filter { it.isObligatoryPrayer } }
    val nextIndex = prayers.indexOfFirst { state.isNext(it) }
    val marks = prayers.mapIndexed { i, p ->
        when {
            i == nextIndex -> Mark.Next
            state.hasPassed(p) -> Mark.Passed
            else -> Mark.Upcoming
        }
    }
    val names = prayers.map { if (arabic) it.arabicNameOn(day.isFriday) else it.englishNameOn(day.isFriday) }
    val times = prayers.map { p -> day[p]?.let { NoorFormat.clock(it, is24, appearance.numerals) } ?: "—" }
    val labelStyle = Noor.type.label
    val numberStyle = Noor.type.numberSmall
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val gap = with(LocalDensity.current) { TimelineMinGap.roundToPx() }
        val fits = remember(constraints.maxWidth, names, times, measurer, labelStyle, numberStyle) {
            val widths = names.indices.map { i ->
                maxOf(measurer.measure(names[i], labelStyle, maxLines = 1).size.width, measurer.measure(times[i], numberStyle, maxLines = 1).size.width)
            }
            widths.sum() + gap * names.lastIndex <= constraints.maxWidth
        }
        if (fits) {
            TimelineRow(marks, names, times, state.progressToNext)
        } else {
            TimelineList(marks, names, times)
        }
    }
}

private enum class Mark { Passed, Next, Upcoming }

/** How far a mark reaches from its centre, so the line can stop short of it. */
private fun Mark.reach(): Dp = when (this) {
    Mark.Next -> TimelineHalo
    Mark.Passed -> TimelinePassed
    Mark.Upcoming -> TimelineUpcoming
}

private fun DrawScope.drawMark(mark: Mark, center: Offset, colors: NoorColors) {
    when (mark) {
        Mark.Next -> {
            drawCircle(colors.islamic.copy(alpha = TIMELINE_HALO_ALPHA), TimelineHalo.toPx(), center)
            drawCircle(colors.islamic, TimelineNext.toPx(), center)
        }
        Mark.Passed -> drawCircle(colors.textSecondary, TimelinePassed.toPx(), center)
        Mark.Upcoming -> drawCircle(colors.textTertiary, TimelineUpcoming.toPx(), center, style = Stroke(TimelineStroke.toPx() * RING_WEIGHT))
    }
}

@Composable
private fun TimelineRow(marks: List<Mark>, names: List<String>, times: List<String>, progress: Float?) {
    val colors = Noor.colors
    val nextIndex = marks.indexOf(Mark.Next)
    // Where each column's middle is, measured once laid out: the names differ in width.
    val centers = remember(marks.size) { mutableStateListOf(*Array(marks.size) { Float.NaN }) }
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (centers.any { it.isNaN() }) return@drawBehind
                val y = TimelineDot.toPx() / 2f
                val stroke = TimelineStroke.toPx()
                // The line runs between the dots, stopping short of each: filled where the day has
                // already been, and along the stretch to the next prayer by the share gone.
                for (i in 0 until marks.lastIndex) {
                    val direction = if (centers[i + 1] >= centers[i]) 1f else -1f
                    val from = centers[i] + direction * (marks[i].reach().toPx() + TimelineGap.toPx())
                    val to = centers[i + 1] - direction * (marks[i + 1].reach().toPx() + TimelineGap.toPx())
                    if ((to - from) * direction <= 0f) continue
                    val filled = when {
                        marks[i] == Mark.Passed && marks[i + 1] == Mark.Passed -> 1f
                        marks[i] == Mark.Passed && i + 1 == nextIndex -> progress ?: 0f
                        else -> 0f
                    }
                    val reach = from + (to - from) * filled
                    if (filled < 1f) drawLine(colors.track, Offset(reach, y), Offset(to, y), stroke, StrokeCap.Round)
                    if (filled > 0f) drawLine(colors.textSecondary, Offset(from, y), Offset(reach, y), stroke, StrokeCap.Round)
                }
                marks.forEachIndexed { i, mark -> drawMark(mark, Offset(centers[i], y), colors) }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        marks.forEachIndexed { i, mark ->
            Column(
                Modifier.onPlaced { coordinates -> centers[i] = coordinates.positionInParent().x + coordinates.size.width / 2f },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(TimelineDot + NoorSpacing.sm))
                Text(names[i], style = Noor.type.label, color = mark.nameColor(colors), maxLines = 1)
                Text(times[i], style = Noor.type.numberSmall, color = mark.timeColor(colors), maxLines = 1)
            }
        }
    }
}

/** The same five, one per row: for text too large to set them side by side. */
@Composable
private fun TimelineList(marks: List<Mark>, names: List<String>, times: List<String>) {
    val colors = Noor.colors
    Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
        marks.forEachIndexed { i, mark ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(TimelineDot).drawBehind { drawMark(mark, center, colors) })
                Spacer(Modifier.width(NoorSpacing.md))
                Text(names[i], style = Noor.type.label, color = mark.nameColor(colors), modifier = Modifier.weight(1f))
                Text(times[i], style = Noor.type.numberSmall, color = mark.timeColor(colors))
            }
        }
    }
}

private fun Mark.nameColor(colors: NoorColors): Color = when (this) {
    Mark.Next -> colors.islamic
    Mark.Passed -> colors.textTertiary
    Mark.Upcoming -> colors.textSecondary
}

private fun Mark.timeColor(colors: NoorColors): Color = when (this) {
    Mark.Next -> colors.islamic
    Mark.Passed -> colors.textTertiary
    Mark.Upcoming -> colors.textPrimary
}

/** The timeline's geometry: the row of dots is [TimelineDot] tall. */
private val TimelineDot = 18.dp
private val TimelineStroke = 2.dp
private val TimelinePassed = 3.dp
private val TimelineUpcoming = 4.dp
private val TimelineNext = 5.dp
private val TimelineHalo = 9.dp
private val TimelineGap = 3.dp

/** The least room between two columns before the timeline is listed instead. */
private val TimelineMinGap = 12.dp
private const val RING_WEIGHT = 0.75f
private const val TIMELINE_HALO_ALPHA = 0.22f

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

/** Up to four apps NOOR suggests from on-device use: a label and a row, with no card around them. */
@Composable
private fun SuggestionsRow(apps: List<LauncherApp>, iconSize: androidx.compose.ui.unit.Dp, showLabels: Boolean, callbacks: HomeCallbacks) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.home_suggested),
            style = Noor.type.label.onWallpaper(),
            color = Noor.colors.secondaryOnWallpaper(),
            modifier = Modifier.padding(horizontal = NoorSpacing.xs).semantics { heading() },
        )
        Row(Modifier.fillMaxWidth().padding(top = NoorSpacing.xs), horizontalArrangement = Arrangement.SpaceEvenly) {
            apps.forEach { app ->
                AppTile(
                    appKey = app.key,
                    label = app.label,
                    iconSize = iconSize,
                    showLabel = showLabels,
                    longClickLabel = stringResource(UiR.string.menu_options),
                    onClick = { bounds -> callbacks.onLaunch(app, bounds) },
                    onLongClick = { callbacks.onAppLongPress(app, null, HomeSurface.Suggestion) },
                )
            }
        }
    }
}
