package com.noor.launcher.core.data.controls

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Media through Android's public APIs.
 *
 * Without notification access NOOR sends the media keys a headset would send (play/pause, next,
 * previous), which Android gives to the app that last played, and knows only whether something
 * plays. Android shows an app the media sessions themselves (title, artist, artwork) only when the
 * user has given it notification access; NOOR's listener for that ignores every notification
 * (see the app's NoorMediaListener) and nothing it reads is stored or sent anywhere.
 */
@Singleton
class AndroidMediaControls @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : MediaControls {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val sessions: MediaSessionManager? = context.getSystemService(MediaSessionManager::class.java)
    private val notifications: NotificationManager? = context.getSystemService(NotificationManager::class.java)

    /** The session the Control Center shows, while it is open. */
    @Volatile private var shown: MediaController? = null

    /** NOOR's notification listener, found in its manifest rather than named here. */
    private val listener: ComponentName? by lazy {
        context.packageManager
            .queryIntentServices(Intent(NotificationListenerService.SERVICE_INTERFACE).setPackage(context.packageName), 0)
            .firstOrNull()
            ?.serviceInfo
            ?.let { ComponentName(it.packageName, it.name) }
    }

    override fun hasAccess(): Boolean {
        val component = listener ?: return false
        return runCatching { notifications?.isNotificationListenerAccessGranted(component) }.getOrNull() == true
    }

    override val nowPlaying: Flow<NowPlaying> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val component = listener
        val manager = sessions
        val detailed = if (component != null && manager != null && hasAccess()) followSessions(manager, component, handler) else null
        val stop = detailed ?: followPlayback(handler)
        awaitClose { stop() }
    }.conflate().distinctUntilChanged()

    /** Whether anything plays, from Android's playback reports: all NOOR may know without access. */
    private fun ProducerScope<NowPlaying>.followPlayback(handler: Handler): () -> Unit {
        val am = audio
        val read = { NowPlaying(detailed = false, playing = am?.isMusicActive == true) }
        val playback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                trySend(read())
            }
        }
        am?.registerAudioPlaybackCallback(playback, handler)
        trySend(read())
        return { am?.unregisterAudioPlaybackCallback(playback) }
    }

    /**
     * Follows the media session that plays, or else the most recent one. Null when Android refuses
     * (the access was taken back a moment ago): the caller falls back to [followPlayback].
     */
    private fun ProducerScope<NowPlaying>.followSessions(manager: MediaSessionManager, component: ComponentName, handler: Handler): (() -> Unit)? {
        var current: MediaController? = null
        val art = ArtCache()
        lateinit var callback: MediaController.Callback
        fun publish() {
            trySend(describe(current, art))
        }
        fun choose(controllers: List<MediaController>?) {
            val chosen = MediaSessions.pick(controllers.orEmpty()) { it.playbackState?.state }
            if (chosen?.sessionToken != current?.sessionToken) {
                current?.unregisterCallback(callback)
                chosen?.registerCallback(callback, handler)
                current = chosen
            }
            shown = chosen
            publish()
        }
        callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onSessionDestroyed() = choose(runCatching { manager.getActiveSessions(component) }.getOrNull())
        }
        val changes = MediaSessionManager.OnActiveSessionsChangedListener { choose(it) }
        try {
            manager.addOnActiveSessionsChangedListener(changes, component, handler)
            choose(manager.getActiveSessions(component))
        } catch (e: SecurityException) {
            runCatching { manager.removeOnActiveSessionsChangedListener(changes) }
            current?.unregisterCallback(callback)
            shown = null
            return null
        }
        return {
            runCatching { manager.removeOnActiveSessionsChangedListener(changes) }
            current?.unregisterCallback(callback)
            shown = null
        }
    }

    private fun describe(controller: MediaController?, art: ArtCache): NowPlaying {
        if (controller == null) return NowPlaying(detailed = true, playing = false)
        val metadata = controller.metadata
        val description = metadata?.description
        val state = controller.playbackState
        val actions = state?.actions ?: 0L
        return NowPlaying(
            detailed = true,
            playing = MediaSessions.isPlaying(state?.state),
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: description?.title?.toString()?.takeIf { it.isNotBlank() },
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
                ?: description?.subtitle?.toString()?.takeIf { it.isNotBlank() },
            appPackage = controller.packageName,
            art = art.scaled(
                metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: description?.iconBitmap,
            ),
            // A player that states no actions is asked anyway: most simply ignore what they lack.
            canSkipNext = state == null || actions == 0L || actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            canSkipPrevious = state == null || actions == 0L || actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
        )
    }

    override fun send(command: MediaCommand): Boolean {
        val controller = shown
        if (controller != null) {
            val controls = controller.transportControls
            when (command) {
                MediaCommand.PLAY_PAUSE -> if (MediaSessions.isPlaying(controller.playbackState?.state)) controls.pause() else controls.play()
                MediaCommand.NEXT -> controls.skipToNext()
                MediaCommand.PREVIOUS -> controls.skipToPrevious()
            }
            return true
        }
        val am = audio ?: return false
        val code = when (command) {
            MediaCommand.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaCommand.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaCommand.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        return runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }.isSuccess
    }

    override fun playerIntent(): Intent? {
        val pkg = shown?.packageName ?: return null
        return context.packageManager.getLaunchIntentForPackage(pkg)
    }

    override fun accessPages(): List<Intent> {
        val component = listener
        val detail = if (component != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        } else {
            null
        }
        return listOfNotNull(detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Artwork is scaled down once per picture: players often hand over a full-size cover. */
    private class ArtCache {
        private var source: Bitmap? = null
        private var result: Bitmap? = null

        fun scaled(bitmap: Bitmap?): Bitmap? {
            if (bitmap == null || bitmap.isRecycled) return null
            if (bitmap === source) return result
            val longest = max(bitmap.width, bitmap.height)
            val out = if (longest <= ART_SIZE_PX) {
                bitmap
            } else {
                val scale = ART_SIZE_PX.toFloat() / longest
                runCatching {
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                        (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                        true,
                    )
                }.getOrNull()
            }
            source = bitmap
            result = out
            return out
        }
    }

    private companion object {
        /** Big enough for the Control Center's artwork at any density NOOR runs at. */
        const val ART_SIZE_PX = 256
    }
}

/** Rules for media sessions, kept apart from Android so they can be tested on their own. */
object MediaSessions {
    /** States in which a session counts as playing. */
    fun isPlaying(state: Int?): Boolean = when (state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        -> true
        else -> false
    }

    /**
     * The session to show: the first that plays, else the first of all. Android lists the active
     * sessions most important first.
     */
    fun <T> pick(sessions: List<T>, stateOf: (T) -> Int?): T? =
        sessions.firstOrNull { isPlaying(stateOf(it)) } ?: sessions.firstOrNull()
}
