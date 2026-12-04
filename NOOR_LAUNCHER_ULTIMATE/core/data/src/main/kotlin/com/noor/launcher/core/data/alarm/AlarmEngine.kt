package com.noor.launcher.core.data.alarm

import android.content.Context
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerDay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs NOOR's alarms: plans them with [AlarmPlanner], arms them with [AlarmClock], keeps what is
 * armed in [AlarmVault] and starts the ring service when one goes off.
 *
 * Plans are made again whenever an alarm rings, the settings change, the clock or zone moves, or
 * the phone restarts. Before the first unlock after a restart the settings cannot be read, so the
 * alarms are armed again from the vault, which holds the next three rings of each.
 */
@Singleton
class AlarmEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val prayerRepository: PrayerRepository,
    private val clock: AlarmClock,
    private val vault: AlarmVault,
    private val notifier: AlarmNotifier,
    private val time: TimeSource,
) {
    private val mutex = Mutex()

    private fun nowMs(): Long = time.now().toInstant().toEpochMilli()

    /** Plans every alarm again and arms what comes next; cancels what is off. */
    suspend fun reschedule() = mutex.withLock { replan() }

    /**
     * After a restart or an update. Alarms that came due while the phone was off ring now when they
     * are at most ten minutes late, and are reported missed when later; then all are set again.
     */
    suspend fun restore() = mutex.withLock {
        catchUp()
        replan()
    }

    /** An armed alarm went off. A copy delivered twice rings once. */
    suspend fun onFired(spec: RingSpec) = mutex.withLock {
        val slot = AlarmSlot.of(spec) ?: return@withLock
        val now = nowMs()
        var fresh = false
        vault.update { old ->
            if ((old.handled[slot] ?: Long.MIN_VALUE) >= spec.at) return@update old
            fresh = true
            old.consumed(spec, slot)
        }
        if (!fresh) return@withLock
        when {
            !AlarmPlanner.isTimely(Instant.ofEpochMilli(spec.at), Instant.ofEpochMilli(now)) ->
                if (spec.purpose.rings) notifier.showMissed(spec)
            spec.purpose == RingPurpose.WAKE_PROMPT -> {
                notifier.showWakePrompt(spec)
                val ring = spec.copy(purpose = RingPurpose.WAKE_RING, at = now + AlarmNotifier.WAKE_ANSWER_MS)
                vault.update { it.copy(pending = it.pending.withoutSlot(AlarmSlot.WAKE_RING) + ring) }
                clock.arm(ring)
            }
            else -> startRing(spec)
        }
        replan()
    }

    /** A reminder is due: shown unless it came too late to mean anything, then the next is set. */
    suspend fun onReminder(reminder: AlarmReminder, spec: RingSpec?) = mutex.withLock {
        val now = nowMs()
        when (reminder) {
            AlarmReminder.BEDTIME -> if (spec != null && spec.at > now) notifier.showBedtime(spec, now)
            AlarmReminder.KAHF -> notifier.showKahf()
        }
        replan()
    }

    /**
     * Snoozes the ringing [spec]; [auto] when it rang ten minutes unanswered. Returns the snooze
     * now armed, or null when this alarm cannot snooze (none left, or too close to sunrise or the
     * adhan). A preview only stops.
     */
    suspend fun snooze(spec: RingSpec, auto: Boolean): RingSpec? = mutex.withLock {
        val now = nowMs()
        if (spec.purpose == RingPurpose.PREVIEW || spec.snoozeBlock(now) != null) return@withLock null
        val next = spec.snoozed(now)
        vault.update { it.copy(pending = it.pending.withoutSlot(AlarmSlot.snooze(spec.kind)) + next) }
        clock.arm(next)
        notifier.showSnoozed(next, auto)
        next
    }

    /** The user stopped [spec]. After Fajr this arms the wake check, when it is on. */
    suspend fun dismissed(spec: RingSpec) = mutex.withLock { afterDismiss(spec) }

    /** "Stop" on a snoozed alarm's notification: the snooze will not ring. */
    suspend fun cancelSnooze(kind: AlarmKind) = mutex.withLock {
        val slot = AlarmSlot.snooze(kind)
        val snoozed = vault.read().pending.lastOrNull { AlarmSlot.of(it) == slot }
        vault.update { it.copy(pending = it.pending.withoutSlot(slot)) }
        clock.cancel(slot)
        notifier.cancelSnoozed(kind)
        snoozed?.let { afterDismiss(it) }
    }

    /** "Yes, I'm up": Fajr will not ring again. */
    suspend fun wakeConfirmed() = mutex.withLock {
        vault.update { it.copy(pending = it.pending.withoutSlot(AlarmSlot.WAKE_PROMPT).withoutSlot(AlarmSlot.WAKE_RING)) }
        clock.cancel(AlarmSlot.WAKE_PROMPT)
        clock.cancel(AlarmSlot.WAKE_RING)
        notifier.cancelWakePrompt()
    }

    /**
     * "Try it now": the alarm's next ring, moved to this moment, so the ring screen shows the real
     * countdowns. Nothing planned changes and nothing is armed.
     */
    suspend fun preview(kind: AlarmKind) {
        val settings = settingsRepository.settings.first()
        val now = time.now()
        val alarms = enabledForPreview(settings.alarms, kind)
        val ring = AlarmPlanner.next(kind, now, alarms, settings.prayer, workWeek(now.zone), dayFor(settings))
            ?: AlarmRing(kind, now, now.toLocalDate())
        val planned = RingSpec.of(ring, alarms)
        val shift = planned.at - now.toInstant().toEpochMilli()
        startRing(
            planned.copy(
                purpose = RingPurpose.PREVIEW,
                at = planned.at - shift,
                plannedAt = planned.plannedAt - shift,
                prayerTime = planned.prayerTime?.minus(shift),
                sunrise = planned.sunrise?.minus(shift),
                snoozeDeadline = null,
                wakeCheckMinutes = 0,
            ),
        )
    }

    /** Starts the ring service. If Android refuses (it should not after an alarm), the ring screen starts it. */
    fun startRing(spec: RingSpec) {
        try {
            ContextCompat.startForegroundService(context, AlarmIntents.ringService(context, spec))
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException: show the ring screen, which starts the service.
            notifier.postRingingFallback(spec, nowMs())
        }
    }

    private fun afterDismiss(spec: RingSpec) {
        notifier.cancelSnoozed(spec.kind)
        val asks = spec.kind == AlarmKind.FAJR && spec.wakeCheckMinutes > 0 &&
            (spec.purpose == RingPurpose.ALARM || spec.purpose == RingPurpose.SNOOZE)
        if (!asks) return
        val prompt = spec.copy(purpose = RingPurpose.WAKE_PROMPT, at = nowMs() + spec.wakeCheckMinutes * RingSpec.MINUTE_MS)
        vault.update { it.copy(pending = it.pending.withoutSlot(AlarmSlot.WAKE_PROMPT).withoutSlot(AlarmSlot.WAKE_RING) + prompt) }
        clock.arm(prompt)
    }

    private suspend fun replan() {
        if (DirectBoot.isUnlocked(context)) plan() else rearm()
    }

    /** Plans from the settings: the next rings of each alarm, the reminders, and what is pending. */
    private suspend fun plan() {
        val settings = settingsRepository.settings.first()
        val now = time.now()
        val nowMs = now.toInstant().toEpochMilli()
        val alarms = settings.alarms
        val days = dayFor(settings)
        val week = workWeek(now.zone)
        val rings = AlarmKind.entries.associateWith { kind ->
            AlarmPlanner.upcoming(kind, now, alarms, settings.prayer, week, days, count = VAULT_RINGS)
        }.filterValues { it.isNotEmpty() }
        val state = vault.update { old ->
            old.copy(
                upcoming = rings.mapValues { (_, list) -> list.map { RingSpec.of(it, alarms) } },
                pending = old.pending.filter { it.stillWanted(alarms, nowMs) && old.isFresh(it, nowMs) },
                numerals = settings.appearance.numerals,
                use24HourClock = settings.appearance.use24HourClock,
            )
        }
        arm(state)
        val bedtime = AlarmPlanner.bedtime(rings.values.map { it.first() }, alarms.bedtimeHours, now)
        if (bedtime == null) {
            clock.cancel(AlarmReminder.BEDTIME)
        } else {
            clock.armReminder(AlarmReminder.BEDTIME, bedtime.first.toInstant().toEpochMilli(), RingSpec.of(bedtime.second, alarms))
        }
        val kahf = AlarmPlanner.kahfReminder(now, alarms.jumuah.kahfReminderAt)
        if (kahf == null) clock.cancel(AlarmReminder.KAHF) else clock.armReminder(AlarmReminder.KAHF, kahf.toInstant().toEpochMilli(), null)
    }

    /** Before the first unlock: arms again what the vault holds, past rings dropped. */
    private fun rearm() {
        val now = nowMs()
        val state = vault.update { old ->
            old.copy(
                upcoming = old.upcoming.mapValues { (_, list) -> list.filter { old.isFresh(it, now) } }.filterValues { it.isNotEmpty() },
                pending = old.pending.filter { old.isFresh(it, now) },
            )
        }
        arm(state)
    }

    private fun arm(state: AlarmVault.State) {
        for (kind in AlarmKind.entries) {
            val next = state.upcoming[kind]?.firstOrNull()
            if (next == null) clock.cancel(AlarmSlot.ring(kind)) else clock.arm(next)
        }
        for (slot in PENDING_SLOTS) {
            val next = state.pending.lastOrNull { AlarmSlot.of(it) == slot }
            if (next == null) clock.cancel(slot) else clock.arm(next)
        }
    }

    /**
     * Rings and snoozes that came due while the phone was off. Per slot only the latest counts;
     * the most recent one still on time rings and the rest are reported missed. A wake check is
     * dropped: its moment has passed.
     */
    private fun catchUp() {
        val now = nowMs()
        val before = vault.read()
        val due = (before.upcoming.values.flatten() + before.pending)
            .filter { it.at <= now && before.isFresh(it, Long.MIN_VALUE) }
            .groupBy { AlarmSlot.of(it) }
            .mapNotNull { (slot, specs) -> slot?.let { it to specs.maxBy { spec -> spec.at } } }
        if (due.isEmpty()) return
        vault.update { old -> due.fold(old) { state, (slot, spec) -> state.consumed(spec, slot) } }
        val timely = due.map { it.second }
            .filter { it.purpose.rings && AlarmPlanner.isTimely(Instant.ofEpochMilli(it.at), Instant.ofEpochMilli(now)) }
            .maxByOrNull { it.at }
        due.map { it.second }
            .filter { it.purpose.rings && it !== timely }
            .forEach { notifier.showMissed(it) }
        timely?.let { startRing(it) }
    }

    private fun dayFor(settings: NoorSettings): (LocalDate) -> PrayerDay? = { date -> prayerRepository.dayFor(date, settings.prayer) }

    private fun workWeek(zone: ZoneId) = WorkWeek.forDevice(zone, Locale.getDefault())

    /** A preview rings even while the alarm itself is off. */
    private fun enabledForPreview(alarms: AlarmSettings, kind: AlarmKind): AlarmSettings = when (kind) {
        AlarmKind.FAJR -> alarms.copy(fajr = alarms.fajr.copy(enabled = true))
        AlarmKind.JUMUAH -> alarms.copy(jumuah = alarms.jumuah.copy(enabled = true))
        AlarmKind.WORK -> alarms.copy(work = alarms.work.copy(enabled = true))
    }.copy(skippedDays = emptyMap())

    private companion object {
        /** Rings of each alarm kept ahead in the vault: three days of Fajr before an unlock. */
        const val VAULT_RINGS = 3

        val PENDING_SLOTS = listOf(
            AlarmSlot.SNOOZE_FAJR, AlarmSlot.SNOOZE_JUMUAH, AlarmSlot.SNOOZE_WORK,
            AlarmSlot.WAKE_PROMPT, AlarmSlot.WAKE_RING,
        )

        val LATE_MS: Long = Duration.ofMinutes(AlarmPlanner.LATE_LIMIT_MINUTES).toMillis()

        fun List<RingSpec>.withoutSlot(slot: AlarmSlot): List<RingSpec> = filterNot { AlarmSlot.of(it) == slot }

        /** [spec] is handled: off the lists, and remembered so a second delivery is ignored. */
        fun AlarmVault.State.consumed(spec: RingSpec, slot: AlarmSlot): AlarmVault.State = copy(
            upcoming = upcoming.mapValues { (kind, list) -> if (kind == spec.kind && slot == AlarmSlot.ring(kind)) list.filter { it.at > spec.at } else list }
                .filterValues { it.isNotEmpty() },
            pending = pending.withoutSlot(slot),
            handled = handled + (slot to spec.at),
        )

        /** Not handled yet, and not so old that it can only be missed ([now] = MIN_VALUE keeps the old ones). */
        fun AlarmVault.State.isFresh(spec: RingSpec, now: Long): Boolean {
            val slot = AlarmSlot.of(spec) ?: return false
            return spec.at > (handled[slot] ?: Long.MIN_VALUE) && (now == Long.MIN_VALUE || spec.at > now - LATE_MS)
        }

        /** A snooze or wake check outlives a change of settings only while its alarm is still on. */
        fun RingSpec.stillWanted(alarms: AlarmSettings, now: Long): Boolean = when (kind) {
            AlarmKind.FAJR -> alarms.fajr.enabled
            AlarmKind.JUMUAH -> alarms.jumuah.enabled
            AlarmKind.WORK -> alarms.work.enabled
        } && at > now - LATE_MS
    }
}
