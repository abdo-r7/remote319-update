package com.noor.launcher.feature.alarms

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.ChipsRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorTimeWheel
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.StepperRow
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.WeekdayPicker
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.remainingText
import com.noor.launcher.core.ui.use24HourClock
import java.time.DayOfWeek
import java.time.Duration
import java.time.format.TextStyle

/**
 * One alarm's page, laid out as an iOS settings page: what it does and when it rings next at the
 * top, then its time, days, sound, snooze and how it stops. Every change applies at once.
 */
@Composable
internal fun AlarmPage(
    kind: AlarmKind,
    state: AlarmsUiState,
    viewModel: AlarmsViewModel,
    onBack: () -> Unit,
    onEnable: (AlarmKind, Boolean) -> Unit,
    onOpenSettings: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = state.card(kind)
    val common = state.alarms.common(kind)
    val needsLocation = kind != AlarmKind.WORK && !state.hasLocation
    Column(modifier.fillMaxSize()) {
        NoorTopBar(stringResource(kind.nameRes()), onBack = onBack, backLabel = stringResource(R.string.alarms_back))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NoorSpacing.xxxl)) {
            PageHero(card, state)
            if (needsLocation) {
                Column(Modifier.padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.md)) {
                    Text(stringResource(R.string.alarms_needs_location), style = Noor.type.body, color = Noor.colors.textSecondary)
                    Spacer(Modifier.heightIn(min = NoorSpacing.sm))
                    NoorSecondaryButton(
                        stringResource(R.string.alarms_set_location),
                        onClick = { onOpenSettings(AlarmsDestinations.SETTINGS_LOCATION) },
                        icon = NoorIcons.Location,
                    )
                }
            }
            Spacer(Modifier.heightIn(min = NoorSpacing.md))
            GlassGroup {
                ToggleRow(
                    stringResource(R.string.alarms_enabled),
                    checked = card.enabled,
                    onCheckedChange = { onEnable(kind, it) },
                    subtitle = stringResource(kind.taglineRes()),
                    icon = kind.icon(),
                    iconTint = if (kind == AlarmKind.WORK) Noor.colors.accentGlow else Noor.colors.islamic,
                    enabled = !needsLocation || card.enabled,
                )
            }
            when (kind) {
                AlarmKind.FAJR -> FajrSections(state, viewModel)
                AlarmKind.JUMUAH -> JumuahTime(state, viewModel)
                AlarmKind.WORK -> WorkSections(state, viewModel)
            }
            SoundSection(kind, common.sound, viewModel)
            SnoozeSection(kind, common, viewModel)
            SectionHeader(stringResource(R.string.alarms_section_stop))
            GlassGroup {
                val challenges = AlarmChallenge.entries
                ChipsRow(
                    title = stringResource(R.string.alarms_challenge),
                    subtitle = stringResource(common.challenge.hintRes()),
                    options = challenges.map { stringResource(it.nameRes()) },
                    selected = challenges.indexOf(common.challenge),
                    onSelect = { viewModel.setChallenge(kind, challenges[it]) },
                    icon = NoorIcons.Hand,
                )
            }
            when (kind) {
                AlarmKind.FAJR -> WakeCheckSection(state, viewModel)
                AlarmKind.JUMUAH -> KahfSection(state, viewModel)
                AlarmKind.WORK -> Unit
            }
            MoreSection(card, state, viewModel)
        }
    }
}

