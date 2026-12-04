package com.noor.launcher.feature.alarms

import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.getSystemService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.alarm.AlarmClock
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.AlarmPlanner
import com.noor.launcher.core.data.alarm.AlarmRing
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.alarm.WorkWeek
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.AlarmSound
import com.noor.launcher.core.model.NoorSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import javax.inject.Inject

/** What stops an alarm from ringing as it should, checked again whenever the screen comes back. */
data class AlarmChecks(
    val notifications: Boolean = true,
    val fullScreen: Boolean = true,
    val exact: Boolean = true,
    val volumeMuted: Boolean = false,
)

/** One alarm on the list and its page. */
data class AlarmCardState(
    val kind: AlarmKind,
    val enabled: Boolean,
    /** Its next ring; while it is off, the ring it would make, so the card can say when. */
    val next: AlarmRing?,
    /** The ring "skip the next one" would skip: the next one as if nothing were skipped. */
    val skipCandidate: AlarmRing?,
    /** The day being skipped, while that skip is still ahead. */
    val skippedDay: LocalDate?,
)

data class AlarmsUiState(
    val alarms: AlarmSettings,
    val cards: Map<AlarmKind, AlarmCardState>,
    /** The soonest ring of the alarms that are on. */
    val nextOverall: AlarmRing?,
    val hasLocation: Boolean,
    /** The work week of the user's region, which the work alarm follows unless days are chosen. */
    val regionWeek: Set<DayOfWeek>,
    val checks: AlarmChecks,
    /** The alarm ringing right now, if any. */
    val ringing: RingSpec?,
    val now: ZonedDateTime,
) {
    fun card(kind: AlarmKind): AlarmCardState = cards.getValue(kind)
}

/** The settings every alarm has, read and written alike for the three. */
internal data class AlarmCommon(
    val enabled: Boolean,
    val sound: AlarmSound,
    val snoozeMinutes: Int,
    val maxSnoozes: Int,
    val challenge: AlarmChallenge,
)

internal fun AlarmSettings.common(kind: AlarmKind): AlarmCommon = when (kind) {
    AlarmKind.FAJR -> AlarmCommon(fajr.enabled, fajr.sound, fajr.snoozeMinutes, fajr.maxSnoozes, fajr.challenge)
    AlarmKind.JUMUAH -> AlarmCommon(jumuah.enabled, jumuah.sound, jumuah.snoozeMinutes, jumuah.maxSnoozes, jumuah.challenge)
    AlarmKind.WORK -> AlarmCommon(work.enabled, work.sound, work.snoozeMinutes, work.maxSnoozes, work.challenge)
}

internal fun AlarmSettings.withCommon(kind: AlarmKind, c: AlarmCommon): AlarmSettings = when (kind) {
    AlarmKind.FAJR -> copy(
        fajr = fajr.copy(enabled = c.enabled, sound = c.sound, snoozeMinutes = c.snoozeMinutes, maxSnoozes = c.maxSnoozes, challenge = c.challenge),
    )
    AlarmKind.JUMUAH -> copy(
        jumuah = jumuah.copy(enabled = c.enabled, sound = c.sound, snoozeMinutes = c.snoozeMinutes, maxSnoozes = c.maxSnoozes, challenge = c.challenge),
    )
    AlarmKind.WORK -> copy(
        work = work.copy(enabled = c.enabled, sound = c.sound, snoozeMinutes = c.snoozeMinutes, maxSnoozes = c.maxSnoozes, challenge = c.challenge),
    )
}

/** The plan of every alarm at [now], pure, so the list and its tests agree on every rule. */
internal object AlarmsState {
    fun build(
        settings: NoorSettings,
        now: ZonedDateTime,
        regionWeek: Set<DayOfWeek>,
        checks: AlarmChecks,
        ringing: RingSpec?,
        dayFor: (LocalDate) -> com.noor.launcher.core.model.PrayerDay?,
    ): AlarmsUiState {
        val alarms = settings.alarms
        val cards = AlarmKind.entries.associateWith { kind ->
            val on = alarms.withCommon(kind, alarms.common(kind).copy(enabled = true))
            val next = AlarmPlanner.next(kind, now, on, settings.prayer, regionWeek, dayFor)
            val candidate = AlarmPlanner.next(kind, now, on.copy(skippedDays = on.skippedDays - kind), settings.prayer, regionWeek, dayFor)
            val skipped = alarms.skippedDays[kind]?.let(LocalDate::ofEpochDay)?.takeIf { it == candidate?.day }
            AlarmCardState(kind, alarms.common(kind).enabled, next, candidate, skipped)
        }
        return AlarmsUiState(
            alarms = alarms,
            cards = cards,
            nextOverall = cards.values.filter { it.enabled }.mapNotNull { it.next }.minByOrNull { it.at.toInstant() },
            hasLocation = settings.prayer.location != null,
            regionWeek = regionWeek,
            checks = checks,
            ringing = ringing,
            now = now,
        )
    }
}

