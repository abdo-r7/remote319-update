package com.noor.launcher.feature.privacy.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.security.DeviceAuth
import com.noor.launcher.core.data.security.PinCheck
import com.noor.launcher.core.data.security.canCheck
import com.noor.launcher.core.data.security.offersFingerprint
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which of Android's prompts to show. */
enum class PromptKind {
    /** A fingerprint, or the phone's PIN, pattern or password. */
    PHONE,

    /** A fingerprint only, with "Use NOOR PIN" as its other button. */
    FINGERPRINT,
}

/** How Android's prompt ended. */
sealed interface PromptResult {
    data object Succeeded : PromptResult

    /** The owner chose NOOR's PIN instead. */
    data object UsePin : PromptResult

    /** Closed, or timed out, without an answer. */
    data object Canceled : PromptResult

    /** Too many fingers that didn't match: Android rests the sensor for a while. */
    data object LockedOut : PromptResult

    /** The phone has no screen lock to fall back on. */
    data object NoScreenLock : PromptResult

    /** No finger enrolled, or the sensor can't be used now. */
    data object Unavailable : PromptResult
}

/** Where unlocking stands. */
sealed interface UnlockStep {
    data object Loading : UnlockStep

    /** Unlocked, or never locked: what was asked for can show. */
    data object Open : UnlockStep

    /** Android's prompt is up (or about to be). [attempt] changes to show it again. */
    data class Prompt(val kind: PromptKind, val attempt: Int) : UnlockStep

    /** Waiting for the owner to ask for the prompt again. */
    data object Idle : UnlockStep

    /** NOOR's PIN pad. */
    data object Pin : UnlockStep

    /** Nothing can be checked: no screen lock (the phone's lock) or no PIN (NOOR's). */
    data object CantCheck : UnlockStep
}

/** What the lock screen says under the dots. */
sealed interface UnlockMessage {
    data class WrongPin(val triesLeft: Int) : UnlockMessage

    /** Too many wrong PINs: [seconds] to wait. */
    data class Wait(val seconds: Int) : UnlockMessage

    /** The fingerprint sensor is resting after too many tries. */
    data object FingerprintLockedOut : UnlockMessage
}

data class UnlockUiState(
    val target: LockTarget? = null,
    val step: UnlockStep = UnlockStep.Loading,
    val method: LockMethod = LockMethod.PHONE,
    val pinLength: Int = 6,
    /** Digits typed so far (the digits themselves stay in the view model). */
    val entered: Int = 0,
    val message: UnlockMessage? = null,
    /** A fingerprint button on the PIN pad. */
    val fingerprint: Boolean = false,
    /** "Forgot PIN?": the phone's own lock opens instead. */
    val canUsePhoneLock: Boolean = false,
    /** Bumped on a wrong PIN, so the dots shake. */
    val shakes: Int = 0,
) {
    val waiting: Boolean get() = message is UnlockMessage.Wait
}

/**
 * The lock screen's logic, for an app opened from NOOR and for NOOR's own locked pages alike:
 * Android's prompt when the lock is the phone's (or a fingerprint before NOOR's PIN), else the
 * PIN pad; wrong PINs count towards a wait, kept on disk by [AppLock].
 */
