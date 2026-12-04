package com.noor.launcher.core.data.alarm

import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import org.json.JSONObject
import java.time.Instant

/** What an armed alarm does when it fires. */
enum class RingPurpose {
    /** A planned ring. */
    ALARM,

    /** A snooze ending: the same alarm rings again. */
    SNOOZE,

    /** Some minutes after Fajr was stopped: NOOR asks whether the user is up. Not a ring. */
    WAKE_PROMPT,

    /** The question went unanswered: Fajr rings again. */
    WAKE_RING,

    /** "Try it now" on the alarm's page: rings at once, and nothing planned changes. */
    PREVIEW,
    ;

    val rings: Boolean get() = this != WAKE_PROMPT
}

/**
 * Everything one armed alarm needs, carried whole in its intent and in [AlarmVault], so it rings
 * after a restart before the phone is unlocked, when the settings cannot be read yet.
 */
data class RingSpec(
    val kind: AlarmKind,
    val purpose: RingPurpose,
    /** When it fires, in epoch milliseconds. */
    val at: Long,
    /** The planned ring it belongs to: equal to [at] for the ring itself, earlier for a snooze. */
    val plannedAt: Long,
    /** The day of the planned ring (epoch day, in the alarm's zone). */
    val day: Long,
    val zone: String,
    /** Fajr, or Dhuhr on Friday. */
    val prayerTime: Long? = null,
    val sunrise: Long? = null,
    val snoozeDeadline: Long? = null,
    val snoozeMinutes: Int,
    val maxSnoozes: Int,
    val snoozesUsed: Int = 0,
    val challenge: AlarmChallenge = AlarmChallenge.NONE,
    val soundUri: String? = null,
    val vibrate: Boolean = true,
    val riseSeconds: Int = 0,
    val wakeCheckMinutes: Int = 0,
) {
    /** The same alarm, snoozed [now] (epoch ms) for its snooze minutes. */
    fun snoozed(now: Long): RingSpec = copy(
        purpose = RingPurpose.SNOOZE,
        at = now + snoozeMinutes * MINUTE_MS,
        snoozesUsed = snoozesUsed + 1,
    )

    /** Why it cannot be snoozed [now] (epoch ms), or null when it can. A preview always can: it only stops. */
    fun snoozeBlock(now: Long): SnoozeBlock? {
        if (purpose == RingPurpose.PREVIEW) return null
        return AlarmPlanner.snoozeBlock(
            used = snoozesUsed,
            max = maxSnoozes,
            minutes = snoozeMinutes,
            deadline = snoozeDeadline?.let(Instant::ofEpochMilli),
            now = Instant.ofEpochMilli(now),
        )
    }

    fun toJson(): String = JSONObject().apply {
        put(KIND, kind.name)
        put(PURPOSE, purpose.name)
        put(AT, at)
        put(PLANNED_AT, plannedAt)
        put(DAY, day)
        put(ZONE, zone)
        prayerTime?.let { put(PRAYER_TIME, it) }
        sunrise?.let { put(SUNRISE, it) }
        snoozeDeadline?.let { put(SNOOZE_DEADLINE, it) }
        put(SNOOZE_MINUTES, snoozeMinutes)
        put(MAX_SNOOZES, maxSnoozes)
        put(SNOOZES_USED, snoozesUsed)
        put(CHALLENGE, challenge.name)
        soundUri?.let { put(SOUND, it) }
        put(VIBRATE, vibrate)
        put(RISE, riseSeconds)
        put(WAKE_CHECK, wakeCheckMinutes)
    }.toString()

    companion object {
        const val MINUTE_MS: Long = 60_000

        private const val KIND = "kind"
        private const val PURPOSE = "purpose"
        private const val AT = "at"
        private const val PLANNED_AT = "planned_at"
        private const val DAY = "day"
        private const val ZONE = "zone"
        private const val PRAYER_TIME = "prayer_time"
        private const val SUNRISE = "sunrise"
        private const val SNOOZE_DEADLINE = "snooze_deadline"
        private const val SNOOZE_MINUTES = "snooze_minutes"
        private const val MAX_SNOOZES = "max_snoozes"
        private const val SNOOZES_USED = "snoozes_used"
        private const val CHALLENGE = "challenge"
        private const val SOUND = "sound"
        private const val VIBRATE = "vibrate"
        private const val RISE = "rise"
        private const val WAKE_CHECK = "wake_check"

        /** The planned [ring] with the alarm's settings, as it will be armed. */
        fun of(ring: AlarmRing, alarms: AlarmSettings): RingSpec {
            val at = ring.at.toInstant().toEpochMilli()
            val base = RingSpec(
                kind = ring.kind,
                purpose = RingPurpose.ALARM,
                at = at,
                plannedAt = at,
                day = ring.day.toEpochDay(),
                zone = ring.at.zone.id,
                prayerTime = ring.prayerTime?.toInstant()?.toEpochMilli(),
                sunrise = ring.sunrise?.toInstant()?.toEpochMilli(),
                snoozeDeadline = ring.snoozeDeadline?.toInstant()?.toEpochMilli(),
                snoozeMinutes = 0,
                maxSnoozes = 0,
            )
            return when (ring.kind) {
                AlarmKind.FAJR -> with(alarms.fajr) {
                    base.copy(
                        snoozeMinutes = snoozeMinutes, maxSnoozes = maxSnoozes, challenge = challenge, soundUri = sound.uri,
                        vibrate = sound.vibrate, riseSeconds = sound.riseSeconds, wakeCheckMinutes = wakeCheckMinutes,
                    )
                }
                AlarmKind.JUMUAH -> with(alarms.jumuah) {
                    base.copy(
                        snoozeMinutes = snoozeMinutes, maxSnoozes = maxSnoozes, challenge = challenge, soundUri = sound.uri,
                        vibrate = sound.vibrate, riseSeconds = sound.riseSeconds,
                    )
                }
                AlarmKind.WORK -> with(alarms.work) {
                    base.copy(
                        snoozeMinutes = snoozeMinutes, maxSnoozes = maxSnoozes, challenge = challenge, soundUri = sound.uri,
                        vibrate = sound.vibrate, riseSeconds = sound.riseSeconds,
                    )
                }
            }
        }

        /** Reads what [toJson] wrote; null for anything incomplete or from an unknown version. */
        fun fromJson(json: String?): RingSpec? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(json)
                RingSpec(
                    kind = AlarmKind.valueOf(o.getString(KIND)),
                    purpose = RingPurpose.valueOf(o.getString(PURPOSE)),
                    at = o.getLong(AT),
                    plannedAt = o.getLong(PLANNED_AT),
                    day = o.getLong(DAY),
                    zone = o.getString(ZONE),
                    prayerTime = o.optLongOrNull(PRAYER_TIME),
                    sunrise = o.optLongOrNull(SUNRISE),
                    snoozeDeadline = o.optLongOrNull(SNOOZE_DEADLINE),
                    snoozeMinutes = o.getInt(SNOOZE_MINUTES),
                    maxSnoozes = o.getInt(MAX_SNOOZES),
                    snoozesUsed = o.optInt(SNOOZES_USED, 0),
                    challenge = runCatching { AlarmChallenge.valueOf(o.getString(CHALLENGE)) }.getOrDefault(AlarmChallenge.NONE),
                    soundUri = o.optString(SOUND).takeIf { o.has(SOUND) && it.isNotBlank() },
                    vibrate = o.optBoolean(VIBRATE, true),
                    riseSeconds = o.optInt(RISE, 0),
                    wakeCheckMinutes = o.optInt(WAKE_CHECK, 0),
                )
            }.getOrNull()
        }

        private fun JSONObject.optLongOrNull(key: String): Long? = if (has(key)) getLong(key) else null
    }
}
