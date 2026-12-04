package com.noor.launcher.alarm

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmIntents
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.AlarmPlanner
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.AlarmRinging.Ending
import com.noor.launcher.core.data.alarm.AlarmSoundPlayer
import com.noor.launcher.core.data.alarm.RingPurpose
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.model.AlarmKind
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject

/**
 * Rings one alarm at a time, in the foreground: the sound and vibration, the notification whose
 * full-screen intent shows the ring screen, and a wake lock while it rings. It stops when the
 * user snoozes or stops the alarm, and by itself after ten minutes (snoozing when it can).
 *
 * Its foreground type is "systemExempted", which Android 14+ reserves for, among a few others,
 * apps that hold the exact-alarm permission and keep an alarm ringing in the background.
 */
@AndroidEntryPoint
class AlarmRingService : Service() {
    @Inject lateinit var engine: AlarmEngine
    @Inject lateinit var ringing: AlarmRinging
    @Inject lateinit var notifier: AlarmNotifier
    @Inject lateinit var time: TimeSource

    @Inject @field:ApplicationScope
    lateinit var scope: CoroutineScope

    @Inject @field:IoDispatcher
    lateinit var io: CoroutineDispatcher

    private lateinit var player: AlarmSoundPlayer
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: RingSpec? = null

    /** Background work still to finish (snooze or stop being saved): the service stays until it is done. */
    private var working = 0

    private val timeout = Runnable { current?.let { snoozeNow(it, auto = true) } }

    private val controller = object : AlarmRinging.Controller {
        override fun snooze() {
            handler.post { current?.let { snoozeNow(it, auto = false) } }
        }

        override fun dismiss() {
            handler.post { current?.let { dismissNow(it) } }
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = AlarmSoundPlayer(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val now = time.now().toInstant().toEpochMilli()
        val spec = intent?.getStringExtra(AlarmIntents.EXTRA_SPEC)?.let(RingSpec::fromJson)
        // Android requires the foreground notification after every startForegroundService, even one ignored.
        val shown = current ?: spec
        if (shown == null) {
            goForeground(notifier.ringing(PLACEHOLDER.copy(at = now, plannedAt = now), now))
            stopIfIdle()
            return START_NOT_STICKY
        }
        val redelivered = flags and START_FLAG_REDELIVERY != 0
        val stale = spec == null || (redelivered && now - spec.at > MAX_RING_MS + LATE_MS)
        if (stale || spec == current) {
            goForeground(notifier.ringing(shown, now))
            stopIfIdle()
            return START_REDELIVER_INTENT
        }
        goForeground(notifier.ringing(spec, now))
        current?.let { replaced ->
            // Another alarm while one rings: the newer one takes over and the older is reported.
            if (replaced.purpose != RingPurpose.PREVIEW) notifier.showSilenced(replaced)
            ringing.ended(replaced, Ending.REPLACED)
        }
        begin(spec, now)
        // Killed while ringing (rare in the foreground), Android starts the service again with this alarm.
        return START_REDELIVER_INTENT
    }

    private fun begin(spec: RingSpec, now: Long) {
        current = spec
        acquireWakeLock()
        player.start(spec)
        ringing.started(spec, now, controller)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, MAX_RING_MS)
    }

    private fun snoozeNow(spec: RingSpec, auto: Boolean) {
        if (spec != current) return
        silence()
        work {
            val next = engine.snooze(spec, auto)
            if (next == null && !auto) engine.dismissed(spec)
            withContext(Dispatchers.Main) {
                when {
                    next != null -> ringing.ended(spec, if (auto) Ending.TIMED_OUT else Ending.SNOOZED, next.at)
                    auto -> {
                        if (spec.purpose != RingPurpose.PREVIEW) notifier.showSilenced(spec)
                        ringing.ended(spec, Ending.TIMED_OUT)
                    }
                    else -> ringing.ended(spec, Ending.DISMISSED)
                }
            }
        }
    }

    private fun dismissNow(spec: RingSpec) {
        if (spec != current) return
        silence()
        work {
            if (spec.purpose != RingPurpose.PREVIEW) engine.dismissed(spec)
            withContext(Dispatchers.Main) { ringing.ended(spec, Ending.DISMISSED) }
        }
    }

    /** Stops the sound at once; the rest follows in [work]. */
    private fun silence() {
        handler.removeCallbacks(timeout)
        player.stop()
        current = null
    }

    private fun work(block: suspend () -> Unit) {
        working++
        scope.launch(io) {
            try {
                block()
            } catch (e: Exception) {
                Log.w(TAG, "Saving the alarm's end failed", e)
            } finally {
                withContext(Dispatchers.Main) {
                    working--
                    stopIfIdle()
                }
            }
        }
    }

    private fun stopIfIdle() {
        if (current != null || working > 0) return
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(AlarmNotifier.NOTIFICATION_RINGING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(AlarmNotifier.NOTIFICATION_RINGING, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService<PowerManager>()?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
            setReferenceCounted(false)
            acquire(MAX_RING_MS + WAKE_LOCK_MARGIN_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        current?.let { ringing.ended(it, Ending.DISMISSED) }
        current = null
        player.release()
        releaseWakeLock()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "NoorAlarms"
        const val WAKE_LOCK_TAG = "noor:alarm"

        /** An unanswered alarm rings this long, then snoozes by itself, or goes silent. */
        val MAX_RING_MS: Long = Duration.ofMinutes(10).toMillis()
        val LATE_MS: Long = Duration.ofMinutes(AlarmPlanner.LATE_LIMIT_MINUTES).toMillis()
        val WAKE_LOCK_MARGIN_MS: Long = Duration.ofMinutes(1).toMillis()

        /** Only to satisfy Android when a start carries nothing to ring; never shown for long. */
        val PLACEHOLDER = RingSpec(
            kind = AlarmKind.WORK,
            purpose = RingPurpose.PREVIEW,
            at = 0,
            plannedAt = 0,
            day = 0,
            zone = "UTC",
            snoozeMinutes = 0,
            maxSnoozes = 0,
        )
    }
}
