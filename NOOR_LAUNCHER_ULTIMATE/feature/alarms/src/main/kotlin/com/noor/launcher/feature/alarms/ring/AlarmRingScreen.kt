package com.noor.launcher.feature.alarms.ring

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.RingPurpose
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.alarm.SnoozeBlock
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.component.HoldToConfirmButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.designsystem.wallpaper.NoorSky
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.feature.alarms.R
import com.noor.launcher.feature.alarms.clockText
import com.noor.launcher.feature.alarms.durationText
import com.noor.launcher.feature.alarms.icon
import com.noor.launcher.feature.alarms.nameRes
import com.noor.launcher.feature.alarms.number
import com.noor.launcher.feature.alarms.periodText
import com.noor.launcher.feature.alarms.sky
import com.noor.launcher.feature.alarms.timeText
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The screen of a ringing alarm, over the lock screen. It follows [AlarmRinging]: the ring, then
 * what came of it (snoozed until a time, or stopped, with the dhikr of the moment). [initialSpec]
 * is the ring the screen was opened for, shown until the ring service reports it. [onOpenIslamic]
 * opens a page of the Islamic Center (the phone is unlocked first).
 */
@Composable
fun AlarmRingRoute(
    initialSpec: RingSpec?,
    onFinish: () -> Unit,
    onOpenIslamic: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlarmRingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val shown = when (val s = state) {
        is AlarmRinging.State.Ringing -> RingScreenState.Ringing(s.spec)
        is AlarmRinging.State.Ended -> {
            val until = s.snoozedUntil
            when {
                s.ending == AlarmRinging.Ending.DISMISSED -> RingScreenState.Stopped(s.spec)
                until != null -> RingScreenState.Snoozed(s.spec, until)
                // Replaced by another ring, which follows at once; or silenced with no snooze left.
                else -> RingScreenState.Gone
            }
        }
        AlarmRinging.State.Idle -> initialSpec?.let { RingScreenState.Ringing(it) } ?: RingScreenState.Gone
    }
    val spec = shown.spec
    if (spec != null) LaunchedEffect(spec.kind) { viewModel.load(spec.kind) }
    val close = {
        viewModel.clear()
        onFinish()
    }
    // A ringing alarm is stopped or snoozed from its buttons, not by Back.
    BackHandler { if (shown !is RingScreenState.Ringing) close() }
    // Nothing to show: the ring ended without a snooze, or was replaced by another ring, which
    // arrives a moment later. Close only if nothing has come by then.
    val latest by rememberUpdatedState(shown)
    LaunchedEffect(shown is RingScreenState.Gone) {
        if (shown is RingScreenState.Gone) {
            delay(GONE_GRACE_MS)
            if (latest is RingScreenState.Gone) close()
        }
    }
    AlarmRingScreen(
        shown = shown,
        now = now,
        content = content,
        onSnooze = { if (!viewModel.snooze()) close() },
        onStop = { if (!viewModel.dismiss()) close() },
        onDone = close,
        onOpenIslamic = { destination ->
            viewModel.clear()
            onOpenIslamic(destination)
        },
        modifier = modifier,
    )
}

/** What the ring screen shows. */
sealed interface RingScreenState {
    val spec: RingSpec?

    data class Ringing(override val spec: RingSpec) : RingScreenState

    data class Snoozed(override val spec: RingSpec, val until: Long) : RingScreenState

    data class Stopped(override val spec: RingSpec) : RingScreenState

    data object Gone : RingScreenState {
        override val spec: RingSpec? = null
    }
}

