package com.noor.launcher.prayer

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.prayer.AlarmPrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.islamic.alerts.PrayerAlertPlanner
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the alert receivers need, read from the app's graph (receivers are made by Android). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface PrayerAlertsEntryPoint {
    fun scheduler(): PrayerAlertScheduler
    fun notifier(): PrayerNotifier
    fun time(): TimeSource

    @ApplicationScope
    fun scope(): CoroutineScope
}

private fun Context.prayerAlerts(): PrayerAlertsEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, PrayerAlertsEntryPoint::class.java)

/** Keeps the process alive until [block] is done (Android allows about ten seconds). */
private fun BroadcastReceiver.finishAsync(scope: CoroutineScope, block: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/**
 * The alarm of the next prayer alert went off: show it, unless Android delivered it too late to
 * matter, and set the alarm of the alert after it.
 */
class PrayerAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmPrayerAlertScheduler.ACTION_PRAYER_ALERT) return
        val alerts = context.prayerAlerts()
        val alert = AlarmPrayerAlertScheduler.alertFrom(intent)
        finishAsync(alerts.scope()) {
            if (alert != null && PrayerAlertPlanner.isTimely(alert, alerts.time().now())) alerts.notifier().show(alert)
            alerts.scheduler().reschedule(after = alert?.at?.toInstant())
        }
    }
}

/**
 * Android drops alarms on a restart and an update, and a clock or time-zone change moves every
 * prayer: set the next alert again. A language change renames the notification channels.
 */
class PrayerAlertRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED) return
        val alerts = context.prayerAlerts()
        finishAsync(alerts.scope()) {
            if (action == Intent.ACTION_LOCALE_CHANGED) alerts.notifier().ensureChannels()
            alerts.scheduler().reschedule()
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCALE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