/** The alarm's moment as a small sky, with its next ring large on it. */
@Composable
private fun PageHero(card: AlarmCardState, state: AlarmsUiState) {
    val next = card.next
    val zone = state.now.zone
    val hour = (next?.at ?: state.now).withZoneSameInstant(zone).hour
    val instant = state.now.toInstant()
    Box(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .clip(NoorShapes.large),
    ) {
        NoorDynamicWallpaper(
            card.kind.sky(hour),
            moonIllumination = MoonPhase.illumination(instant).toFloat(),
            moonWaxing = MoonPhase.isWaxing(instant),
            animated = false,
            modifier = Modifier.matchParentSize(),
        )
        // The day sky is bright: a soft shade under the text keeps it as legible as on the night.
        val shade = Noor.colors.background
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(shade.copy(alpha = HERO_SHADE_TOP), shade.copy(alpha = HERO_SHADE_BOTTOM)))),
        )
        Column(Modifier.fillMaxWidth().padding(NoorSpacing.xl), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
            // Room for the moon above the time: the sky is part of the picture.
            Spacer(Modifier.height(NoorSpacing.xxl))
            if (next == null) {
                Text(stringResource(R.string.alarms_never), style = Noor.type.title, color = Noor.colors.textPrimary)
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    clockText(next.at, zone),
                    style = Noor.type.clock,
                    color = if (card.enabled) Noor.colors.textPrimary else Noor.colors.textSecondary,
                    modifier = Modifier.semantics { heading() },
                )
                periodText(next.at, zone)?.let {
                    Text(it, style = Noor.type.title, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.md))
                }
            }
            val day = dayText(next.localDay(state), state.now.toLocalDate())
            val line = if (card.enabled) {
                "$day · ${remainingText(Duration.between(state.now, next.at).toMinutes().coerceAtLeast(0))}"
            } else {
                stringResource(R.string.alarms_would_ring, day)
            }
            Text(line, style = Noor.type.body, color = Noor.colors.textPrimary)
            if (card.kind != AlarmKind.WORK) {
                Text(cardDetail(card, state), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun FajrSections(state: AlarmsUiState, viewModel: AlarmsViewModel) {
    val fajr = state.alarms.fajr
    SectionHeader(stringResource(R.string.alarms_section_time))
    GlassGroup {
        val choices = AlarmSettings.fajrOffsetChoices
        val index = choices.indexOf(fajr.offsetMinutes).takeIf { it >= 0 } ?: choices.indexOf(0)
        StepperRow(
            title = stringResource(R.string.alarms_offset),
            value = fajrOffsetText(fajr.offsetMinutes),
            onDecrease = choices.getOrNull(index - 1)?.let { earlier -> { viewModel.setFajrOffset(earlier) } },
            onIncrease = choices.getOrNull(index + 1)?.let { later -> { viewModel.setFajrOffset(later) } },
            decreaseLabel = stringResource(R.string.alarms_earlier),
            increaseLabel = stringResource(R.string.alarms_later),
            subtitle = stringResource(R.string.alarms_offset_hint),
        )
    }
    SectionHeader(stringResource(R.string.alarms_section_days))
    GlassGroup {
        DaysPicker(fajr.days, onToggle = viewModel::toggleFajrDay)
    }
    Footnote(daysSummary(fajr.days))
}

@Composable
private fun JumuahTime(state: AlarmsUiState, viewModel: AlarmsViewModel) {
    val jumuah = state.alarms.jumuah
    SectionHeader(stringResource(R.string.alarms_section_time))
    GlassGroup {
        val choices = AlarmSettings.jumuahBeforeChoices
        val index = choices.indexOf(jumuah.minutesBefore).takeIf { it >= 0 } ?: choices.indexOf(DEFAULT_JUMUAH_BEFORE)
        // Fewer minutes before the adhan rings later; more rings earlier.
        StepperRow(
            title = stringResource(R.string.alarms_jumuah_before),
            value = durationText(jumuah.minutesBefore),
            onDecrease = choices.getOrNull(index - 1)?.let { fewer -> { viewModel.setJumuahBefore(fewer) } },
            onIncrease = choices.getOrNull(index + 1)?.let { more -> { viewModel.setJumuahBefore(more) } },
            decreaseLabel = stringResource(R.string.alarms_later),
            increaseLabel = stringResource(R.string.alarms_earlier),
            subtitle = stringResource(R.string.alarms_jumuah_hint),
        )
    }
}

@Composable
private fun WorkSections(state: AlarmsUiState, viewModel: AlarmsViewModel) {
    val work = state.alarms.work
    SectionHeader(stringResource(R.string.alarms_section_time))
    GlassGroup {
        TimeWheel(work.timeOfDay, viewModel::setWorkTime)
    }
    SectionHeader(stringResource(R.string.alarms_section_days))
    GlassGroup {
        val follows = work.days == null
        ToggleRow(
            stringResource(R.string.alarms_region_week),
            checked = follows,
            onCheckedChange = { viewModel.setWorkFollowsRegion(it, state.regionWeek) },
            subtitle = stringResource(R.string.alarms_region_days_hint, daysSummary(state.regionWeek)),
            icon = NoorIcons.Globe,
        )
        GroupDivider()
        DaysPicker(work.days ?: state.regionWeek, onToggle = { viewModel.toggleWorkDay(it, state.regionWeek) })
    }
    Footnote(daysSummary(work.days ?: state.regionWeek))
}

/** The week from the locale's first day, as round toggles. */
@Composable
private fun DaysPicker(days: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val order = weekOrder()
    WeekdayPicker(
        labels = order.map { dayName(it, TextStyle.NARROW) },
        descriptions = order.map { dayName(it) },
        selected = order.map { it in days },
        onToggle = { onToggle(order[it]) },
    )
}

/** Hours and minutes on wheels, in the user's clock and numerals. */
@Composable
private fun TimeWheel(minuteOfDay: Int, onChange: (Int) -> Unit) {
    val numerals = LocalAppearance.current.numerals
    NoorTimeWheel(
        minuteOfDay = minuteOfDay,
        use24Hour = use24HourClock(),
        onChange = onChange,
        number = { NoorFormat.number(it.toLong(), numerals) },
        amLabel = stringResource(R.string.alarms_am),
        pmLabel = stringResource(R.string.alarms_pm),
        hourLabel = stringResource(R.string.alarms_hour),
        minuteLabel = stringResource(R.string.alarms_minute),
    )
}

@Composable
private fun SoundSection(kind: AlarmKind, sound: com.noor.launcher.core.model.AlarmSound, viewModel: AlarmsViewModel) {
    val pickerTitle = stringResource(R.string.alarms_sound_picker_title)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            viewModel.setSound(kind, uri)
        }
    }
    SectionHeader(stringResource(R.string.alarms_section_sound))
    GlassGroup {
        NavigationRow(
            stringResource(R.string.alarms_sound),
            icon = NoorIcons.Bell,
            value = sound.title ?: stringResource(R.string.alarms_sound_default),
            onClick = {
                // Android's own list of alarm sounds, with its default first; silence is not offered.
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, sound.uri?.toUri() ?: Settings.System.DEFAULT_ALARM_ALERT_URI)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickerTitle)
                try {
                    picker.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    // No sound picker on this phone: the alarm keeps the phone's alarm sound.
                }
            },
        )
        GroupDivider()
        ToggleRow(stringResource(R.string.alarms_vibrate), checked = sound.vibrate, onCheckedChange = { viewModel.setVibrate(kind, it) })
        GroupDivider()
        val rises = AlarmSettings.riseChoices
        ChipsRow(
            title = stringResource(R.string.alarms_rise),
            subtitle = stringResource(R.string.alarms_rise_hint),
            options = rises.map { riseText(it) },
            selected = rises.indexOf(sound.riseSeconds).coerceAtLeast(0),
            onSelect = { viewModel.setRise(kind, rises[it]) },
        )
    }
}

