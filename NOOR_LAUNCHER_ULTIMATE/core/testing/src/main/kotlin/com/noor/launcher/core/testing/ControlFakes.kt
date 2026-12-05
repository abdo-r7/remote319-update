package com.noor.launcher.core.testing

import android.content.Intent
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.Connectivity
import com.noor.launcher.core.data.controls.DeviceControls
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.Switches
import com.noor.launcher.core.data.controls.Torch
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.controls.Volume
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The phone's switches as a test sets them. [darkThemeSwitchable] is whether Android lets NOOR flip the theme. */
class FakeDeviceControls(
    connectivity: Connectivity = Connectivity(),
    switches: Switches = Switches(),
    brightness: Brightness = Brightness(canWrite = true),
    volume: Volume = Volume(index = 7, max = 15),
    var darkThemeSwitchable: Boolean = false,
) : DeviceControls {
    val connectivityState = MutableStateFlow(connectivity)
    val switchesState = MutableStateFlow(switches)
    val brightnessState = MutableStateFlow(brightness)
    val volumeState = MutableStateFlow(volume)
    var refreshes = 0
        private set

    override val connectivity: Flow<Connectivity> = connectivityState
    override val switches: Flow<Switches> = switchesState
    override val brightness: Flow<Brightness> = brightnessState
    override val volume: Flow<Volume> = volumeState

    override fun setBrightness(level: Int): Boolean {
        if (!brightnessState.value.canWrite) return false
        brightnessState.value = brightnessState.value.copy(level = level.coerceIn(Brightness.MIN_LEVEL, Brightness.MAX_LEVEL))
        return true
    }

    override fun setAutoBrightness(on: Boolean): Boolean {
        if (!brightnessState.value.canWrite) return false
        brightnessState.value = brightnessState.value.copy(auto = on)
        return true
    }

    override fun setRotationLocked(locked: Boolean): Boolean {
        if (!brightnessState.value.canWrite) return false
        switchesState.value = switchesState.value.copy(rotationLocked = locked)
        return true
    }

    override fun setDarkTheme(on: Boolean): Boolean {
        if (!darkThemeSwitchable || switchesState.value.darkThemeScheduled) return false
        switchesState.value = switchesState.value.copy(darkTheme = on)
        return true
    }

    override fun setVolume(index: Int): Boolean {
        val current = volumeState.value
        if (current.fixed) return false
        volumeState.value = current.copy(index = index.coerceIn(current.min, current.max))
        return true
    }

    override fun canWriteSettings(): Boolean = brightnessState.value.canWrite

    override fun refresh() {
        refreshes++
    }
}

class FakeTorch(state: TorchState = TorchState(present = true, available = true)) : Torch {
    val torch = MutableStateFlow(state)
    override val state: Flow<TorchState> = torch

    override suspend fun toggle(): Boolean = set(!torch.value.on)

    override fun set(on: Boolean): Boolean {
        if (!torch.value.available) return false
        torch.value = torch.value.copy(on = on)
        return true
    }

    override fun setLevel(level: Int): Boolean {
        if (!torch.value.available) return false
        torch.value = torch.value.copy(on = true, level = level.coerceIn(1, torch.value.maxLevel))
        return true
    }
}

class FakeMediaControls(playing: NowPlaying = NowPlaying(), var access: Boolean = false) : MediaControls {
    val now = MutableStateFlow(playing)
    val sent = mutableListOf<MediaCommand>()
    override val nowPlaying: Flow<NowPlaying> = now

    override fun hasAccess(): Boolean = access

    override fun send(command: MediaCommand): Boolean {
        sent += command
        if (command == MediaCommand.PLAY_PAUSE) now.value = now.value.copy(playing = !now.value.playing)
        return true
    }

    override fun playerIntent(): Intent? = now.value.appPackage?.let { Intent(Intent.ACTION_MAIN).setPackage(it) }

    override fun accessPages(): List<Intent> = listOf(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
}
