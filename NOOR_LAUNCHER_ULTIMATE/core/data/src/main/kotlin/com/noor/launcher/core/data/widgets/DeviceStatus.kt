package com.noor.launcher.core.data.widgets

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What powers the phone while it charges. */
enum class ChargeSource { CABLE, USB, WIRELESS, DOCK }

/**
 * The phone's battery as Android reports it. [minutesToFull] is Android's own estimate while
 * charging (Android 9 and later), null when it has none; NOOR never makes one up.
 */
data class BatteryState(
    val percent: Int,
    val charging: Boolean,
    val full: Boolean,
    val source: ChargeSource?,
    val minutesToFull: Int?,
)

interface BatteryStatus {
    /** The battery now, then on every change Android announces; only while collected. */
    val state: Flow<BatteryState>
}

@Singleton
class AndroidBatteryStatus @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BatteryStatus {
    private val battery = context.getSystemService(BatteryManager::class.java)

    override val state: Flow<BatteryState> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent?.let { trySend(read(it)) }
            }
        }
        // ACTION_BATTERY_CHANGED is sticky: registering returns the current state at once.
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
            ?.let { trySend(read(it)) }
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate().distinctUntilChanged()

    private fun read(intent: Intent): BatteryState {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val source = when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> ChargeSource.CABLE
            BatteryManager.BATTERY_PLUGGED_USB -> ChargeSource.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> ChargeSource.WIRELESS
            BatteryManager.BATTERY_PLUGGED_DOCK -> ChargeSource.DOCK
            else -> null
        }
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
        val toFull = if (charging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            battery?.computeChargeTimeRemaining()?.takeIf { it > 0 }?.let { ((it + 59_999) / 60_000).toInt() }
        } else {
            null
        }
        return BatteryState(
            percent = if (level < 0) 0 else (level * 100 / scale).coerceIn(0, 100),
            charging = charging,
            full = status == BatteryManager.BATTERY_STATUS_FULL || (source != null && level >= scale),
            source = source,
            minutesToFull = toFull,
        )
    }
}

interface NextAlarmSource {
    /** When the next alarm the user set in their clock app rings, or null when none is set. */
    val nextAlarm: Flow<Instant?>
}

@Singleton
class AlarmManagerNextAlarm @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NextAlarmSource {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun read(): Instant? = alarms?.nextAlarmClock?.triggerTime?.let(Instant::ofEpochMilli)

    override val nextAlarm: Flow<Instant?> = callbackFlow {
        trySend(read())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(read())
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate().distinctUntilChanged()
}
