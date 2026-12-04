package com.noor.launcher.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmIntents
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.AlarmReminder
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.model.AlarmKind
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the alarm receivers need, read from the app's graph (receivers are made by Android). The
 * getters are named for the alarms: one component implements every entry point's getters.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlarmsEntryPoint {
    fun alarmEngine(): AlarmEngine
    fun alarmRinging(): AlarmRinging
    fun alarmNotifier(): AlarmNotifier

    @ApplicationScope
    fun scope(): CoroutineScope

    @IoDispatcher
    fun io(): CoroutineDispatcher
}

internal fun Context.alarms(): AlarmsEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, AlarmsEntryPoint::class.java)

/**
 * Keeps the process alive until [block] is done (Android allows about ten seconds). A failure is
 * logged, never thrown: a crash here would take the next alarms down with it.
 */
private fun BroadcastReceiver.finishAsync(alarms: AlarmsEntryPoint, block: suspend () -> Unit) {
    val pending = goAsync()
    alarms.scope().launch(alarms.io()) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "Alarm work failed", e)
        } finally {
            pending.finish()
        }
    }
}

private const val TAG = "NoorAlarms"

/**
 * NOOR's alarms going off, their reminders, and the buttons on their notifications. Every intent
 * names NOOR's package, so nothing else reaches it. Runs before the first unlock after a restart.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarms = context.alarms()
        val kind = intent.getStringExtra(AlarmIntents.EXTRA_KIND)?.let { name -> AlarmKind.entries.firstOrNull { it.name == name } }
        when (intent.action) {
            AlarmIntents.ACTION_FIRE -> {
                val spec = RingSpec.fromJson(intent.getStringExtra(AlarmIntents.EXTRA_SPEC)) ?: return
                finishAsync(alarms) { alarms.alarmEngine().onFired(spec) }
            }
            AlarmIntents.ACTION_REMIND -> {
                val reminder = intent.getStringExtra(AlarmIntents.EXTRA_REMINDER)
                    ?.let { name -> AlarmReminder.entries.firstOrNull { it.name == name } } ?: return
                val spec = RingSpec.fromJson(intent.getStringExtra(AlarmIntents.EXTRA_SPEC))
                finishAsync(alarms) { alarms.alarmEngine().onReminder(reminder, spec) }
            }
            // The ring service does the work; nothing happens when nothing rings.
            AlarmIntents.ACTION_SNOOZE -> alarms.alarmRinging().snooze()
            AlarmIntents.ACTION_DISMISS -> alarms.alarmRinging().dismiss()
            AlarmIntents.ACTION_CANCEL_SNOOZE -> if (kind != null) finishAsync(alarms) { alarms.alarmEngine().cancelSnooze(kind) }
            AlarmIntents.ACTION_AWAKE -> finishAsync(alarms) { alarms.alarmEngine().wakeConfirmed() }
        }
    }
}

/**
 * Android drops alarms on a restart, and a clock or time-zone change moves them: set them again.
 * Before the first unlock after a restart this runs too (LOCKED_BOOT_COMPLETED), from the vault in
 * device-protected storage, so Fajr rings even if the phone restarted at night to update.
 * Every action here is a protected broadcast only the system can send.
 */
class AlarmRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val alarms = context.alarms()
        when (action) {
            in RESTORE -> finishAsync(alarms) {
                alarms.alarmNotifier().ensureChannels()
                alarms.alarmEngine().restore()
            }
            in RESCHEDULE -> finishAsync(alarms) {
                if (action == Intent.ACTION_LOCALE_CHANGED) alarms.alarmNotifier().ensureChannels()
                alarms.alarmEngine().reschedule()
            }
        }
    }

    private companion object {
        val RESTORE = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
        val RESCHEDULE = setOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
