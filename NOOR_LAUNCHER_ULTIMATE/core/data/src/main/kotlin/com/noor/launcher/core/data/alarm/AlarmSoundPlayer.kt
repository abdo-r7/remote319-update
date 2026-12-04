package com.noor.launcher.core.data.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.content.getSystemService
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Plays a ringing alarm on the alarm stream, so it follows the alarm volume and Do Not Disturb's
 * alarm setting: the chosen sound, looped, rising from quiet over the alarm's rise time, with the
 * vibration. When the chosen sound cannot be played (deleted, or on storage still locked after a
 * restart), Android's own alarm sound plays, and when that fails too, a chime NOOR makes itself:
 * an alarm is never silent because of its sound.
 *
 * Everything that touches the media framework runs on its own thread, so a slow sound never holds
 * up the ring screen. During a phone call it plays quietly and does not vibrate.
 */
class AlarmSoundPlayer(private val context: Context) {
    private val thread = HandlerThread("noor-alarm-sound").apply { start() }
    private val handler = Handler(thread.looper)
    private val audio: AudioManager? = context.getSystemService()
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService<VibratorManager>()?.defaultVibrator
    } else {
        context.getSystemService()
    }

    // Read and written on the sound thread only.
    private var player: MediaPlayer? = null
    private var tone: AudioTrack? = null
    private var focus: AudioFocusRequest? = null
    private var startedAt = 0L
    private var riseMs = 0L
    private var vibrate = false
    private var vibrating = false
    private var inCall = false

    private val tick = object : Runnable {
        override fun run() {
            val call = isInCall()
            if (call != inCall) {
                inCall = call
                updateVibration()
            }
            val gain = gain(SystemClock.elapsedRealtime() - startedAt)
            player?.setVolume(gain, gain)
            tone?.setVolume(gain)
            val rising = riseMs > 0 && SystemClock.elapsedRealtime() - startedAt < riseMs
            handler.postDelayed(this, if (rising) RISE_STEP_MS else CALL_CHECK_MS)
        }
    }

    fun start(spec: RingSpec) {
        handler.post {
            stopNow()
            startedAt = SystemClock.elapsedRealtime()
            riseMs = spec.riseSeconds.coerceAtLeast(0) * MILLIS_PER_SECOND
            vibrate = spec.vibrate
            inCall = isInCall()
            requestFocus()
            val sources = listOfNotNull(spec.soundUri?.let(Uri::parse), Settings.System.DEFAULT_ALARM_ALERT_URI, Settings.System.DEFAULT_RINGTONE_URI)
            if (!play(sources)) playTone()
            updateVibration()
            handler.post(tick)
        }
    }

    fun stop() {
        handler.post { stopNow() }
    }

    /** Stops and ends the sound thread; the player cannot be started again. */
    fun release() {
        handler.post {
            stopNow()
            thread.quitSafely()
        }
    }

    private fun play(sources: List<Uri>): Boolean {
        sources.forEachIndexed { index, uri ->
            val next = MediaPlayer()
            try {
                next.setAudioAttributes(ATTRIBUTES)
                next.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                next.setDataSource(context, uri)
                next.isLooping = true
                val gain = gain(0)
                next.setVolume(gain, gain)
                next.prepare()
                // A sound that breaks while playing falls to the next one.
                next.setOnErrorListener { failed, _, _ ->
                    failed.release()
                    if (player === failed) {
                        player = null
                        if (!play(sources.drop(index + 1))) playTone()
                    }
                    true
                }
                next.start()
                player = next
                return true
            } catch (e: Exception) {
                // IOException, SecurityException or IllegalStateException: try the next sound.
                next.release()
            }
        }
        return false
    }

    /** NOOR's own chime: two soft bell notes and a rest, looped. Needs no file at all. */
    private fun playTone() {
        val samples = chime()
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(ATTRIBUTES)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * BYTES_PER_SAMPLE)
                .build()
        } catch (e: Exception) {
            return
        }
        try {
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, LOOP_FOREVER)
            track.setVolume(gain(0))
            track.play()
            tone = track
        } catch (e: Exception) {
            track.release()
        }
    }

    private fun stopNow() {
        handler.removeCallbacks(tick)
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        tone?.let {
            runCatching { it.stop() }
            it.release()
        }
        tone = null
        if (vibrating) vibrator?.cancel()
        vibrating = false
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun requestFocus() {
        val manager = audio ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ATTRIBUTES)
            .setOnAudioFocusChangeListener { /* An alarm keeps ringing whatever else wants to play. */ }
            .build()
        manager.requestAudioFocus(request)
        focus = request
    }

    private fun updateVibration() {
        val target = vibrator?.takeIf { it.hasVibrator() } ?: return
        val want = vibrate && !inCall
        if (want == vibrating) return
        vibrating = want
        if (!want) {
            target.cancel()
            return
        }
        val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            target.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            target.vibrate(effect, ATTRIBUTES)
        }
    }

    private fun isInCall(): Boolean = when (audio?.mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
        else -> false
    }

    /** The volume [elapsed] ms in: even steps in loudness (decibels) up to full, capped in a call. */
    private fun gain(elapsed: Long): Float {
        val fraction = if (riseMs <= 0) 1f else (elapsed.toFloat() / riseMs).coerceIn(0f, 1f)
        val decibels = RISE_FROM_DB * (1f - fraction)
        val linear = 10f.pow(decibels / DB_PER_DECADE)
        return if (inCall) linear.coerceAtMost(IN_CALL_GAIN) else linear
    }

    companion object {
        private val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        /** The rise starts 30 dB below full: quiet, yet heard in a still room. */
        const val RISE_FROM_DB = -30f
        private const val DB_PER_DECADE = 20f
        private const val IN_CALL_GAIN = 0.1f
        private const val RISE_STEP_MS = 200L
        private const val CALL_CHECK_MS = 1_000L
        private const val MILLIS_PER_SECOND = 1_000L
        private const val LOOP_FOREVER = -1
        private const val BYTES_PER_SAMPLE = 2

        private val VIBRATION_PATTERN = longArrayOf(0, 700, 500)

        private const val SAMPLE_RATE = 44_100

        /** One loop of the chime, 16-bit mono: E6 then A5, each fading like a struck bell, then a rest. */
        internal fun chime(): ShortArray {
            val note = (SAMPLE_RATE * NOTE_SECONDS).toInt()
            val rest = (SAMPLE_RATE * REST_SECONDS).toInt()
            val out = ShortArray(note * 2 + rest)
            listOf(E6, A5).forEachIndexed { n, frequency ->
                for (i in 0 until note) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val attack = (t / ATTACK_SECONDS).coerceAtMost(1.0)
                    val envelope = attack * exp(-t / DECAY_SECONDS)
                    val wave = sin(2 * PI * frequency * t) + OVERTONE * sin(2 * PI * frequency * 2 * t)
                    out[n * note + i] = (wave / (1 + OVERTONE) * envelope * AMPLITUDE * Short.MAX_VALUE).toInt().toShort()
                }
            }
            return out
        }

        private const val E6 = 1318.51
        private const val A5 = 880.0
        private const val OVERTONE = 0.3
        private const val AMPLITUDE = 0.7
        private const val NOTE_SECONDS = 0.7
        private const val REST_SECONDS = 0.8
        private const val ATTACK_SECONDS = 0.005
        private const val DECAY_SECONDS = 0.22
    }
}
