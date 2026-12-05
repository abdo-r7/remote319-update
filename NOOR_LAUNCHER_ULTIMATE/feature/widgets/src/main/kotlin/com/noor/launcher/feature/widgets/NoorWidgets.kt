package com.noor.launcher.feature.widgets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.prayer.displayDay
import com.noor.launcher.core.data.prayer.isFriday
import com.noor.launcher.core.data.prayer.isNext
import com.noor.launcher.core.data.prayer.showsTomorrow
import com.noor.launcher.core.data.widgets.BatteryState
import com.noor.launcher.core.data.widgets.ChargeSource
import com.noor.launcher.core.designsystem.component.NoorOrb
import com.noor.launcher.core.designsystem.component.OrbState
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.HijriNames
import com.noor.launcher.core.islamic.calendar.CalendarDay
import com.noor.launcher.core.islamic.calendar.HijriMonth
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle as DayStyle
import kotlin.math.cos
import kotlin.math.sin

/** What NOOR's widgets do when used. Null while Smart Tools is being arranged: a tap opens the widget's menu instead. */
internal class WidgetActions(
    val openIslamic: (destination: String) -> Unit,
    val openSettings: (destination: String) -> Unit,
    val openClock: () -> Unit,
    val openBatteryUsage: () -> Unit,
    val tapTasbih: () -> Unit,
    /** Opens NOOR AI; with a question, asks it. */
    val openNoorAi: (question: String?) -> Unit = {},
    /** Opens the tasks page; [adding] puts the cursor on the new-task line. */
    val openTasks: (adding: Boolean) -> Unit = {},
    val completeTask: (id: Long) -> Unit = {},
    val sendMedia: (MediaCommand) -> Unit = {},
    /** The app that plays, or the phone's music app. */
    val openPlayer: () -> Unit = {},
)

/** NOOR's widget of [kind] at [size], drawn from [state]. [actions] is null while arranging. */
@Composable
internal fun NoorWidget(kind: NoorWidgetKind, size: WidgetSize, state: SmartToolsUiState, actions: WidgetActions?, modifier: Modifier = Modifier) {
    when (kind) {
        NoorWidgetKind.PRAYER -> PrayerWidget(
            state.prayer, size, modifier,
            onOpen = actions?.let { { it.openIslamic(WidgetDestinations.ISLAMIC_PRAYERS) } },
            onSetLocation = actions?.let { { it.openSettings(WidgetDestinations.SETTINGS_LOCATION) } },
        )
        NoorWidgetKind.CLOCK -> ClockWidget(state.now, state.hijri, state.nextAlarm, size, modifier, onOpen = actions?.openClock)
        NoorWidgetKind.QURAN -> QuranWidget(
            state.quran, size, modifier,
            onOpen = actions?.let { a ->
                {
                    val place = (state.quran as? QuranProgress.Reading)?.place
                    a.openIslamic(place?.let { WidgetDestinations.quranReader(it.ref.surah, it.ref.ayah) } ?: WidgetDestinations.ISLAMIC_QURAN)
                }
            },
        )
        NoorWidgetKind.CALENDAR -> CalendarWidget(
            state.calendar, size, modifier,
            onOpen = actions?.let { { it.openIslamic(WidgetDestinations.ISLAMIC_CALENDAR) } },
        )
        NoorWidgetKind.BATTERY -> BatteryWidget(state.battery, size, modifier, onOpen = actions?.openBatteryUsage)
        NoorWidgetKind.TASBIH -> TasbihWidget(state.tasbih, size, modifier, onTap = actions?.tapTasbih)
        NoorWidgetKind.AI -> AiWidget(size, modifier, onOpen = actions?.openNoorAi)
        NoorWidgetKind.TASKS -> TasksWidget(state.tasks, size, modifier, onOpen = actions?.openTasks, onComplete = actions?.completeTask)
        NoorWidgetKind.MUSIC -> MusicWidget(
            state.media, size, modifier,
            onOpen = actions?.openPlayer,
            onCommand = actions?.sendMedia,
            onAllowAccess = actions?.let { { it.openSettings(WidgetDestinations.SETTINGS_MEDIA_ACCESS) } },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

/**
 * The glass a NOOR widget sits on. The whole card is one target that [onClick] answers, read by
 * TalkBack as [description]; [islamic] adds the faint Islamic wash of the prayer and Quran cards.
 */
@Composable
internal fun WidgetSurface(
    modifier: Modifier,
    islamic: Boolean,
    description: String?,
    onClick: (() -> Unit)?,
    clickLabel: String? = null,
    padding: Dp = NoorSpacing.lg,
    content: @Composable BoxScope.() -> Unit,
) {
    val stackActions = LocalStackActions.current
    Box(
        modifier
            .fillMaxSize()
            .glass(Noor.colors, NoorShapes.large, islamicTint = islamic)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick) else Modifier)
            .then(if (description != null) Modifier.clearAndSetSemantics {
                contentDescription = description
                if (stackActions.isNotEmpty()) customActions = stackActions
                if (onClick != null) {
                    role = Role.Button
                    onClick(clickLabel) { onClick(); true }
                }
            } else Modifier)
            .padding(padding),
        content = content,
    )
}

/** One line that shrinks to fit its width instead of wrapping or cutting a number. */
@Composable
private fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, smallest: TextUnit = Noor.type.titleSmall.fontSize) {
    BasicText(
        text,
        modifier,
        style = style.copy(color = color, lineHeight = TextUnit.Unspecified),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = style.fontSize),
    )
}

@Composable
private fun Line(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign? = null) {
    Text(text, modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)
}

@Composable
private fun Glyph(icon: ImageVector, tint: Color, size: Dp = 20.dp) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

private fun num(value: Number, numerals: NumeralStyle): String = NoorFormat.number(value.toLong(), numerals)

/** The Quran's script at a size a widget can hold: Amiri Quran keeps about twice its size between lines. */
@Composable
private fun compactDhikr(): TextStyle = Noor.type.dhikr.copy(fontSize = Noor.type.titleSmall.fontSize, lineHeight = Noor.type.titleSmall.fontSize * 2)

