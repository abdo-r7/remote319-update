package com.noor.launcher.core.common.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** System conditions that NOOR adapts to (Battery Saver, "Remove animations"). */
interface DeviceConditions {
    val powerSaveMode: Flow<Boolean>
    fun isPowerSaveMode(): Boolean

    /** True when the user turned animations off in Developer options / Accessibility. */
    fun systemAnimationsDisabled(): Boolean
}

@Singleton
class AndroidDeviceConditions @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DeviceConditions {

    private val powerManager = context.getSystemService(PowerManager::class.java)

    override fun isPowerSaveMode(): Boolean = powerManager?.isPowerSaveMode == true

    override val powerSaveMode: Flow<Boolean> = callbackFlow {
        trySend(isPowerSaveMode())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(isPowerSaveMode())
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    override fun systemAnimationsDisabled(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
