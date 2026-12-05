package com.noor.launcher.core.data.controls

import android.app.UiModeManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.database.ContentObserver
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.device.DeviceConditions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * [DeviceControls] on Android's public APIs. Each flow listens to Android only while it is
 * collected (while the Control Center is open), and stops the moment it is not.
 */
@Singleton
class AndroidDeviceControls @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val conditions: DeviceConditions,
) : DeviceControls {
    private val resolver = context.contentResolver
    private val wifiManager: WifiManager? = context.getSystemService(WifiManager::class.java)
    private val connectivityManager: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)
    private val telephony: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)
    private val bluetooth: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val locationManager: LocationManager? = context.getSystemService(LocationManager::class.java)
    private val uiMode: UiModeManager? = context.getSystemService(UiModeManager::class.java)
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pokes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override fun refresh() {
        pokes.tryEmit(Unit)
    }

    override val connectivity: Flow<Connectivity> = callbackFlow {
        // Wi-Fi networks the phone is joined to: connected while there is at least one.
        val joined = Collections.synchronizedSet(HashSet<Network>())
        val read = {
            Connectivity(
                airplane = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0,
                wifi = when {
                    runCatching { wifiManager?.isWifiEnabled }.getOrNull() != true -> WifiState.OFF
                    joined.isNotEmpty() -> WifiState.CONNECTED
                    else -> WifiState.ON
                },
                mobileData = mobileData(),
                bluetooth = bluetooth?.let { adapter -> runCatching { adapter.isEnabled }.getOrNull() },
            )
        }
        val wifiNetworks = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                joined += network
                trySend(read())
            }

            override fun onLost(network: Network) {
                joined -= network
                trySend(read())
            }
        }
        // Mobile data has no change broadcast an app may receive; the default network moving is
        // the sign that it may have changed.
        val defaultNetwork = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(read())
            }

            override fun onLost(network: Network) {
                trySend(read())
            }
        }
        val wifiRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val networks = connectivityManager
        val registered = networks != null && runCatching {
            networks.registerNetworkCallback(wifiRequest, wifiNetworks, mainHandler)
            networks.registerDefaultNetworkCallback(defaultNetwork, mainHandler)
        }.isSuccess
        val stop = listen(
            read = read,
            actions = listOf(Intent.ACTION_AIRPLANE_MODE_CHANGED, WifiManager.WIFI_STATE_CHANGED_ACTION, BluetoothAdapter.ACTION_STATE_CHANGED),
        )
        awaitClose {
            stop()
            if (registered) {
                runCatching { networks.unregisterNetworkCallback(wifiNetworks) }
                runCatching { networks.unregisterNetworkCallback(defaultNetwork) }
            }
        }
    }.conflate().distinctUntilChanged()

    override val switches: Flow<Switches> = callbackFlow {
        val read = {
            val mode = uiMode?.nightMode ?: UiModeManager.MODE_NIGHT_NO
            Switches(
                location = runCatching { locationManager?.isLocationEnabled }.getOrNull() == true,
                batterySaver = conditions.isPowerSaveMode(),
                darkTheme = when (mode) {
                    UiModeManager.MODE_NIGHT_YES -> true
                    UiModeManager.MODE_NIGHT_NO -> false
                    // On a schedule: what the screen shows now.
                    else -> Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                },
                darkThemeScheduled = mode == UiModeManager.MODE_NIGHT_AUTO || mode == UiModeManager.MODE_NIGHT_CUSTOM,
                rotationLocked = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0,
            )
        }
        // The dark theme changing is a configuration change.
        val configuration = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                trySend(read())
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }
        context.registerComponentCallbacks(configuration)
        val stop = listen(
            read = read,
            actions = listOf(LocationManager.MODE_CHANGED_ACTION, PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            uris = listOf(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION)),
        )
        awaitClose {
            stop()
            context.unregisterComponentCallbacks(configuration)
        }
    }.conflate().distinctUntilChanged()

    override val brightness: Flow<Brightness> = callbackFlow {
        val read = {
            Brightness(
                level = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, Brightness.MAX_LEVEL / 2)
                    .coerceIn(Brightness.MIN_LEVEL, Brightness.MAX_LEVEL),
                auto = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) ==
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                canWrite = canWriteSettings(),
            )
        }
        val stop = listen(
            read = read,
            uris = listOf(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
            ),
        )
        awaitClose { stop() }
    }.conflate().distinctUntilChanged()

    override val volume: Flow<Volume> = callbackFlow {
        val read = {
            val am = audio
            if (am == null) {
                Volume(fixed = true)
            } else {
                Volume(
                    index = am.getStreamVolume(AudioManager.STREAM_MUSIC),
                    min = am.getStreamMinVolume(AudioManager.STREAM_MUSIC),
                    max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    fixed = am.isVolumeFixed,
                )
            }
        }
        // Not in the SDK, but sent by Android on every volume change since its first versions.
        // Should a phone not send it, the slider still sets the volume and reads it on opening.
        val stop = listen(read = read, actions = listOf(VOLUME_CHANGED_ACTION))
        awaitClose { stop() }
    }.conflate().distinctUntilChanged()

    override fun setBrightness(level: Int): Boolean =
        writeSystem(Settings.System.SCREEN_BRIGHTNESS, level.coerceIn(Brightness.MIN_LEVEL, Brightness.MAX_LEVEL))

    override fun setAutoBrightness(on: Boolean): Boolean = writeSystem(
        Settings.System.SCREEN_BRIGHTNESS_MODE,
        if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
    )

    override fun setRotationLocked(locked: Boolean): Boolean =
        writeSystem(Settings.System.ACCELEROMETER_ROTATION, if (locked) 0 else 1)

    override fun setDarkTheme(on: Boolean): Boolean {
        val manager = uiMode ?: return false
        val mode = manager.nightMode
        // A schedule the user set stays theirs: Android's page changes it.
        if (mode != UiModeManager.MODE_NIGHT_YES && mode != UiModeManager.MODE_NIGHT_NO) return false
        val wanted = if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
        if (mode == wanted) return true
        // Android ignores this, without an error, unless the phone lets apps change the theme.
        runCatching { manager.nightMode = wanted }
        val applied = manager.nightMode == wanted
        if (applied) refresh()
        return applied
    }

    override fun setVolume(index: Int): Boolean {
        val am = audio ?: return false
        if (am.isVolumeFixed) return false
        val min = am.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val done = runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, index.coerceIn(min, max), 0) }.isSuccess
        if (done) refresh()
        return done
    }

    override fun canWriteSettings(): Boolean = runCatching { Settings.System.canWrite(context) }.getOrDefault(false)

    private fun writeSystem(name: String, value: Int): Boolean {
        if (!canWriteSettings()) return false
        val done = runCatching { Settings.System.putInt(resolver, name, value) }.getOrDefault(false)
        if (done) refresh()
        return done
    }

    /** Mobile data of the SIM Android uses for data; null without one ready. */
    private fun mobileData(): Boolean? {
        val manager = telephony ?: return null
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return null
        val subscription = SubscriptionManager.getDefaultDataSubscriptionId()
        if (subscription == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return null
        // NOOR holds ACCESS_NETWORK_STATE, one of the permissions this read takes, from install;
        // a phone that refuses it all the same shows the tile as it does without a SIM ready.
        return try {
            val sim = manager.createForSubscriptionId(subscription)
            if (sim.simState != TelephonyManager.SIM_STATE_READY) null else sim.isDataEnabled
        } catch (e: SecurityException) {
            null
        } catch (e: RuntimeException) {
            null // a telephony service that is not there yet
        }
    }

    /**
     * Sends [read] now, on each broadcast of [actions], each change of [uris] and each [refresh].
     * Returns what stops listening.
     */
    private fun <T> ProducerScope<T>.listen(read: () -> T, actions: List<String> = emptyList(), uris: List<Uri> = emptyList()): () -> Unit {
        val receiver = actions.takeIf { it.isNotEmpty() }?.let { list ->
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    trySend(read())
                }
            }.also { receiver ->
                val filter = IntentFilter().apply { list.forEach(::addAction) }
                // All are protected broadcasts that only Android itself sends.
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }
        }
        val observer = uris.takeIf { it.isNotEmpty() }?.let { list ->
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    trySend(read())
                }
            }.also { observer -> list.forEach { resolver.registerContentObserver(it, false, observer) } }
        }
        val refreshes = launch { pokes.collect { trySend(read()) } }
        trySend(read())
        return {
            refreshes.cancel()
            receiver?.let { runCatching { context.unregisterReceiver(it) } }
            observer?.let { resolver.unregisterContentObserver(it) }
        }
    }

    private companion object {
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }
}
