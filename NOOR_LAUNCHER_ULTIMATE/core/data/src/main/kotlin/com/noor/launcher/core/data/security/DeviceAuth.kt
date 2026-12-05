package com.noor.launcher.core.data.security

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.os.Build
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the phone can check a fingerprint (a strong biometric, as Android grades them). */
enum class Biometrics {
    READY,

    /** The sensor is there but no finger is enrolled. */
    NOT_ENROLLED,

    /** No strong biometric sensor. */
    NONE,

    /** There, but not usable right now (busy, or waiting for a security update). */
    UNAVAILABLE,
}

/** What the phone itself can check, read fresh each time (the owner may change it in Settings). */
data class DeviceAuthState(
    /** The phone has a PIN, pattern or password. */
    val screenLock: Boolean,
    val biometrics: Biometrics,
)

interface DeviceAuth {
    fun state(): DeviceAuthState
}

@Singleton
class AndroidDeviceAuth @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DeviceAuth {
    override fun state(): DeviceAuthState {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val manager = context.getSystemService(BiometricManager::class.java)
        // Android answers only with USE_BIOMETRIC (in NOOR's manifest); should a build refuse
        // anyway, the fingerprint is "unavailable", never a crash.
        val code = runCatching {
            when {
                manager == null -> BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                else -> @Suppress("DEPRECATION") manager.canAuthenticate()
            }
        }.getOrDefault(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)
        val biometrics = when (code) {
            BiometricManager.BIOMETRIC_SUCCESS -> Biometrics.READY
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Biometrics.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> Biometrics.NONE
            else -> Biometrics.UNAVAILABLE
        }
        return DeviceAuthState(screenLock = keyguard?.isDeviceSecure == true, biometrics = biometrics)
    }
}

/**
 * Whether the lock can check anyone at all with these settings: the phone's own lock needs a
 * screen lock, NOOR's PIN needs a PIN. When it can't, nothing is really protected and NOOR says
 * so instead of pretending.
 */
fun LockSettings.canCheck(device: DeviceAuthState): Boolean = when (method) {
    LockMethod.PHONE -> device.screenLock
    LockMethod.NOOR_PIN -> hasPin
}

/** With [LockMethod.NOOR_PIN], a fingerprint is offered first. */
fun LockSettings.offersFingerprint(device: DeviceAuthState): Boolean =
    method == LockMethod.NOOR_PIN && fingerprintWithPin && device.biometrics == Biometrics.READY
