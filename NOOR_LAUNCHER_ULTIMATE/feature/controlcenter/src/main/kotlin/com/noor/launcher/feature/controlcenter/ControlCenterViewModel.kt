package com.noor.launcher.feature.controlcenter

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.BrightnessCurve
import com.noor.launcher.core.data.controls.Connectivity
import com.noor.launcher.core.data.controls.DeviceControls
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.QuickApps
import com.noor.launcher.core.data.controls.Switches
import com.noor.launcher.core.data.controls.Torch
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.controls.Volume
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.data.system.GestureService
import com.noor.launcher.core.data.system.SystemAction
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ControlCenterUiState(
    val connectivity: Connectivity = Connectivity(),
    val switches: Switches = Switches(),
    val brightness: Brightness = Brightness(),
    val volume: Volume = Volume(),
    val torch: TorchState = TorchState(),
    val media: NowPlaying = NowPlaying(),
    /** The name of the app that plays, when NOOR may know it. */
    val mediaApp: String? = null,
    /** The player as an app in NOOR, so it opens like one: a locked player asks first. */
    val mediaAppKey: AppKey? = null,
    val prayer: PrayerState = PrayerState.NeedsLocation,
    val quickApps: List<LauncherApp> = emptyList(),
    /** With NOOR's gesture service on, Android's own Quick Settings are one tap away. */
    val gestureServiceOn: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ControlCenterViewModel @Inject constructor(
    private val controls: DeviceControls,
    private val torch: Torch,
    private val media: MediaControls,
    prayers: PrayerRepository,
    apps: AppsRepository,
    hidden: HiddenAppsRepository,
    settings: SettingsRepository,
    private val defaultApps: DefaultAppsResolver,
    private val appActions: AppActions,
    private val gestureService: GestureService,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    /** Bumped each time the panel is shown: media is followed afresh, as access may have changed. */
    private val shows = MutableStateFlow(0)

    /** NOOR's choice of quick apps, looked up again each time the panel is shown (apps come and go). */
    private val defaultPackages = MutableStateFlow<List<String>>(emptyList())

    // The newest wish wins: a slider sends many values a second, Android needs only the last.
    private val brightnessWrites = MutableSharedFlow<Int>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val volumeWrites = MutableSharedFlow<Int>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private data class Device(
        val connectivity: Connectivity,
        val switches: Switches,
        val brightness: Brightness,
        val volume: Volume,
        val torch: TorchState,
    )

    private val device: Flow<Device> = combine(controls.connectivity, controls.switches, controls.brightness, controls.volume, torch.state, ::Device)

    private val quickApps: Flow<List<LauncherApp>> = combine(
        settings.settings.map { it.controlCenter.quickApps }.distinctUntilChanged(),
        defaultPackages,
        apps.catalog,
        hidden.hidden,
    ) { chosen, defaults, catalog, hiddenKeys -> QuickApps.resolve(chosen, defaults, catalog, hiddenKeys) }

    private val nowPlaying: Flow<Pair<NowPlaying, LauncherApp?>> = combine(shows.flatMapLatest { media.nowPlaying }, apps.catalog) { now, catalog ->
        now to now.appPackage?.let { pkg -> catalog.apps.firstOrNull { it.packageName == pkg } }
    }

    val uiState: StateFlow<ControlCenterUiState> = combine(
        device,
        nowPlaying,
        prayers.state,
        quickApps,
        gestureService.isOn,
    ) { d, (now, app), prayer, quick, serviceOn ->
        ControlCenterUiState(
            connectivity = d.connectivity,
            switches = d.switches,
            brightness = d.brightness,
            volume = d.volume,
            torch = d.torch,
            media = now,
            mediaApp = app?.label,
            mediaAppKey = app?.key,
            prayer = prayer,
            quickApps = quick,
            gestureServiceOn = serviceOn,
        )
        // Android is listened to only while the panel shows, and a second after it closes.
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ControlCenterUiState())

    init {
        viewModelScope.launch(io) { brightnessWrites.collect { controls.setBrightness(it) } }
        viewModelScope.launch(io) { volumeWrites.collect { controls.setVolume(it) } }
    }

    /** The panel came into view (or back from Android's settings): read what may have changed. */
    fun onShown() {
        shows.value++
        controls.refresh()
        viewModelScope.launch(io) { defaultPackages.value = defaultApps.controlCenterPackages() }
    }

    /** Sets the brightness at slider [position]; false without "Modify system settings" access. */
    fun setBrightness(position: Float): Boolean {
        if (!uiState.value.brightness.canWrite) return false
        brightnessWrites.tryEmit(BrightnessCurve.level(position))
        return true
    }

    /** Sets the media volume at [fraction] of its range; false where it is fixed. */
    fun setVolume(fraction: Float): Boolean {
        val volume = uiState.value.volume
        if (volume.fixed) return false
        volumeWrites.tryEmit((volume.min + fraction.coerceIn(0f, 1f) * (volume.max - volume.min)).roundToInt())
        return true
    }

    fun toggleTorch(): Boolean = torch.set(!uiState.value.torch.on)

    fun setTorchLevel(level: Int): Boolean = torch.setLevel(level)

    /** False when Android keeps the dark theme to its own page: the caller opens it. */
    fun toggleDarkTheme(): Boolean = controls.setDarkTheme(!uiState.value.switches.darkTheme)

    /** False without "Modify system settings" access. */
    fun toggleRotationLock(): Boolean = controls.setRotationLocked(!uiState.value.switches.rotationLocked)

    fun media(command: MediaCommand): Boolean = media.send(command)

    /**
     * Opens the player as the app it is in NOOR, through NOOR's lock like any app; false if it
     * couldn't. Null when the player isn't one of NOOR's apps (it can't be locked then): the caller
     * opens [playerIntent] instead. Never falls back to it for an app NOOR knows, or a locked
     * player would open without asking.
     */
    fun launchPlayer(bounds: Rect?, options: Bundle?): Boolean? = uiState.value.mediaAppKey?.let { appActions.launch(it, bounds, options) }

    fun playerIntent(): Intent? = media.playerIntent()

    fun mediaAccessPages(): List<Intent> = media.accessPages()

    fun launch(app: LauncherApp, bounds: Rect?, options: Bundle?): Boolean = appActions.launch(app.key, bounds, options)

    fun openSystemQuickSettings(): Boolean = gestureService.perform(SystemAction.QUICK_SETTINGS)

    private companion object {
        const val STOP_TIMEOUT_MS = 1_000L
    }
}