/** A ring of [progress] (0..1) on a faint track, as the battery and the tasbih draw it. */
private fun DrawScope.ring(progress: Float, track: Color, tint: Color, stroke: Float) {
    val inset = stroke / 2
    val arc = Size(size.minDimension - stroke, size.minDimension - stroke)
    val topLeft = Offset((size.width - size.minDimension) / 2 + inset, (size.height - size.minDimension) / 2 + inset)
    drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
    if (progress > 0f) drawArc(tint, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
}

// ---------------------------------------------------------------------------------------------
// Prayer
// ---------------------------------------------------------------------------------------------

@Composable
private fun prayerName(prayer: Prayer, friday: Boolean): String = if (isArabicUi()) prayer.arabicNameOn(friday) else prayer.englishNameOn(friday)

@Composable
internal fun PrayerWidget(prayer: PrayerState, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?, onSetLocation: (() -> Unit)?) {
    val colors = Noor.colors
    when (prayer) {
        PrayerState.NeedsLocation -> {
            val body = stringResource(R.string.prayer_set_location)
            WidgetSurface(
                modifier, islamic = true, description = "${stringResource(R.string.widget_prayer)}. $body",
                onClick = onSetLocation, clickLabel = stringResource(R.string.prayer_set_location_action),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Glyph(NoorIcons.Mosque, colors.islamic)
                    Spacer(Modifier.weight(1f))
                    Line(stringResource(R.string.widget_prayer), Noor.type.titleSmall, colors.textPrimary)
                    Line(body, Noor.type.bodySmall, colors.textSecondary, maxLines = if (size == WidgetSize.SMALL) 3 else 2)
                    if (size != WidgetSize.SMALL) {
                        Spacer(Modifier.height(NoorSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Glyph(NoorIcons.Location, colors.accentGlow, 16.dp)
                            Spacer(Modifier.width(NoorSpacing.xs))
                            Line(stringResource(R.string.prayer_set_location_action), Noor.type.label, colors.accentGlow)
                        }
                    }
                }
            }
        }
        is PrayerState.Unavailable -> {
            val body = stringResource(R.string.prayer_unavailable)
            WidgetSurface(modifier, islamic = true, description = "${stringResource(R.string.widget_prayer)}. $body", onClick = onOpen) {
                Column(Modifier.fillMaxSize()) {
                    Glyph(NoorIcons.Mosque, colors.islamic)
                    Spacer(Modifier.weight(1f))
                    Line(stringResource(R.string.widget_prayer), Noor.type.titleSmall, colors.textPrimary)
                    Line(body, Noor.type.bodySmall, colors.textSecondary, maxLines = 3)
                }
            }
        }
        is PrayerState.Ready -> ReadyPrayerWidget(prayer, size, modifier, onOpen)
    }
}

@Composable
private fun ReadyPrayerWidget(state: PrayerState.Ready, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val is24 = use24HourClock()
    val next = state.next
    val name = prayerName(next.prayer, next.isFriday)
    val time = NoorFormat.time(next.time, is24, numerals, locale)
    val remaining = remainingText(next.minutesRemaining)
    val description = stringResource(R.string.prayer_description, name, time, remaining)
    WidgetSurface(modifier, islamic = true, description = description, onClick = onOpen) {
        when (size) {
            WidgetSize.SMALL, WidgetSize.SLIM -> Column(Modifier.fillMaxSize()) {
                Glyph(NoorIcons.Mosque, colors.islamic)
                Spacer(Modifier.weight(1f))
                Line(stringResource(R.string.prayer_next), Noor.type.label, colors.textSecondary)
                FitText(name, Noor.type.headline, colors.islamic)
                Line(time, Noor.type.titleSmall, colors.textPrimary)
                Line(remaining, Noor.type.caption, colors.textSecondary, maxLines = 2)
            }
            WidgetSize.MEDIUM -> Column(Modifier.fillMaxSize()) {
                NextPrayerHeader(name, time, remaining)
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
                Spacer(Modifier.height(NoorSpacing.sm))
                PrayerRow(state)
            }
            WidgetSize.LARGE -> Column(Modifier.fillMaxSize()) {
                NextPrayerHeader(name, time, remaining)
                Spacer(Modifier.height(NoorSpacing.sm))
                PrayerTable(state, Modifier.weight(1f))
                Spacer(Modifier.height(NoorSpacing.sm))
                PrayerFooter(state)
            }
        }
    }
}

@Composable
private fun NextPrayerHeader(name: String, time: String, remaining: String) {
    val colors = Noor.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(NoorIcons.Mosque, colors.islamic, 16.dp)
                Spacer(Modifier.width(NoorSpacing.xs))
                Line(stringResource(R.string.prayer_next), Noor.type.label, colors.textSecondary)
            }
            FitText(name, Noor.type.headline, colors.islamic)
            Line(remaining, Noor.type.bodySmall, colors.textSecondary)
        }
        Spacer(Modifier.width(NoorSpacing.sm))
        FitText(time, Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
    }
}

/** The five prayers of the day shown, side by side; the next one in the Islamic colour. */
@Composable
private fun PrayerRow(state: PrayerState.Ready) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val is24 = use24HourClock()
    val day = state.displayDay
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Prayer.entries.filter { it.isObligatoryPrayer }.forEach { p ->
            val isNext = state.isNext(p)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Line(prayerName(p, day.isFriday), Noor.type.caption, if (isNext) colors.islamic else colors.textSecondary)
                Line(day[p]?.let { NoorFormat.clock(it, is24, numerals) } ?: "—", Noor.type.label, if (isNext) colors.islamic else colors.textPrimary)
            }
        }
    }
}

/** Every time of the day shown, sunrise included (not a prayer: dimmer), one per row. */
@Composable
private fun PrayerTable(state: PrayerState.Ready, modifier: Modifier) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val is24 = use24HourClock()
    val day = state.displayDay
    Column(modifier.fillMaxWidth()) {
        Prayer.entries.forEach { p ->
            val isNext = state.isNext(p)
            val tint = when {
                isNext -> colors.islamic
                !p.isObligatoryPrayer -> colors.textTertiary
                else -> colors.textPrimary
            }
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(NoorShapes.small)
                    .then(if (isNext) Modifier.background(colors.glassStrong) else Modifier)
                    .padding(horizontal = NoorSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Line(prayerName(p, day.isFriday), Noor.type.body, tint, Modifier.weight(1f))
                Line(day[p]?.let { NoorFormat.time(it, is24, numerals, locale) } ?: "—", Noor.type.body, tint)
            }
        }
    }
}

