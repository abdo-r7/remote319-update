package com.noor.launcher.core.model

import java.time.DayOfWeek

/**
 * NOOR's alarms: three, each made for one moment of the day rather than a list of times. Fajr and
 * Jumu'ah follow the prayer times NOOR computes for the user's location, so they move with the
 * seasons on their own; the work alarm keeps a time of day on the user's work days.
 */
enum class AlarmKind { FAJR, JUMUAH, WORK }

/** What it takes to stop a ringing alarm. */
enum class AlarmChallenge {
    /** One tap. */
    NONE,

    /** Holding the stop button for a few seconds, so it is not stopped half asleep. */
    HOLD,

    /** Three sums, so the mind is awake before the alarm stops. */
    MATH,
}

/** How an alarm sounds. */
data class AlarmSound(
    /** A sound the user picked from Android's list (a content URI), or null for Android's alarm sound. */
    val uri: String? = null,
    /** Its name when it was picked, shown in settings. */
    val title: String? = null,
    val vibrate: Boolean = true,
    /** Seconds the sound takes to rise from quiet to full: 0 rings at full volume at once. */
    val riseSeconds: Int = 30,
)

data class FajrAlarm(
    val enabled: Boolean = false,
    /** Minutes from the Fajr time: negative rings before it, positive after it. */
    val offsetMinutes: Int = 0,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val sound: AlarmSound = AlarmSound(riseSeconds = 60),
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 2,
    val challenge: AlarmChallenge = AlarmChallenge.NONE,
    /** Minutes after the alarm is stopped that NOOR asks whether the user is up: 0 never asks. */
    val wakeCheckMinutes: Int = 5,
)

data class JumuahAlarm(
    val enabled: Boolean = false,
    /** Minutes before the Dhuhr time on Friday. */
    val minutesBefore: Int = 60,
    val sound: AlarmSound = AlarmSound(),
    val snoozeMinutes: Int = 10,
    val maxSnoozes: Int = 2,
    val challenge: AlarmChallenge = AlarmChallenge.NONE,
    /** The Surah al-Kahf reminder on Friday, in minutes after midnight; null when it is off. */
    val kahfReminderAt: Int? = null,
)

data class WorkAlarm(
    val enabled: Boolean = false,
    /** Minutes after midnight, in the phone's time zone. */
    val timeOfDay: Int = 7 * 60,
    /** The days it rings; null follows the work week of the user's region. */
    val days: Set<DayOfWeek>? = null,
    val sound: AlarmSound = AlarmSound(),
    val snoozeMinutes: Int = 10,
    val maxSnoozes: Int = 3,
    val challenge: AlarmChallenge = AlarmChallenge.NONE,
)

data class AlarmSettings(
    val fajr: FajrAlarm = FajrAlarm(),
    val jumuah: JumuahAlarm = JumuahAlarm(),
    val work: WorkAlarm = WorkAlarm(),
    /** "Skip the next one": per alarm, the day (an epoch day, local to the alarm) it does not ring. */
    val skippedDays: Map<AlarmKind, Long> = emptyMap(),
    /** Hours of sleep the bedtime reminder leaves before the next morning alarm; 0 is off. */
    val bedtimeHours: Int = 0,
) {
    companion object {
        val fajrOffsetChoices: List<Int> = listOf(-60, -45, -30, -20, -15, -10, -5, 0, 5, 10, 15, 20, 30)
        val jumuahBeforeChoices: List<Int> = listOf(15, 30, 45, 60, 90, 120, 180)
        val snoozeChoices: List<Int> = listOf(3, 5, 10, 15)
        val maxSnoozeChoices: List<Int> = listOf(0, 1, 2, 3, 5)
        val riseChoices: List<Int> = listOf(0, 15, 30, 60, 120)
        val wakeCheckChoices: List<Int> = listOf(0, 3, 5, 10)
        val bedtimeChoices: List<Int> = listOf(0, 6, 7, 8, 9)
        const val MINUTES_PER_DAY: Int = 24 * 60
    }
}
