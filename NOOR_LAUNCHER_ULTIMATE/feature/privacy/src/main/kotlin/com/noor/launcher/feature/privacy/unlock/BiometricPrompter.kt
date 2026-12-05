package com.noor.launcher.feature.privacy.unlock

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.staticCompositionLocalOf

/** Shows Android's own biometric prompt; a test puts a fake in its place. */
interface BiometricPrompter {
    fun show(kind: PromptKind, title: String, subtitle: String?, usePinLabel: String, onResult: (PromptResult) -> Unit)
    fun cancel()
}

/**
 * Android's BiometricPrompt, from the platform (no extra library: NOOR needs Android 10 or
 * later, which has it). The phone's kind allows a fingerprint or the phone's PIN, pattern or
 * password; the fingerprint kind allows a strong biometric only, with "Use NOOR PIN" as its other
 * button.
 */
class PlatformBiometricPrompter(private val context: Context) : BiometricPrompter {
    private var signal: CancellationSignal? = null

    override fun show(kind: PromptKind, title: String, subtitle: String?, usePinLabel: String, onResult: (PromptResult) -> Unit) {
        cancel()
        val executor = context.mainExecutor
        val builder = BiometricPrompt.Builder(context).setTitle(title).setConfirmationRequired(false)
        if (!subtitle.isNullOrEmpty()) builder.setSubtitle(subtitle)
        // One answer per prompt, whichever way it ends.
        var answered = false
        val answer: (PromptResult) -> Unit = { result ->
            if (!answered) {
                answered = true
                onResult(result)
            }
        }
        when (kind) {
            PromptKind.PHONE ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                } else {
                    @Suppress("DEPRECATION") builder.setDeviceCredentialAllowed(true)
                }
            PromptKind.FINGERPRINT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                builder.setNegativeButton(usePinLabel, executor) { _, _ -> answer(PromptResult.UsePin) }
            }
        }
        val prompt = runCatching { builder.build() }.getOrElse { return answer(PromptResult.Unavailable) }
        val cancellation = CancellationSignal().also { signal = it }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = answer(PromptResult.Succeeded)

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = answer(errorCode.toResult())
            // onAuthenticationFailed (a finger that didn't match) keeps the prompt up: Android says so.
        }
        runCatching { prompt.authenticate(cancellation, executor, callback) }
            .onFailure { answer(PromptResult.Unavailable) }
    }

    override fun cancel() {
        signal?.cancel()
        signal = null
    }

    // A newer error code is only a number to compare: safe on older Android.
    @SuppressLint("InlinedApi")
    private fun Int.toResult(): PromptResult = when (this) {
        // Android calls the button's own listener; some builds report it as this error as well.
        NEGATIVE_BUTTON -> PromptResult.UsePin
        BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT, BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT -> PromptResult.LockedOut
        BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL -> PromptResult.NoScreenLock
        BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS,
        BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT,
        BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE,
        BiometricPrompt.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED,
        -> PromptResult.Unavailable
        else -> PromptResult.Canceled
    }
}

/** Android's code for the prompt's own button (BiometricConstants.BIOMETRIC_ERROR_NEGATIVE_BUTTON, not public). */
private const val NEGATIVE_BUTTON = 13

/** The prompter the lock screen uses; null means Android's own, made from the current context. */
val LocalBiometricPrompter = staticCompositionLocalOf<BiometricPrompter?> { null }
