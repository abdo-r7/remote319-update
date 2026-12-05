package com.noor.launcher.core.data.controls

import android.content.Intent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

/*
 * NOOR's Control Center reads the phone's switches and changes what Android lets an app change.
 * Wi-Fi, mobile data, airplane mode, Bluetooth, location and battery saver can only be switched by
 * the user in Android's own pages since Android 10 (an app may no longer flip them), so the Control
 * Center shows their state and opens the right page or panel. The flashlight, media playback and
 * media volume it changes itself; brightness and rotation lock once the user allows "Modify system
 * settings"; the dark theme where Android accepts it.
 */

enum class WifiState { OFF, ON, CONNECTED }

data class Connectivity(
    val airplane: Boolean = false,
    val wifi: WifiState = WifiState.OFF,
    /** Whether mobile data is on; null when no SIM is ready for it. */
    val mobileData: Boolean? = null,
    /** Whether Bluetooth is on; null when the phone has none. */
    val bluetooth: Boolean? = null,
)

data class Switches(
    val location: Boolean = false,
    val batterySaver: Boolean = false,
    val darkTheme: Boolean = false,
    /** The dark theme follows a schedule: NOOR leaves it to Android's display settings. */
    val darkThemeScheduled: Boolean = false,
    val rotationLocked: Boolean = false,
)

/**
 * The screen's brightness as Android stores it, [level] from [MIN_LEVEL] to [MAX_LEVEL].
 * [canWrite] is Android's "Modify system settings" access, which brightness and rotation lock need.
 */
data class Brightness(val level: Int = MAX_LEVEL / 2, val auto: Boolean = false, val canWrite: Boolean = false) {
    companion object {
        /** The lowest level NOOR sets: 0 would leave the choice of "off" to the phone's driver. */
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 255
    }
}

/** Media volume in Android's steps. [fixed] phones (some cars and TVs) cannot change it. */
data class Volume(val index: Int = 0, val min: Int = 0, val max: Int = 15, val fixed: Boolean = false) {
    val fraction: Float get() = if (max <= min) 0f else (index - min).toFloat() / (max - min)
}

/**
 * The flashlight. [present] is whether the phone has one at all; [available] is false while another
 * app holds the camera. [maxLevel] above 1 means its brightness can be set (Android 13 and later).
 */
data class TorchState(
    val present: Boolean = false,
    val available: Boolean = false,
    val on: Boolean = false,
    val level: Int = 1,
    val maxLevel: Int = 1,
)

enum class MediaCommand { PLAY_PAUSE, NEXT, PREVIOUS }

/**
 * What plays. Without notification access NOOR knows only whether something plays ([detailed] is
 * false); with it, the title, artist, artwork and app of the media session Android reports.
 */
data class NowPlaying(
    val detailed: Boolean = false,
    val playing: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val appPackage: String? = null,
    val art: Bitmap? = null,
    val canSkipNext: Boolean = true,
    val canSkipPrevious: Boolean = true,
)

/** The phone's switches, brightness and volume, read only while collected. */
interface DeviceControls {
    val connectivity: Flow<Connectivity>
    val switches: Flow<Switches>
    val brightness: Flow<Brightness>
    val volume: Flow<Volume>

    /** Sets the brightness level; false without "Modify system settings" access. */
    fun setBrightness(level: Int): Boolean
    fun setAutoBrightness(on: Boolean): Boolean
    fun setRotationLocked(locked: Boolean): Boolean

    /**
     * Turns the dark theme on or off. Most phones keep this to Android's own settings (it needs a
     * system permission); false then, and the caller opens [ControlPage.DARK_THEME].
     */
    fun setDarkTheme(on: Boolean): Boolean
    fun setVolume(index: Int): Boolean

    /** Whether the user allowed NOOR to "Modify system settings" (brightness and rotation). */
    fun canWriteSettings(): Boolean

    /** Reads again what Android announces no change for: access granted in Settings, mobile data. */
    fun refresh()
}

interface Torch {
    val state: Flow<TorchState>

    /** Turns the flashlight on or off; false when the phone has none or the camera is busy. */
    suspend fun toggle(): Boolean
    fun set(on: Boolean): Boolean

    /** Turns it on at [level] (1 to [TorchState.maxLevel]). */
    fun setLevel(level: Int): Boolean
}

interface MediaControls {
    val nowPlaying: Flow<NowPlaying>

    /** Whether the user gave NOOR notification access, which Android requires to read media sessions. */
    fun hasAccess(): Boolean
    fun send(command: MediaCommand): Boolean

    /** The app that plays, to open from the media tile; null when NOOR does not know it. */
    fun playerIntent(): Intent?

    /** Android's page where the user gives or takes back that access, most specific first. */
    fun accessPages(): List<Intent>
}