@Composable
private fun PrayerFooter(state: PrayerState.Ready) {
    val arabic = isArabicUi()
    val numerals = LocalAppearance.current.numerals
    val place = state.today.location.displayName().ifEmpty { stringResource(R.string.prayer_current_location) }
    val method = if (arabic) state.today.method.arabicLabel else state.today.method.englishLabel
    val hijri = "${NoorFormat.hijri(state.hijri, arabic, numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}"
    val prefix = if (state.showsTomorrow) stringResource(R.string.prayer_tomorrow) + " · " else ""
    Line("$prefix$hijri · $place · $method", Noor.type.caption, Noor.colors.textTertiary)
}

// ---------------------------------------------------------------------------------------------
// Clock
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ClockWidget(now: ZonedDateTime?, hijri: HijriDate?, nextAlarm: ZonedDateTime?, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val arabic = isArabicUi()
    val is24 = use24HourClock()
    if (now == null) {
        WidgetSurface(modifier, islamic = false, description = stringResource(R.string.widget_clock), onClick = onOpen) {}
        return
    }
    val time = NoorFormat.time(now, is24, numerals, locale)
    val weekday = NoorFormat.weekday(now.toLocalDate(), locale)
    val alarmText = nextAlarm?.let { alarmLabel(it, now, is24, numerals) }
    val description = buildString {
        append(stringResource(R.string.clock_description, time, weekday))
        if (alarmText != null) append(". ").append(stringResource(R.string.clock_alarm_description, alarmText))
    }
    when (size) {
        WidgetSize.SMALL, WidgetSize.SLIM -> WidgetSurface(modifier, islamic = false, description = description, onClick = onOpen, padding = NoorSpacing.md) {
            AnalogClock(now, now.toLocalDate().dayOfWeek.getDisplayName(DayStyle.SHORT_STANDALONE, locale), Modifier.fillMaxSize())
        }
        else -> WidgetSurface(modifier, islamic = false, description = description, onClick = onOpen) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                AnalogClock(now, null, Modifier.fillMaxHeight().aspectRatio(1f))
                Spacer(Modifier.width(NoorSpacing.lg))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Line(weekday, Noor.type.label, colors.islamic)
                    Row(verticalAlignment = Alignment.Bottom) {
                        FitText(NoorFormat.clock(now, is24, numerals), Noor.type.display, colors.textPrimary, Modifier.weight(1f, fill = false))
                        if (!is24) {
                            Spacer(Modifier.width(NoorSpacing.xs))
                            Line(NoorFormat.dayPeriod(now, locale), Noor.type.bodySmall, colors.textSecondary, Modifier.padding(bottom = NoorSpacing.xs))
                        }
                    }
                    if (hijri != null) {
                        Line("${NoorFormat.hijri(hijri, arabic, numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}", Noor.type.bodySmall, colors.textPrimary)
                    }
                    Line(NoorFormat.gregorian(now.toLocalDate(), locale, numerals), Noor.type.caption, colors.textSecondary)
                    Spacer(Modifier.weight(1f))
                    if (alarmText != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Glyph(NoorIcons.Bell, colors.accentGlow, 14.dp)
                            Spacer(Modifier.width(NoorSpacing.xs))
                            Line(alarmText, Noor.type.caption, colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

/** "6:00 AM", "Tomorrow 6:00 AM" or "Saturday 6:00 AM". */
@Composable
private fun alarmLabel(alarm: ZonedDateTime, now: ZonedDateTime, is24: Boolean, numerals: NumeralStyle): String {
    val locale = currentLocale()
    val time = NoorFormat.time(alarm, is24, numerals, locale)
    val day = when (alarm.toLocalDate()) {
        now.toLocalDate() -> null
        now.toLocalDate().plusDays(1) -> stringResource(R.string.clock_tomorrow)
        else -> NoorFormat.weekday(alarm.toLocalDate(), locale)
    }
    return listOfNotNull(day, time).joinToString(" ")
}

/**
 * A clock face: the twelve hours in the user's numerals, and hands that move once a minute (with
 * the minute tick NOOR already receives: no second hand, no timer). Never mirrored in RTL.
 */
@Composable
private fun AnalogClock(now: ZonedDateTime, label: String?, modifier: Modifier) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val measurer = rememberTextMeasurer()
    val hourStyle = Noor.type.label.copy(color = colors.textSecondary)
    val labelStyle = Noor.type.caption.copy(color = colors.islamic)
    val hours = remember(numerals) { (1..12).map { NoorFormat.number(it.toLong(), numerals) } }
    val density = LocalDensity.current
    val hourHand = with(density) { 5.dp.toPx() }
    val minuteHand = with(density) { 3.5.dp.toPx() }
    val tick = with(density) { 1.dp.toPx() }
    Canvas(modifier.clearAndSetSemantics { }) {
        val radius = size.minDimension / 2
        val c = center
        drawCircle(colors.glassStrong, radius, c)
        fun point(angleDeg: Float, distance: Float): Offset {
            val a = Math.toRadians(angleDeg.toDouble())
            return Offset(c.x + (sin(a) * distance).toFloat(), c.y - (cos(a) * distance).toFloat())
        }
        for (i in 0 until 60) {
            if (i % 5 == 0) continue
            drawLine(colors.textTertiary.copy(alpha = 0.6f), point(i * 6f, radius * 0.88f), point(i * 6f, radius * 0.94f), tick)
        }
        hours.forEachIndexed { index, text ->
            val layout = measurer.measure(AnnotatedString(text), hourStyle)
            val p = point((index + 1) * 30f, radius * 0.76f)
            drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
        }
        if (label != null) {
            val layout = measurer.measure(AnnotatedString(label), labelStyle)
            drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - radius * 0.42f - layout.size.height / 2f))
        }
        val minutes = now.minute
        val hourAngle = ((now.hour % 12) + minutes / 60f) * 30f
        drawLine(colors.textPrimary, c, point(hourAngle, radius * 0.48f), hourHand, StrokeCap.Round)
        drawLine(colors.textPrimary, c, point(minutes * 6f, radius * 0.7f), minuteHand, StrokeCap.Round)
        drawCircle(colors.accentGlow, hourHand * 0.9f, c)
        drawCircle(colors.background, hourHand * 0.35f, c)
    }
}

// ---------------------------------------------------------------------------------------------
// Quran
// ---------------------------------------------------------------------------------------------

@Composable
internal fun QuranWidget(progress: QuranProgress, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    when (progress) {
        QuranProgress.Loading -> WidgetSurface(modifier, islamic = true, description = stringResource(R.string.widget_quran), onClick = onOpen) {
            Glyph(NoorIcons.Quran, colors.islamic)
        }
        QuranProgress.NotStarted -> {
            val title = stringResource(R.string.quran_start)
            val body = stringResource(R.string.quran_start_body)
            WidgetSurface(modifier, islamic = true, description = "$title. $body", onClick = onOpen) {
                Column(Modifier.fillMaxSize()) {
                    Glyph(NoorIcons.Quran, colors.islamic)
                    Spacer(Modifier.weight(1f))
                    Line(title, Noor.type.titleSmall, colors.textPrimary)
                    Line(body, Noor.type.bodySmall, colors.textSecondary, maxLines = 3)
                }
            }
        }
        is QuranProgress.Reading -> ReadingWidget(progress.place, size, modifier, onOpen)
    }
}

@Composable
private fun ReadingWidget(place: QuranPlace, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val arabic = isArabicUi()
    val surahName = if (arabic) place.surahArabic else place.surahLatin
    val surah = stringResource(R.string.quran_surah, surahName)
    val ayah = stringResource(R.string.quran_ayah, num(place.ref.ayah, numerals))
    val juzPage = stringResource(R.string.quran_juz_page, num(place.juz, numerals), num(place.page, numerals))
    val description = stringResource(R.string.quran_description, surahName, num(place.ref.ayah, numerals))
    // Arabic names are set in the Quran's script; Latin ones in NOOR's own.
    val nameStyle = if (arabic) compactDhikr() else Noor.type.titleSmall
    WidgetSurface(modifier, islamic = true, description = description, onClick = onOpen) {
        if (size == WidgetSize.SMALL || size == WidgetSize.SLIM) {
            Column(Modifier.fillMaxSize()) {
                Glyph(NoorIcons.Quran, colors.islamic)
                Spacer(Modifier.weight(1f))
                Line(stringResource(R.string.quran_continue), Noor.type.label, colors.textSecondary)
                Line(surah, nameStyle, colors.islamic)
                Line(ayah, Noor.type.bodySmall, colors.textPrimary)
                Line(juzPage, Noor.type.caption, colors.textTertiary)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(NoorIcons.Quran, colors.islamic, 16.dp)
                    Spacer(Modifier.width(NoorSpacing.xs))
                    Line(stringResource(R.string.quran_continue), Noor.type.label, colors.textSecondary, Modifier.weight(1f))
                    Line(juzPage, Noor.type.caption, colors.textTertiary)
                }
                AyahOrPlace(place, "$surah · $ayah", surah, ayah, nameStyle, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/**
 * The ayah itself when it fits the widget whole, with its surah and number under it; otherwise
 * only where it is. The Quran is never cut off with an ellipsis.
 */
@Composable
private fun AyahOrPlace(place: QuranPlace, reference: String, surah: String, ayah: String, nameStyle: TextStyle, modifier: Modifier) {
    val colors = Noor.colors
    val measurer = rememberTextMeasurer()
    val ayahStyle = Noor.type.dhikr.copy(textAlign = TextAlign.Center, textDirection = TextDirection.Rtl)
    val referenceStyle = Noor.type.caption
    val text = remember(place, colors.islamic) {
        buildAnnotatedString {
            append(place.text)
            append(' ')
            // U+06DD END OF AYAH and the number: Amiri Quran draws the number inside the ornament.
            withStyle(SpanStyle(color = colors.islamic)) { append('۝'); append(NoorFormat.number(place.ref.ayah.toLong(), NumeralStyle.EASTERN_ARABIC)) }
        }
    }
    BoxWithConstraints(modifier) {
        val gap = with(LocalDensity.current) { NoorSpacing.sm.roundToPx() }
        val width = constraints.maxWidth
        val fits = remember(text, width, constraints.maxHeight, ayahStyle, referenceStyle) {
            val body = measurer.measure(text, ayahStyle, constraints = Constraints(maxWidth = width))
            val footer = measurer.measure(AnnotatedString(reference), referenceStyle, maxLines = 1, constraints = Constraints(maxWidth = width))
            !body.hasVisualOverflow && body.size.height + gap + footer.size.height <= constraints.maxHeight
        }
        if (fits) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, style = ayahStyle, color = colors.textPrimary)
                Spacer(Modifier.height(NoorSpacing.sm))
                Line(reference, referenceStyle, colors.islamic, align = TextAlign.Center)
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Line(surah, nameStyle, colors.islamic, align = TextAlign.Center)
                Line(ayah, Noor.type.body, colors.textPrimary, align = TextAlign.Center)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Calendar
// ---------------------------------------------------------------------------------------------

@Composable
private fun hijriMonthName(month: Int): String = if (isArabicUi()) HijriNames.monthArabic(month) else HijriNames.monthEnglish(month)

@Composable
private fun eventName(event: UpcomingEvent): String = if (isArabicUi()) event.event.arabicName else event.event.englishName

@Composable
private fun inDays(days: Int): String {
    val numerals = LocalAppearance.current.numerals
    return if (days == 0) stringResource(R.string.calendar_today) else pluralStringResource(R.plurals.calendar_in_days, days, num(days, numerals))
}

@Composable
internal fun CalendarWidget(card: CalendarCard?, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val arabic = isArabicUi()
    if (card == null) {
        WidgetSurface(modifier, islamic = true, description = stringResource(R.string.widget_calendar), onClick = onOpen) {}
        return
    }
    val today = card.today
    val weekday = NoorFormat.weekday(today.gregorian, locale)
    val hijriText = "${NoorFormat.hijri(today.hijri, arabic, numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}"
    val gregorianText = NoorFormat.gregorian(today.gregorian, locale, numerals)
    val description = buildString {
        append(stringResource(R.string.calendar_description, weekday, hijriText, gregorianText))
        card.next?.let { append(". ").append(eventName(it)).append(", ").append(inDays(it.inDays)) }
    }
    WidgetSurface(modifier, islamic = true, description = description, onClick = onOpen) {
        when (size) {
            WidgetSize.SMALL, WidgetSize.SLIM -> TodayBlock(card, Modifier.fillMaxSize())
            WidgetSize.MEDIUM -> Row(Modifier.fillMaxSize()) {
                TodayBlock(card, Modifier.weight(0.42f).fillMaxHeight())
                Spacer(Modifier.width(NoorSpacing.md))
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.divider))
                Spacer(Modifier.width(NoorSpacing.md))
                Column(Modifier.weight(0.58f).fillMaxHeight()) {
                    WeekStrip(card.week, Modifier.fillMaxWidth())
                    Spacer(Modifier.weight(1f))
                    card.next?.let { NextEventLine(it) }
                }
            }
            WidgetSize.LARGE -> Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Line(
                        "${hijriMonthName(card.month.month)} ${num(card.month.year, numerals)}",
                        Noor.type.title, colors.islamic, Modifier.weight(1f),
                    )
                    Line(weekday, Noor.type.label, colors.textSecondary)
                }
                Spacer(Modifier.height(NoorSpacing.xs))
                MonthGrid(card.month, Modifier.weight(1f).fillMaxWidth())
                card.next?.let {
                    Spacer(Modifier.height(NoorSpacing.xs))
                    NextEventLine(it)
                }
            }
        }
    }
}

/** Today, Hijri first: the weekday, the day large, the month and year, then the Gregorian date. */
@Composable
private fun TodayBlock(card: CalendarCard, modifier: Modifier) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val today = card.today
    val event = today.events.firstOrNull()
    Column(modifier) {
        Line(NoorFormat.weekday(today.gregorian, locale), Noor.type.label, colors.islamic)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            FitText(num(today.hijri.day, numerals), Noor.type.clock, colors.textPrimary, smallest = Noor.type.headline.fontSize)
        }
        Line("${hijriMonthName(today.hijri.month)} ${num(today.hijri.year, numerals)}", Noor.type.bodySmall, colors.textPrimary)
        if (event != null) {
            Line(if (isArabicUi()) event.arabicName else event.englishName, Noor.type.caption, colors.islamic)
        } else {
            Line(NoorFormat.gregorian(today.gregorian, locale, numerals), Noor.type.caption, colors.textSecondary)
        }
    }
}

