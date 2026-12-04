package com.noor.launcher.core.common.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Wall-clock time for the UI. Injected so tests can control "now". */
interface TimeSource {
    fun now(): ZonedDateTime

    /**
     * Emits immediately, then on every minute tick and whenever the time, date or zone changes.
     * Driven by the system's ACTION_TIME_TICK, so nothing runs while the screen is off.
     */
    val minuteTicks: Flow<ZonedDateTime>
}

@Singleton
class SystemTimeSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TimeSource {

    override fun now(): ZonedDateTime = ZonedDateTime.now()

    override val minuteTicks: Flow<ZonedDateTime> = callbackFlow {
        trySend(now())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(now())
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        // System broadcasts are still delivered to non-exported receivers.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()
}