@HiltViewModel
class UnlockViewModel @Inject constructor(
    private val lock: AppLock,
    private val device: DeviceAuth,
    private val time: TimeSource,
) : ViewModel() {

    private val state = MutableStateFlow(UnlockUiState())
    val uiState: StateFlow<UnlockUiState> = state.asStateFlow()

    private val digits = StringBuilder()
    private var attempts = 0
    private var countdown: Job? = null
    private var checking = false

    /** Whether [target] is locked now, as NOOR's lock changes; null until the lock is read. */
    fun locked(target: LockTarget): Flow<Boolean?> = lock.locked(target)

    /**
     * Starts unlocking [target]. Does nothing while it is already under way for it; after it was
     * opened (and locked again since), starts over.
     */
    fun start(target: LockTarget) {
        val now = state.value
        if (now.target == target && now.step != UnlockStep.Open) return
        state.value = UnlockUiState(target = target)
        viewModelScope.launch {
            val settings = lock.settings.filterNotNull().first()
            if (!lock.isLocked(target)) return@launch open(markUnlocked = false)
            val phone = device.state()
            val fingerprint = settings.offersFingerprint(phone)
            state.update {
                it.copy(
                    method = settings.method,
                    pinLength = settings.pinLength.takeIf { len -> len > 0 } ?: it.pinLength,
                    fingerprint = fingerprint,
                    canUsePhoneLock = settings.method == LockMethod.NOOR_PIN && phone.screenLock,
                )
            }
            val step = when {
                !settings.canCheck(phone) -> UnlockStep.CantCheck
                settings.method == LockMethod.PHONE -> prompt(PromptKind.PHONE)
                fingerprint -> prompt(PromptKind.FINGERPRINT)
                else -> UnlockStep.Pin
            }
            state.update { it.copy(step = step) }
        }
    }

    fun onPrompt(result: PromptResult) {
        val s = state.value
        val kind = (s.step as? UnlockStep.Prompt)?.kind ?: return
        val pinPad = s.method == LockMethod.NOOR_PIN
        val next: UnlockStep = when (result) {
            PromptResult.Succeeded -> return open(markUnlocked = true)
            PromptResult.UsePin -> UnlockStep.Pin
            PromptResult.Canceled, PromptResult.Unavailable -> if (pinPad) UnlockStep.Pin else UnlockStep.Idle
            PromptResult.LockedOut -> {
                if (pinPad) state.update { it.copy(message = UnlockMessage.FingerprintLockedOut, fingerprint = false) }
                if (pinPad) UnlockStep.Pin else UnlockStep.Idle
            }
            // The phone's lock was removed while NOOR relied on it.
            PromptResult.NoScreenLock -> if (kind == PromptKind.PHONE && !pinPad) UnlockStep.CantCheck else UnlockStep.Pin
        }
        state.update { it.copy(step = next) }
    }

    /** Shows Android's prompt again: the fingerprint button, or "Unlock" after a cancel. */
    fun retryPrompt() {
        val s = state.value
        val kind = if (s.method == LockMethod.PHONE) PromptKind.PHONE else PromptKind.FINGERPRINT
        if (kind == PromptKind.FINGERPRINT && !s.fingerprint) return
        state.update { it.copy(step = prompt(kind)) }
    }

    /** "Forgot PIN?": the phone's own lock opens instead, once. */
    fun usePhoneLock() {
        if (!state.value.canUsePhoneLock) return
        state.update { it.copy(step = prompt(PromptKind.PHONE)) }
    }

    fun digit(d: Int) {
        val s = state.value
        if (s.step != UnlockStep.Pin || s.waiting || checking || d !in 0..9 || digits.length >= s.pinLength) return
        digits.append(('0' + d))
        state.update { it.copy(entered = digits.length, message = if (it.message is UnlockMessage.WrongPin) null else it.message) }
        if (digits.length == s.pinLength) check()
    }

    fun backspace() {
        if (digits.isEmpty() || checking) return
        digits.setLength(digits.length - 1)
        state.update { it.copy(entered = digits.length) }
    }

    private fun check() {
        val pin = digits.toString()
        checking = true
        viewModelScope.launch {
            val result = lock.checkPin(pin)
            digits.setLength(0)
            checking = false
            when (result) {
                PinCheck.Correct -> open(markUnlocked = true)
                is PinCheck.Wrong -> state.update { it.copy(entered = 0, message = UnlockMessage.WrongPin(result.triesLeft), shakes = it.shakes + 1) }
                is PinCheck.Wait -> {
                    state.update { it.copy(entered = 0, shakes = it.shakes + 1) }
                    countDown(result.untilMillis)
                }
                PinCheck.NoPin -> state.update { it.copy(entered = 0, step = UnlockStep.CantCheck) }
            }
        }
    }

    /** Counts the wait down on screen; the PIN pad takes no digits until it ends. */
    private fun countDown(untilMillis: Long) {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            while (true) {
                val left = ((untilMillis - time.now().toInstant().toEpochMilli() + 999) / 1000).toInt()
                if (left <= 0) break
                state.update { it.copy(message = UnlockMessage.Wait(left)) }
                delay(1_000)
            }
            state.update { it.copy(message = null) }
        }
    }

    private fun prompt(kind: PromptKind): UnlockStep.Prompt = UnlockStep.Prompt(kind, ++attempts)

    private fun open(markUnlocked: Boolean) {
        val target = state.value.target ?: return
        if (markUnlocked) lock.unlocked(target)
        countdown?.cancel()
        digits.setLength(0)
        state.update { it.copy(step = UnlockStep.Open, entered = 0, message = null) }
    }
}