@Composable
private fun riseText(seconds: Int): String = when {
    seconds == 0 -> stringResource(R.string.alarms_rise_none)
    seconds % SECONDS_PER_MINUTE == 0 -> stringResource(R.string.alarms_minutes_short, number(seconds / SECONDS_PER_MINUTE))
    else -> stringResource(R.string.alarms_seconds_short, number(seconds))
}

@Composable
private fun SnoozeSection(kind: AlarmKind, common: AlarmCommon, viewModel: AlarmsViewModel) {
    SectionHeader(stringResource(R.string.alarms_section_snooze))
    GlassGroup {
        val lengths = AlarmSettings.snoozeChoices
        ChipsRow(
            title = stringResource(R.string.alarms_snooze_length),
            options = lengths.map { stringResource(R.string.alarms_minutes_short, number(it)) },
            selected = lengths.indexOf(common.snoozeMinutes).coerceAtLeast(0),
            onSelect = { viewModel.setSnoozeMinutes(kind, lengths[it]) },
            icon = NoorIcons.Clock,
        )
        GroupDivider()
        val counts = AlarmSettings.maxSnoozeChoices
        ChipsRow(
            title = stringResource(R.string.alarms_snooze_count),
            options = counts.map { if (it == 0) stringResource(R.string.alarms_snooze_none) else pluralStringResource(R.plurals.alarms_times, it, number(it)) },
            selected = counts.indexOf(common.maxSnoozes).coerceAtLeast(0),
            onSelect = { viewModel.setMaxSnoozes(kind, counts[it]) },
            icon = NoorIcons.Refresh,
        )
    }
    when (kind) {
        AlarmKind.FAJR -> Footnote(stringResource(R.string.alarms_snooze_fajr_note))
        AlarmKind.JUMUAH -> Footnote(stringResource(R.string.alarms_snooze_jumuah_note))
        AlarmKind.WORK -> Unit
    }
}