@HiltViewModel
class AlarmsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val prayerRepository: PrayerRepository,
    private val engine: AlarmEngine,
    private val notifier: AlarmNotifier,
    private val clock: AlarmClock,
    private val ringing: AlarmRinging,
    private val time: TimeSource,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val checks = MutableStateFlow(AlarmChecks())

    val uiState: StateFlow<AlarmsUiState?> = combine(settingsRepository.settings, time.minuteTicks, checks, ringing.state) { settings, now, checks, ring ->
        AlarmsState.build(
            settings = settings,
            now = now,
            regionWeek = WorkWeek.forDevice(now.zone, Locale.getDefault()),
            checks = checks,
            ringing = (ring as? AlarmRinging.State.Ringing)?.spec,
            dayFor = { date -> prayerRepository.dayFor(date, settings.prayer) },
        )
    }.flowOn(io).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Reads again what Android allows: call when the screen comes back (the user may have changed it). */
    fun refreshChecks() {
        checks.value = AlarmChecks(
            notifications = notifier.canNotify(),
            fullScreen = notifier.canFullScreen(),
            exact = clock.canExact(),
            volumeMuted = context.getSystemService<AudioManager>()?.getStreamVolume(AudioManager.STREAM_ALARM) == 0,
        )
    }

    fun setEnabled(kind: AlarmKind, on: Boolean) = editCommon(kind) { it.copy(enabled = on) }

    fun setSnoozeMinutes(kind: AlarmKind, minutes: Int) = editCommon(kind) { it.copy(snoozeMinutes = minutes) }

    fun setMaxSnoozes(kind: AlarmKind, count: Int) = editCommon(kind) { it.copy(maxSnoozes = count) }

    fun setChallenge(kind: AlarmKind, challenge: AlarmChallenge) = editCommon(kind) { it.copy(challenge = challenge) }

    fun setVibrate(kind: AlarmKind, on: Boolean) = editCommon(kind) { it.copy(sound = it.sound.copy(vibrate = on)) }

    fun setRise(kind: AlarmKind, seconds: Int) = editCommon(kind) { it.copy(sound = it.sound.copy(riseSeconds = seconds)) }

    /** The sound picked in Android's list; null, or Android's own default, means the phone's alarm sound. */
    fun setSound(kind: AlarmKind, uri: Uri?) {
        viewModelScope.launch {
            val chosen = uri?.takeUnless { it == Settings.System.DEFAULT_ALARM_ALERT_URI }
            val title = chosen?.let { withContext(io) { runCatching { RingtoneManager.getRingtone(context, it)?.getTitle(context) }.getOrNull() } }
            editCommon(kind) { it.copy(sound = it.sound.copy(uri = chosen?.toString(), title = title)) }
        }
    }

    fun setFajrOffset(minutes: Int) = edit { it.copy(fajr = it.fajr.copy(offsetMinutes = minutes)) }

    fun toggleFajrDay(day: DayOfWeek) = edit {
        val days = it.fajr.days
        it.copy(fajr = it.fajr.copy(days = if (day in days) days - day else days + day))
    }

    fun setJumuahBefore(minutes: Int) = edit { it.copy(jumuah = it.jumuah.copy(minutesBefore = minutes)) }

    fun setKahfReminder(minuteOfDay: Int?) = edit { it.copy(jumuah = it.jumuah.copy(kahfReminderAt = minuteOfDay)) }

    fun setWorkTime(minuteOfDay: Int) = edit { it.copy(work = it.work.copy(timeOfDay = minuteOfDay.mod(AlarmSettings.MINUTES_PER_DAY))) }

    /** Follow the region's work week (null), or start choosing days from it. */
    fun setWorkFollowsRegion(follow: Boolean, regionWeek: Set<DayOfWeek>) =
        edit { it.copy(work = it.work.copy(days = if (follow) null else (it.work.days ?: regionWeek))) }

    fun toggleWorkDay(day: DayOfWeek, regionWeek: Set<DayOfWeek>) = edit {
        val days = it.work.days ?: regionWeek
        it.copy(work = it.work.copy(days = if (day in days) days - day else days + day))
    }

    fun setWakeCheck(minutes: Int) = edit { it.copy(fajr = it.fajr.copy(wakeCheckMinutes = minutes)) }

    fun setBedtime(hours: Int) = edit { it.copy(bedtimeHours = hours) }

    /** Skips [day], the day of the alarm's next ring. */
    fun skip(kind: AlarmKind, day: LocalDate) = edit { it.copy(skippedDays = it.skippedDays + (kind to day.toEpochDay())) }

    fun undoSkip(kind: AlarmKind) = edit { it.copy(skippedDays = it.skippedDays - kind) }

    fun preview(kind: AlarmKind) {
        viewModelScope.launch(io) { engine.preview(kind) }
    }

    private fun editCommon(kind: AlarmKind, transform: (AlarmCommon) -> AlarmCommon) =
        edit { it.withCommon(kind, transform(it.common(kind))) }

    private fun edit(transform: (AlarmSettings) -> AlarmSettings) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(alarms = transform(it.alarms)) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