@Composable
private fun dayInitial(day: DayOfWeek): String {
    val locale = currentLocale()
    // Arabic short names are the full names; the narrow ones fit a column.
    return day.getDisplayName(if (isArabicUi()) DayStyle.NARROW_STANDALONE else DayStyle.SHORT_STANDALONE, locale)
}

/** This week: each day's initial, its Hijri day, and its Gregorian day under it; today filled. */
@Composable
private fun WeekStrip(week: List<CalendarDay>, modifier: Modifier) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    Row(modifier) {
        week.forEach { day ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(dayInitial(day.gregorian.dayOfWeek), Noor.type.caption, colors.textTertiary)
                Spacer(Modifier.height(NoorSpacing.xs))
                Column(
                    Modifier
                        .clip(NoorShapes.pill)
                        .then(if (day.isToday) Modifier.background(colors.accent) else Modifier)
                        .padding(horizontal = NoorSpacing.xs, vertical = NoorSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Line(num(day.hijri.day, numerals), Noor.type.label, if (day.isToday) colors.onAccent else colors.textPrimary)
                    Line(num(day.gregorian.dayOfMonth, numerals), Noor.type.caption, if (day.isToday) colors.onAccent else colors.textTertiary)
                }
                if (day.events.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.size(4.dp).clip(NoorShapes.pill).background(colors.islamic))
                }
            }
        }
    }
}