@Composable
private fun WakeCheckSection(state: AlarmsUiState, viewModel: AlarmsViewModel) {
    SectionHeader(stringResource(R.string.alarms_section_wake))
    GlassGroup {
        val choices = AlarmSettings.wakeCheckChoices
        ChipsRow(
            title = stringResource(R.string.alarms_wake_check),
            subtitle = stringResource(R.string.alarms_wake_check_hint),
            options = choices.map { if (it == 0) stringResource(R.string.alarms_bedtime_off) else stringResource(R.string.alarms_minutes_short, number(it)) },
            selected = choices.indexOf(state.alarms.fajr.wakeCheckMinutes).coerceAtLeast(0),
            onSelect = { viewModel.setWakeCheck(choices[it]) },
            icon = NoorIcons.Bell,
        )
    }
}

@Composable
private fun KahfSection(state: AlarmsUiState, viewModel: AlarmsViewModel) {
    val at = state.alarms.jumuah.kahfReminderAt
    SectionHeader(stringResource(R.string.alarms_section_kahf))
    GlassGroup {
        ToggleRow(
            stringResource(R.string.alarms_kahf_reminder),
            checked = at != null,
            onCheckedChange = { viewModel.setKahfReminder(if (it) DEFAULT_KAHF_AT else null) },
            subtitle = stringResource(R.string.alarms_kahf_hint),
            icon = NoorIcons.Quran,
            iconTint = Noor.colors.islamic,
        )
        if (at != null) {
            GroupDivider()
            TimeWheel(at, onChange = { viewModel.setKahfReminder(it) })
        }
    }
}

@Composable
private fun MoreSection(card: AlarmCardState, state: AlarmsUiState, viewModel: AlarmsViewModel) {
    val today = state.now.toLocalDate()
    val skipped = card.skippedDay
    val candidate = card.skipCandidate
    SectionHeader(stringResource(R.string.alarms_section_more))
    GlassGroup {
        if (card.enabled && skipped != null) {
            ButtonRow(stringResource(R.string.alarms_unskip, dayText(skipped, today)), icon = NoorIcons.Refresh) { viewModel.undoSkip(card.kind) }
            GroupDivider()
        } else if (card.enabled && candidate != null) {
            ButtonRow(stringResource(R.string.alarms_skip_next, dayText(candidate.day, today)), icon = NoorIcons.Forward) {
                viewModel.skip(card.kind, candidate.day)
            }
            GroupDivider()
        }
        ButtonRow(stringResource(R.string.alarms_preview), icon = NoorIcons.Play, enabled = card.next != null) { viewModel.preview(card.kind) }
    }
    Footnote(stringResource(R.string.alarms_preview_hint))
}

/** A grey note under a group, as iOS writes under its settings groups. */
@Composable
private fun Footnote(text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.screen + NoorSpacing.xs, vertical = NoorSpacing.sm)) {
        Icon(NoorIcons.Info, contentDescription = null, tint = Noor.colors.textTertiary, modifier = Modifier.size(NoorSizes.iconSmall).padding(top = 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Text(text, style = Noor.type.caption, color = Noor.colors.textSecondary)
    }
}

private const val HERO_SHADE_TOP = 0.05f
private const val HERO_SHADE_BOTTOM = 0.45f
private const val DEFAULT_JUMUAH_BEFORE = 60

/** The Kahf reminder starts at nine on Friday morning. */
private const val DEFAULT_KAHF_AT = 9 * 60
private const val SECONDS_PER_MINUTE = 60
