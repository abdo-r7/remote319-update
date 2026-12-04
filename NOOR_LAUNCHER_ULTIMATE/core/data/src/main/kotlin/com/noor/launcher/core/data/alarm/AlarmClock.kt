package com.noor.launcher.core.data.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.getSystemService
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AlarmKind
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The broadcasts of NOOR's alarms. All of them name NOOR's package, so only its receiver gets them. */
object AlarmIntents {
    /** An armed alarm fired; carries its [EXTRA_SPEC]. */
    const val ACTION_FIRE = "com.noor.launcher.action.ALARM_FIRE"

    /** A reminder is due: bedtime or Surah al-Kahf ([EXTRA_REMINDER]). */
    const val ACTION_REMIND = "com.noor.launcher.action.ALARM_REMIND"

    /** Buttons on the alarm notifications. */
    const val ACTION_SNOOZE = "com.noor.launcher.action.ALARM_SNOOZE"
    const val ACTION_DISMISS = "com.noor.launcher.action.ALARM_DISMISS"
    const val ACTION_CANCEL_SNOOZE = "com.noor.launcher.action.ALARM_CANCEL_SNOOZE"
    const val ACTION_AWAKE = "com.noor.launcher.action.ALARM_AWAKE"

    const val EXTRA_SPEC = "spec"
    const val EXTRA_KIND = "kind"
    const val EXTRA_REMINDER = "reminder"

    /** Starts the ring service with [spec]. */
    const val ACTION_RING = "com.noor.launcher.action.ALARM_RING"

    fun ringService(context: Context, spec: RingSpec): Intent =
        Intent(ACTION_RING).setClassName(context, NoorScreens.ALARM_RING_SERVICE).putExtra(EXTRA_SPEC, spec.toJson())
}

/** Each thing NOOR can have armed has its own slot: arming a slot again replaces what it held. */
enum class AlarmSlot {
    RING_FAJR, RING_JUMUAH, RING_WORK,
    SNOOZE_FAJR, SNOOZE_JUMUAH, SNOOZE_WORK,
    WAKE_PROMPT, WAKE_RING,
    BEDTIME, KAHF,
    ;

    companion object {
        fun ring(kind: AlarmKind): AlarmSlot = when (kind) {
            AlarmKind.FAJR -> RING_FAJR
            AlarmKind.JUMUAH -> RING_JUMUAH
            AlarmKind.WORK -> RING_WORK
        }

        fun snooze(kind: AlarmKind): AlarmSlot = when (kind) {
            AlarmKind.FAJR -> SNOOZE_FAJR
            AlarmKind.JUMUAH -> SNOOZE_JUMUAH
            AlarmKind.WORK -> SNOOZE_WORK
        }

        /** Where [spec] is armed; null for a preview, which is never armed. */
        fun of(spec: RingSpec): AlarmSlot? = when (spec.purpose) {
            RingPurpose.ALARM -> ring(spec.kind)
            RingPurpose.SNOOZE -> snooze(spec.kind)
            RingPurpose.WAKE_PROMPT -> WAKE_PROMPT
            RingPurpose.WAKE_RING -> WAKE_RING
            RingPurpose.PREVIEW -> null
        }
    }
}

/** The reminders that are notifications, not rings. */
enum class AlarmReminder { BEDTIME, KAHF }

/**
 * NOOR's alarms in [AlarmManager]. Rings use `setAlarmClock`: exact even when the phone sleeps,
 * shown as the next alarm in the status bar and on the lock screen, and allowed to start the
 * ring. The wake check and the reminders are exact alarms that only show a notification.
 */
@Singleton
class AlarmClock @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val manager: AlarmManager? get() = context.getSystemService()

    /** Whether Android delivers NOOR's alarms at the minute (always, unless revoked on Android 12). */
    fun canExact(): Boolean {
        val alarms = manager ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
    }

    fun arm(spec: RingSpec) {
        val slot = AlarmSlot.of(spec) ?: return
        val manager = manager ?: return
        val operation = fire(slot, spec)
        when {
            !canExact() -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, spec.at, operation)
            spec.purpose.rings -> manager.setAlarmClock(AlarmManager.AlarmClockInfo(spec.at, showAlarms()), operation)
            else -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, spec.at, operation)
        }
    }

    fun armReminder(reminder: AlarmReminder, at: Long, spec: RingSpec?) {
        val manager = manager ?: return
        val intent = base(AlarmIntents.ACTION_REMIND, slotOf(reminder)).putExtra(AlarmIntents.EXTRA_REMINDER, reminder.name)
        spec?.let { intent.putExtra(AlarmIntents.EXTRA_SPEC, it.toJson()) }
        val operation = PendingIntent.getBroadcast(context, 0, intent, FLAGS)
        if (canExact()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    fun cancel(slot: AlarmSlot) {
        val action = if (slot == AlarmSlot.BEDTIME || slot == AlarmSlot.KAHF) AlarmIntents.ACTION_REMIND else AlarmIntents.ACTION_FIRE
        manager?.cancel(PendingIntent.getBroadcast(context, 0, base(action, slot), FLAGS))
    }

    fun cancel(reminder: AlarmReminder) = cancel(slotOf(reminder))

    private fun slotOf(reminder: AlarmReminder): AlarmSlot = when (reminder) {
        AlarmReminder.BEDTIME -> AlarmSlot.BEDTIME
        AlarmReminder.KAHF -> AlarmSlot.KAHF
    }

    private fun fire(slot: AlarmSlot, spec: RingSpec): PendingIntent =
        PendingIntent.getBroadcast(context, 0, base(AlarmIntents.ACTION_FIRE, slot).putExtra(AlarmIntents.EXTRA_SPEC, spec.toJson()), FLAGS)

    /** One intent per slot: the data tells them apart, as extras do not. */
    private fun base(action: String, slot: AlarmSlot): Intent =
        Intent(action).setPackage(context.packageName).setData(Uri.parse("$SCHEME://slot/${slot.name}"))

    /** Tapping the alarm in the status bar or on the lock screen opens NOOR's alarms. */
    private fun showAlarms(): PendingIntent =
        PendingIntent.getActivity(context, REQUEST_SHOW, NoorScreens.alarms(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private companion object {
        const val SCHEME = "noor-alarm"
        const val REQUEST_SHOW = 0x5B40
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