@Composable
private fun NextEventLine(event: UpcomingEvent) {
    val colors = Noor.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(NoorShapes.pill).background(colors.islamic))
        Spacer(Modifier.width(NoorSpacing.sm))
        Line("${eventName(event)} · ${inDays(event.inDays)}", Noor.type.caption, colors.textSecondary)
    }
}

/** The Hijri month: Hijri days large, Gregorian small, occasions dotted, today filled. */
@Composable
private fun MonthGrid(month: HijriMonth, modifier: Modifier) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val firstDay = month.weeks.firstNotNullOfOrNull { week -> week.indexOfFirst { it != null }.takeIf { it >= 0 }?.let { week[it]!!.gregorian.dayOfWeek.minus(it.toLong()) } }
        ?: DayOfWeek.SATURDAY
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                Line(dayInitial(firstDay.plus(i.toLong())), Noor.type.caption, colors.textTertiary, Modifier.weight(1f), align = TextAlign.Center)
            }
        }
        month.weeks.forEach { week ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (cell != null) {
                            Column(
                                Modifier
                                    .clip(NoorShapes.pill)
                                    .then(if (cell.isToday) Modifier.background(colors.accent) else Modifier)
                                    .padding(horizontal = NoorSpacing.xs),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Line(num(cell.hijri.day, numerals), Noor.type.bodySmall, if (cell.isToday) colors.onAccent else colors.textPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Line(num(cell.gregorian.dayOfMonth, numerals), Noor.type.caption, if (cell.isToday) colors.onAccent else colors.textTertiary)
                                    if (cell.events.isNotEmpty()) {
                                        Spacer(Modifier.width(2.dp))
                                        Box(Modifier.size(4.dp).clip(NoorShapes.pill).background(if (cell.isToday) colors.onAccent else colors.islamic))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Battery
// ---------------------------------------------------------------------------------------------

/** Below this, on battery, the ring turns to the warning colour. */
private const val LOW_BATTERY = 20

@Composable
internal fun BatteryWidget(battery: BatteryState?, size: WidgetSize, modifier: Modifier, onOpen: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    if (battery == null) {
        WidgetSurface(modifier, islamic = false, description = stringResource(R.string.widget_battery), onClick = onOpen) {}
        return
    }
    val charging = battery.charging || (battery.source != null && battery.full)
    val low = !charging && battery.percent <= LOW_BATTERY
    val percent = stringResource(R.string.battery_percent, num(battery.percent, numerals))
    val status = stringResource(
        when {
            battery.full && battery.source != null -> R.string.battery_full
            battery.charging && battery.source == ChargeSource.WIRELESS -> R.string.battery_charging_wireless
            battery.charging -> R.string.battery_charging
            low -> R.string.battery_low
            else -> R.string.battery_on_battery
        },
    )
    val estimate = battery.minutesToFull?.takeIf { battery.charging }?.let { stringResource(R.string.battery_full_in, remainingText(it.toLong())) }
    val tint = if (low) colors.danger else colors.accentGlow
    val description = listOfNotNull(stringResource(R.string.battery_description, percent, status), estimate).joinToString(". ")
    val progress by animateFloatAsState(battery.percent / 100f, Noor.motion.standard(), label = "battery")
    val stroke = with(LocalDensity.current) { 8.dp.toPx() }
    val track = colors.glassStrong
    WidgetSurface(modifier, islamic = false, description = description, onClick = onOpen) {
        if (size == WidgetSize.SMALL || size == WidgetSize.SLIM) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { ring(progress, track, tint, stroke) }
                    Glyph(if (charging) NoorIcons.Bolt else NoorIcons.Battery, tint, 26.dp)
                }
                Spacer(Modifier.height(NoorSpacing.sm))
                FitText(percent, Noor.type.title, colors.textPrimary)
                Line(status, Noor.type.caption, colors.textSecondary)
            }
        } else {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxHeight().aspectRatio(1f), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { ring(progress, track, tint, stroke) }
                    Glyph(if (charging) NoorIcons.Bolt else NoorIcons.Battery, tint, 34.dp)
                }
                Spacer(Modifier.width(NoorSpacing.xl))
                Column(Modifier.weight(1f)) {
                    Line(stringResource(R.string.widget_battery), Noor.type.label, colors.textSecondary)
                    FitText(percent, Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
                    Line(status, Noor.type.bodySmall, if (low) colors.danger else colors.textPrimary)
                    if (estimate != null) Line(estimate, Noor.type.caption, colors.textSecondary, maxLines = 2)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tasbih
// ---------------------------------------------------------------------------------------------

@Composable
internal fun TasbihWidget(card: TasbihCard?, size: WidgetSize, modifier: Modifier, onTap: (() -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    if (card == null) {
        WidgetSurface(modifier, islamic = true, description = stringResource(R.string.widget_tasbih), onClick = null) {
            Glyph(NoorIcons.Tasbih, colors.islamic)
        }
        return
    }
    val state = card.state
    val phrase = card.phrase.arabic.ifEmpty { stringResource(R.string.tasbih_free) }
    val count = num(state.count, numerals)
    val progressText = if (state.target > 0) stringResource(R.string.tasbih_count_of, count, num(state.target, numerals)) else count
    val tapLabel = stringResource(R.string.tasbih_tap)
    val description = stringResource(R.string.tasbih_description, phrase, progressText)
    val progress by animateFloatAsState(state.progress, Noor.motion.standard(), label = "tasbih")
    val stroke = with(LocalDensity.current) { 6.dp.toPx() }
    val track = colors.glassStrong
    val gold = colors.islamic
    val phraseStyle = if (card.phrase.arabic.isEmpty()) Noor.type.label else compactDhikr()
    val stackActions = LocalStackActions.current
    Box(
        modifier
            .fillMaxSize()
            .glass(colors, NoorShapes.large, islamicTint = true)
            .then(if (onTap != null) Modifier.clickable(role = Role.Button, onClickLabel = tapLabel, onClick = onTap) else Modifier)
            // One node: the phrase and the count, read again after every count (a polite live region).
            .clearAndSetSemantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
                if (stackActions.isNotEmpty()) customActions = stackActions
                if (onTap != null) {
                    role = Role.Button
                    onClick(tapLabel) { onTap(); true }
                }
            }
            .padding(NoorSpacing.lg),
    ) {
        if (size == WidgetSize.SMALL || size == WidgetSize.SLIM) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { ring(progress, track, gold, stroke) }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = NoorSpacing.lg)) {
                    Line(phrase, phraseStyle, gold, align = TextAlign.Center)
                    FitText(count, Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
                    if (state.target > 0) Line(num(state.target, numerals), Noor.type.caption, colors.textTertiary)
                }
            }
        } else {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxHeight().aspectRatio(1f), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { ring(progress, track, gold, stroke) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FitText(count, Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
                        if (state.target > 0) Line(num(state.target, numerals), Noor.type.caption, colors.textTertiary)
                    }
                }
                Spacer(Modifier.width(NoorSpacing.xl))
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Line(stringResource(R.string.widget_tasbih), Noor.type.label, colors.textSecondary)
                    Line(phrase, if (card.phrase.arabic.isEmpty()) Noor.type.titleSmall else Noor.type.dhikr, gold, maxLines = 2)
                    Line(stringResource(R.string.tasbih_total, num(state.total, numerals)), Noor.type.caption, colors.textSecondary)
                    if (onTap != null) {
                        Spacer(Modifier.height(NoorSpacing.sm))
                        Line(tapLabel, Noor.type.label, colors.accentGlow)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// NOOR AI
// ---------------------------------------------------------------------------------------------

/**
 * NOOR AI's widget: its light (still, as widgets are) and a way in. The medium one also offers two
 * things to ask, which open NOOR AI with the question already asked; TalkBack reads the card as one
 * item and offers the two questions as its actions.
 */
@Composable
internal fun AiWidget(size: WidgetSize, modifier: Modifier, onOpen: ((question: String?) -> Unit)?) {
    val colors = Noor.colors
    val title = stringResource(R.string.widget_ai)
    val prompt = stringResource(R.string.widget_ai_prompt)
    if (size == WidgetSize.SMALL) {
        WidgetSurface(modifier, islamic = false, description = "$title. $prompt", onClick = onOpen?.let { open -> { open(null) } }) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                NoorOrb(OrbState.Idle, Modifier.weight(1f).aspectRatio(1f), animated = false)
                Spacer(Modifier.height(NoorSpacing.sm))
                Line(title, Noor.type.titleSmall, colors.textPrimary)
                Line(prompt, Noor.type.caption, colors.textSecondary)
            }
        }
        return
    }
    val asks = listOf(stringResource(R.string.widget_ai_ask_adhkar), stringResource(R.string.widget_ai_ask_prayer))
    val askLabels = asks.map { ask -> stringResource(R.string.widget_ai_ask_action, ask) }
    val stackActions = LocalStackActions.current
    val actions = if (onOpen == null) stackActions else {
        asks.mapIndexed { index, ask -> CustomAccessibilityAction(askLabels[index]) { onOpen(ask); true } } + stackActions
    }
    CompositionLocalProvider(LocalStackActions provides actions) {
        WidgetSurface(modifier, islamic = false, description = "$title. $prompt", onClick = onOpen?.let { open -> { open(null) } }) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                NoorOrb(OrbState.Idle, Modifier.fillMaxHeight(0.72f).aspectRatio(1f), animated = false)
                Spacer(Modifier.width(NoorSpacing.lg))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
                    Line(title, Noor.type.label, colors.textSecondary)
                    Line(prompt, Noor.type.title, colors.textPrimary)
                    Spacer(Modifier.height(NoorSpacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
                        asks.forEach { ask ->
                            Text(
                                ask,
                                style = Noor.type.caption,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .glass(colors, NoorShapes.pill)
                                    .then(if (onOpen != null) Modifier.clickable(role = Role.Button) { onOpen(ask) } else Modifier)
                                    .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tasks
// ---------------------------------------------------------------------------------------------

/**
 * The open tasks. Small: how many, and the first two. Medium and large: a circle for each task
 * that ticks it off where it is (it stays a moment, filled, then goes) and a "+" for a new task.
 * The rest of the card opens the tasks page. TalkBack reads the card as one item and offers
 * ticking each task, and adding one, as its actions.
 */
@Composable
internal fun TasksWidget(tasks: List<NoorTask>?, size: WidgetSize, modifier: Modifier, onOpen: ((adding: Boolean) -> Unit)?, onComplete: ((Long) -> Unit)?) {
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val title = stringResource(R.string.widget_tasks)
    if (tasks == null) {
        WidgetSurface(modifier, islamic = false, description = title, onClick = null) { Glyph(NoorIcons.Checklist, colors.accentGlow) }
        return
    }
    var ticking by remember { mutableStateOf(emptySet<Long>()) }
    val open = tasks.filterNot { it.done }
    val shownCount = when (size) {
        WidgetSize.SMALL, WidgetSize.SLIM -> 2
        WidgetSize.MEDIUM -> 3
        WidgetSize.LARGE -> 7
    }
    val shown = open.take(shownCount)
    val more = open.size - shown.size
    val countText = pluralStringResource(R.plurals.tasks_widget_open, open.size, num(open.size, numerals))
    val description = if (open.isEmpty()) "$title. $countText" else "$title. $countText: ${shown.joinToString("، ") { it.title }}"
    val tick: (NoorTask) -> Unit = { task ->
        if (task.id !in ticking) {
            ticking = ticking + task.id
            onComplete?.invoke(task.id)
        }
    }
    val tickLabels = shown.map { stringResource(R.string.tasks_widget_tick, it.title) }
    val addLabel = stringResource(R.string.tasks_widget_add)
    val stackActions = LocalStackActions.current
    val interactive = size != WidgetSize.SMALL && size != WidgetSize.SLIM
    val actions = if (onOpen == null || !interactive) stackActions else {
        shown.mapIndexed { i, task -> CustomAccessibilityAction(tickLabels[i]) { tick(task); true } } +
            CustomAccessibilityAction(addLabel) { onOpen(true); true } + stackActions
    }
    CompositionLocalProvider(LocalStackActions provides actions) {
        WidgetSurface(modifier, islamic = false, description = description, onClick = onOpen?.let { open -> { open(false) } }) {
            when (size) {
                WidgetSize.SMALL, WidgetSize.SLIM -> SmallTasks(open.size, shown, more, numerals)
                WidgetSize.MEDIUM -> Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(0.42f).fillMaxHeight()) {
                        Glyph(NoorIcons.Checklist, colors.accentGlow, size = 22.dp)
                        Spacer(Modifier.weight(1f))
                        FitText(num(open.size, numerals), Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
                        Line(stringResource(R.string.tasks_widget_open_label), Noor.type.caption, colors.textSecondary)
                        Spacer(Modifier.height(NoorSpacing.sm))
                        AddTaskChip(addLabel, onClick = onOpen?.let { open -> { open(true) } })
                    }
                    Spacer(Modifier.width(NoorSpacing.md))
                    TaskLines(shown, more, ticking, numerals, onTick = onComplete?.let { tick }, Modifier.weight(0.58f).fillMaxHeight())
                }
                WidgetSize.LARGE -> Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(NoorIcons.Checklist, colors.accentGlow, size = 22.dp)
                        Spacer(Modifier.width(NoorSpacing.sm))
                        Line(title, Noor.type.titleSmall, colors.textPrimary, Modifier.weight(1f))
                        Line(num(open.size, numerals), Noor.type.title, colors.accentGlow)
                    }
                    Spacer(Modifier.height(NoorSpacing.md))
                    TaskLines(shown, more, ticking, numerals, onTick = onComplete?.let { tick }, Modifier.weight(1f).fillMaxWidth())
                    AddTaskChip(addLabel, onClick = onOpen?.let { open -> { open(true) } })
                }
            }
        }
    }
}

@Composable
private fun SmallTasks(open: Int, shown: List<NoorTask>, more: Int, numerals: NumeralStyle) {
    val colors = Noor.colors
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.Top) {
            Glyph(NoorIcons.Checklist, colors.accentGlow, size = 22.dp)
            Spacer(Modifier.weight(1f))
            FitText(num(open, numerals), Noor.type.display, colors.textPrimary, smallest = Noor.type.title.fontSize)
        }
        Spacer(Modifier.weight(1f))
        Line(stringResource(R.string.widget_tasks), Noor.type.label, colors.textSecondary)
        if (shown.isEmpty()) {
            Line(stringResource(R.string.tasks_widget_none), Noor.type.caption, colors.textTertiary, maxLines = 2)
        } else {
            shown.forEach { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(NoorShapes.pill).background(colors.accentGlow))
                    Spacer(Modifier.width(NoorSpacing.xs))
                    Line(task.title, Noor.type.caption, colors.textPrimary)
                }
            }
            if (more > 0) Line(stringResource(R.string.tasks_widget_more, num(more, numerals)), Noor.type.caption, colors.textTertiary)
        }
    }
}

/** The tasks one under another, each with the circle that ticks it off. */
@Composable
private fun TaskLines(
    shown: List<NoorTask>,
    more: Int,
    ticking: Set<Long>,
    numerals: NumeralStyle,
    onTick: ((NoorTask) -> Unit)?,
    modifier: Modifier,
) {
    val colors = Noor.colors
    if (shown.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Line(stringResource(R.string.tasks_widget_none), Noor.type.bodySmall, colors.textSecondary, maxLines = 2, align = TextAlign.Center)
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(NoorSpacing.xxs)) {
        shown.forEach { task ->
            val done = task.id in ticking
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(NoorShapes.pill)
                        .then(if (onTick != null && !done) Modifier.clickable(role = Role.Checkbox) { onTick(task) } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    WidgetTaskCircle(done)
                }
                Line(
                    task.title,
                    Noor.type.bodySmall,
                    if (done) colors.textTertiary else colors.textPrimary,
                    Modifier.weight(1f),
                )
            }
        }
        if (more > 0) {
            Line(stringResource(R.string.tasks_widget_more, num(more, numerals)), Noor.type.caption, colors.textTertiary, Modifier.padding(start = NoorSpacing.sm))
        }
    }
}

@Composable
private fun WidgetTaskCircle(done: Boolean) {
    val colors = Noor.colors
    val fill by animateColorAsState(if (done) colors.accent else colors.accent.copy(alpha = 0f), Noor.motion.quick(), label = "tick")
    Box(
        Modifier
            .size(20.dp)
            .clip(NoorShapes.pill)
            .background(fill)
            .border(1.5.dp, if (done) colors.accent else colors.textTertiary, NoorShapes.pill),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(NoorIcons.Check, null, tint = colors.onAccent, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun AddTaskChip(label: String, onClick: (() -> Unit)?) {
    val colors = Noor.colors
    Row(
        Modifier
            .glass(colors, NoorShapes.pill)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Plus, null, tint = colors.accentGlow, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(NoorSpacing.xxs))
        Line(label, Noor.type.caption, colors.textPrimary)
    }
}

// ---------------------------------------------------------------------------------------------
// Music
// ---------------------------------------------------------------------------------------------

/**
 * What plays, from Android's media sessions: the artwork, the title and the artist, and its
 * buttons. Without notification access NOOR knows only whether something plays, and says so,
 * with the way to allow it; the buttons still work. A tap on the card opens the app that plays.
 */
@Composable
internal fun MusicWidget(
    media: NowPlaying?,
    size: WidgetSize,
    modifier: Modifier,
    onOpen: (() -> Unit)?,
    onCommand: ((MediaCommand) -> Unit)?,
    onAllowAccess: (() -> Unit)?,
) {
    val colors = Noor.colors
    val title = stringResource(R.string.widget_music)
    if (media == null) {
        WidgetSurface(modifier, islamic = false, description = title, onClick = null) { Glyph(NoorIcons.Music, colors.accentGlow) }
        return
    }
    val song = media.title?.takeIf { media.detailed && it.isNotBlank() }
    val headline = song ?: stringResource(if (media.playing) R.string.music_widget_playing else R.string.music_widget_idle)
    val subline = when {
        song != null -> media.artist.orEmpty()
        !media.detailed -> stringResource(R.string.music_widget_allow)
        else -> stringResource(R.string.music_widget_open)
    }
    val playLabel = stringResource(if (media.playing) R.string.music_widget_pause else R.string.music_widget_play)
    val stackActions = LocalStackActions.current
    val actions = if (onCommand == null) stackActions else buildList {
        if (media.canSkipPrevious) add(CustomAccessibilityAction(stringResource(R.string.music_widget_previous)) { onCommand(MediaCommand.PREVIOUS); true })
        add(CustomAccessibilityAction(playLabel) { onCommand(MediaCommand.PLAY_PAUSE); true })
        if (media.canSkipNext) add(CustomAccessibilityAction(stringResource(R.string.music_widget_next)) { onCommand(MediaCommand.NEXT); true })
        if (!media.detailed && onAllowAccess != null) add(CustomAccessibilityAction(stringResource(R.string.music_widget_allow)) { onAllowAccess(); true })
        addAll(stackActions)
    }
    CompositionLocalProvider(LocalStackActions provides actions) {
        WidgetSurface(modifier, islamic = false, description = "$title. $headline. $subline", onClick = onOpen) {
            if (size == WidgetSize.SMALL || size == WidgetSize.SLIM) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        Artwork(media, Modifier.fillMaxHeight().aspectRatio(1f))
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(NoorSpacing.sm))
                    Line(headline, Noor.type.titleSmall, colors.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Line(subline, Noor.type.caption, colors.textSecondary, Modifier.weight(1f))
                        PlayButton(media.playing, playLabel, 36.dp, onClick = onCommand?.let { { it(MediaCommand.PLAY_PAUSE) } })
                    }
                }
            } else {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(media, Modifier.fillMaxHeight().aspectRatio(1f))
                    Spacer(Modifier.width(NoorSpacing.lg))
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        Line(title, Noor.type.label, colors.textSecondary)
                        Line(headline, Noor.type.title, colors.textPrimary)
                        Line(
                            subline,
                            Noor.type.bodySmall,
                            if (!media.detailed) colors.accentGlow else colors.textSecondary,
                            Modifier.then(if (!media.detailed && onAllowAccess != null) Modifier.clickable(role = Role.Button, onClick = onAllowAccess) else Modifier),
                        )
                        Spacer(Modifier.height(NoorSpacing.sm))
                        // Media buttons keep their direction in right-to-left, as players draw them.
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                                SkipButton(NoorIcons.SkipPrevious, stringResource(R.string.music_widget_previous), media.canSkipPrevious, onClick = onCommand?.let { { it(MediaCommand.PREVIOUS) } })
                                PlayButton(media.playing, playLabel, 44.dp, onClick = onCommand?.let { { it(MediaCommand.PLAY_PAUSE) } })
                                SkipButton(NoorIcons.SkipNext, stringResource(R.string.music_widget_next), media.canSkipNext, onClick = onCommand?.let { { it(MediaCommand.NEXT) } })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The artwork Android reports, or NOOR's music glyph on glass. */
@Composable
private fun Artwork(media: NowPlaying, modifier: Modifier) {
    val colors = Noor.colors
    val art = media.art
    val image = remember(art) { art?.asImageBitmap() }
    Box(modifier.clip(NoorShapes.medium).background(colors.glassStrong), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(NoorIcons.Music, null, tint = colors.accentGlow, modifier = Modifier.fillMaxSize(0.42f))
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, label: String, size: Dp, onClick: (() -> Unit)?) {
    val colors = Noor.colors
    Box(
        Modifier
            .size(size)
            .clip(NoorShapes.pill)
            .background(colors.accent)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) NoorIcons.Pause else NoorIcons.PlayFilled, null, tint = colors.onAccent, modifier = Modifier.size(size * 0.44f))
    }
}

@Composable
private fun SkipButton(icon: ImageVector, label: String, enabled: Boolean, onClick: (() -> Unit)?) {
    val colors = Noor.colors
    Box(
        Modifier
            .size(36.dp)
            .clip(NoorShapes.pill)
            .then(if (onClick != null && enabled) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) colors.textPrimary else colors.textTertiary, modifier = Modifier.size(20.dp))
    }
}