@Composable
fun AlarmRingScreen(
    shown: RingScreenState,
    now: ZonedDateTime,
    content: RingContent,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit,
    onOpenIslamic: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = shown.spec ?: return
    val zone = runCatching { ZoneId.of(spec.zone) }.getOrDefault(now.zone)
    val instant = now.toInstant()
    BoxWithConstraints(modifier.fillMaxSize().background(Noor.colors.background)) {
        // The clock is wide: it starts below the moon rather than across it.
        val clockTop = NoorSky.moonBottom(maxWidth, maxHeight) + NoorSpacing.md
        NoorDynamicWallpaper(
            spec.kind.sky(now.hour),
            moonIllumination = MoonPhase.illumination(instant).toFloat(),
            moonWaxing = MoonPhase.isWaxing(instant),
            animated = !Noor.motion.reduced,
        )
        // A soft shade from the middle down keeps the buttons and texts legible on the bright day sky.
        val shade = Noor.colors.background
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(shade.copy(alpha = SHADE_TOP), shade.copy(alpha = SHADE_BOTTOM)))),
        )
        val motion = Noor.motion
        AnimatedContent(
            targetState = shown,
            contentKey = { it::class },
            transitionSpec = { fadeIn(motion.emphasized()) togetherWith fadeOut(motion.quick()) },
            label = "ring-state",
        ) { state ->
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                when (state) {
                    is RingScreenState.Ringing -> Ringing(state.spec, now, zone, content, onSnooze, onStop, clockTop)
                    is RingScreenState.Snoozed -> Snoozed(state.spec, state.until, zone, onDone)
                    is RingScreenState.Stopped -> Stopped(state.spec, content, onDone, onOpenIslamic)
                    RingScreenState.Gone -> Unit
                }
            }
        }
    }
}

@Composable
private fun Ringing(
    spec: RingSpec,
    now: ZonedDateTime,
    zone: ZoneId,
    content: RingContent,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    clockTop: Dp,
) {
    var challenge by rememberSaveable(spec.at) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // clockTop is measured from the top of the screen; this column starts below the status bar.
        val above = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + NoorSpacing.lg
        LabelAndClock(clockTop = clockTop - above, label = { AlarmLabel(spec) }, clock = { BigClock(now, zone) })
        Text(
            "${NoorFormat.weekday(now.toLocalDate(), currentLocale())} · ${NoorFormat.gregorian(now.toLocalDate(), currentLocale(), LocalAppearance.current.numerals)}",
            style = Noor.type.body,
            color = Noor.colors.textSecondary,
        )
        Spacer(Modifier.heightIn(min = NoorSpacing.xxl))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        ) {
            when (spec.kind) {
                AlarmKind.FAJR -> FajrWords(spec, now)
                AlarmKind.JUMUAH -> JumuahWords(spec, now, content)
                AlarmKind.WORK -> WorkWords(now)
            }
        }
        Spacer(Modifier.heightIn(min = NoorSpacing.lg))
        if (challenge) {
            MathChallengePanel(seed = spec.at, onSolved = onStop)
        } else {
            Controls(spec, now, onSnooze, onStop, onChallenge = { challenge = true })
        }
    }
}

/** The alarm's name on top, and the clock below it: [NoorSpacing.xxl] below, or from [clockTop] down. */
@Composable
private fun LabelAndClock(clockTop: Dp, label: @Composable () -> Unit, clock: @Composable () -> Unit) {
    Layout(contents = listOf(label, clock), modifier = Modifier.fillMaxWidth()) { (labelParts, clockParts), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val labels = labelParts.map { it.measure(loose) }
        val clocks = clockParts.map { it.measure(loose) }
        val clockY = maxOf((labels.maxOfOrNull { it.height } ?: 0) + NoorSpacing.xxl.roundToPx(), clockTop.roundToPx())
        val width = constraints.maxWidth
        layout(width, clockY + (clocks.maxOfOrNull { it.height } ?: 0)) {
            labels.forEach { it.place((width - it.width) / 2, 0) }
            clocks.forEach { it.place((width - it.width) / 2, clockY) }
        }
    }
}

/** The alarm's name and icon, and "Test" when it is a try-out from settings. */
@Composable
private fun AlarmLabel(spec: RingSpec) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val tint = if (spec.kind == AlarmKind.WORK) Noor.colors.accentGlow else Noor.colors.islamic
        Icon(spec.kind.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(NoorSpacing.sm))
        Text(stringResource(spec.kind.nameRes()), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
        if (spec.purpose == RingPurpose.PREVIEW) {
            Spacer(Modifier.size(NoorSpacing.sm))
            Text(
                stringResource(R.string.ring_preview_badge),
                style = Noor.type.label,
                color = Noor.colors.onAccent,
                modifier = Modifier
                    .glass(Noor.colors, NoorShapes.pill, strong = true)
                    .background(Noor.colors.accent.copy(alpha = BADGE_ALPHA), NoorShapes.pill)
                    .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.xxs),
            )
        }
    }
}

@Composable
private fun BigClock(now: ZonedDateTime, zone: ZoneId) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(clockText(now, zone), style = Noor.type.nightClock, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
        periodText(now, zone)?.let {
            Text(it, style = Noor.type.title, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.lg))
        }
    }
}

/** The tathwib of the Fajr adhan, and how long until sunrise ends the time of Fajr. */
@Composable
private fun FajrWords(spec: RingSpec, now: ZonedDateTime) {
    Text(
        stringResource(R.string.ring_fajr_call),
        style = Noor.type.quranHeading,
        color = Noor.colors.islamic,
        textAlign = TextAlign.Center,
    )
    val sunrise = spec.sunrise?.let { Instant.ofEpochMilli(it) }
    if (sunrise != null && sunrise.isAfter(now.toInstant())) {
        Text(
            stringResource(R.string.ring_sunrise_in, remainingText(Duration.between(now.toInstant(), sunrise).toMinutes())),
            style = Noor.type.body,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/** The countdown to the Jumu'ah adhan and the verse that calls to it. */
@Composable
private fun JumuahWords(spec: RingSpec, now: ZonedDateTime, content: RingContent) {
    val adhan = spec.prayerTime?.let { Instant.ofEpochMilli(it) }
    if (adhan != null && adhan.isAfter(now.toInstant())) {
        Text(
            stringResource(R.string.ring_jumuah_in, remainingText(Duration.between(now.toInstant(), adhan).toMinutes())),
            style = Noor.type.title,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
    content.verse?.let { verse ->
        Column(
            Modifier.fillMaxWidth().glass(Noor.colors, NoorShapes.large, islamicTint = true).padding(NoorSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(verse.text, style = Noor.type.dhikr, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.ring_verse_ref, number(verse.ref.ayah)),
                style = Noor.type.caption,
                color = Noor.colors.textSecondary,
            )
        }
    }
}

/** A greeting for the hour, and nothing private: the screen may be seen over the lock screen. */
@Composable
private fun WorkWords(now: ZonedDateTime) {
    val greeting = if (now.hour in MORNING) R.string.ring_work_greeting_morning else R.string.ring_work_greeting_evening
    Text(stringResource(greeting), style = Noor.type.headline, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
    Text(stringResource(R.string.ring_work_line), style = Noor.type.body, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
}

/** Snooze (or why there is none) above the stop button the alarm's challenge asks for. */
@Composable
private fun Controls(spec: RingSpec, now: ZonedDateTime, onSnooze: () -> Unit, onStop: () -> Unit, onChallenge: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        when (spec.snoozeBlock(now.toInstant().toEpochMilli())) {
            null -> NoorSecondaryButton(
                stringResource(R.string.ring_snooze, durationText(spec.snoozeMinutes)),
                onClick = onSnooze,
                modifier = Modifier.fillMaxWidth(),
                icon = NoorIcons.Clock,
            )
            // No snooze was ever allowed: nothing to explain.
            SnoozeBlock.NONE_LEFT -> if (spec.maxSnoozes > 0) Note(stringResource(R.string.ring_no_snooze_left))
            SnoozeBlock.DEADLINE -> Note(
                stringResource(if (spec.kind == AlarmKind.JUMUAH) R.string.ring_no_snooze_adhan else R.string.ring_no_snooze_sunrise),
            )
        }
        when (spec.challenge) {
            AlarmChallenge.NONE -> NoorPrimaryButton(stringResource(R.string.ring_stop), onClick = onStop, modifier = Modifier.fillMaxWidth())
            AlarmChallenge.HOLD -> HoldToConfirmButton(
                text = stringResource(R.string.ring_stop),
                hint = stringResource(R.string.ring_hold_hint),
                onConfirm = onStop,
                modifier = Modifier.fillMaxWidth(),
                holdMillis = HOLD_MS,
            )
            AlarmChallenge.MATH -> {
                NoorPrimaryButton(stringResource(R.string.ring_stop), onClick = onChallenge, modifier = Modifier.fillMaxWidth())
                Note(stringResource(R.string.ring_math_start))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
}

/** "Snoozed until 4:25", then the screen goes away on its own. */
@Composable
private fun Snoozed(spec: RingSpec, until: Long, zone: ZoneId, onDone: () -> Unit) {
    LaunchedEffect(until) {
        delay(SNOOZED_CLOSE_MS)
        onDone()
    }
    Column(
        Modifier.fillMaxSize().padding(NoorSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AlarmLabel(spec)
        Spacer(Modifier.heightIn(min = NoorSpacing.xl))
        Icon(NoorIcons.Clock, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(44.dp))
        Spacer(Modifier.heightIn(min = NoorSpacing.md))
        val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(until), zone)
        Text(
            stringResource(R.string.ring_snoozed_until, timeText(at, zone)),
            style = Noor.type.headline,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.heightIn(min = NoorSpacing.xxl))
        NoorPrimaryButton(stringResource(R.string.ring_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
    }
}

/** After the alarm is stopped: the dhikr of the moment, from Hisn al-Muslim, and where to go next. */
@Composable
private fun Stopped(spec: RingSpec, content: RingContent, onDone: () -> Unit, onOpenIslamic: (String) -> Unit) {
    LaunchedEffect(spec.at) {
        delay(STOPPED_CLOSE_MS)
        onDone()
    }
    val title = when (spec.kind) {
        AlarmKind.FAJR -> R.string.ring_after_fajr_title
        AlarmKind.JUMUAH -> R.string.ring_after_jumuah_title
        AlarmKind.WORK -> R.string.ring_after_work_title
    }
    Column(Modifier.fillMaxSize().padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
        AlarmLabel(spec)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = NoorSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.md, Alignment.CenterVertically),
        ) {
            Icon(NoorIcons.EightPointStar, contentDescription = null, tint = Noor.colors.islamic, modifier = Modifier.size(36.dp))
            Text(stringResource(title), style = Noor.type.headline, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
            content.dhikr?.let { dhikr ->
                Column(
                    Modifier.fillMaxWidth().glass(Noor.colors, NoorShapes.large, islamicTint = true).padding(NoorSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
                ) {
                    Text(dhikr.arabic, style = Noor.type.dhikr, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
                    if (!isArabicUi() && dhikr.translation.isNotBlank()) {
                        Text(dhikr.translation, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
                    }
                    Text(stringResource(R.string.ring_source_hisn), style = Noor.type.caption, color = Noor.colors.textTertiary)
                }
            }
            val asks = spec.kind == AlarmKind.FAJR && spec.wakeCheckMinutes > 0 &&
                (spec.purpose == RingPurpose.ALARM || spec.purpose == RingPurpose.SNOOZE)
            if (asks) {
                Text(
                    stringResource(R.string.ring_wake_check_note, durationText(spec.wakeCheckMinutes)),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
            content.chapter?.let { chapter ->
                NoorSecondaryButton(
                    stringResource(R.string.ring_all_adhkar),
                    onClick = { onOpenIslamic(NoorScreens.islamicAdhkar(chapter)) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = NoorIcons.Hand,
                )
            }
            if (spec.kind == AlarmKind.JUMUAH) {
                NoorSecondaryButton(
                    stringResource(R.string.ring_open_kahf),
                    onClick = { onOpenIslamic(NoorScreens.islamicQuran(KAHF_SURAH, 1)) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = NoorIcons.Quran,
                )
            }
            NoorPrimaryButton(stringResource(R.string.ring_done), onClick = onDone, modifier = Modifier.fillMaxWidth())
        }
    }
}

private const val SHADE_TOP = 0.1f
private const val SHADE_BOTTOM = 0.6f
private const val BADGE_ALPHA = 0.85f
private const val HOLD_MS = 3_000
private const val SNOOZED_CLOSE_MS = 5_000L
private const val GONE_GRACE_MS = 600L

/** The dhikr stays a while for reading, then the screen gives the lock screen back. */
private const val STOPPED_CLOSE_MS = 120_000L
private val MORNING = 3..11
