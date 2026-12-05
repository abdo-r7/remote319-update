package com.noor.launcher.feature.privacy

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.security.Biometrics
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeDeviceAuth
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.feature.privacy.unlock.PromptKind
import com.noor.launcher.feature.privacy.unlock.PromptResult
import com.noor.launcher.feature.privacy.unlock.UnlockMessage
import com.noor.launcher.feature.privacy.unlock.UnlockStep
import com.noor.launcher.feature.privacy.unlock.UnlockViewModel
import org.junit.Rule
import org.junit.Test

class UnlockViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val chat = LockTarget.App("com.chat")
    private val time = FakeTimeSource()
    private val pinLock = LockSettings(method = LockMethod.NOOR_PIN, fingerprintWithPin = false, lockedApps = setOf("com.chat"))

    private fun viewModel(lock: FakeAppLock, device: FakeDeviceAuth = FakeDeviceAuth()) =
        UnlockViewModel(lock, device, time).also { lock.now = time.now().toInstant().toEpochMilli() }

    private fun UnlockViewModel.type(pin: String) = pin.forEach { digit(it - '0') }

    @Test
    fun `the right PIN opens the app and unlocks it`() {
        val lock = FakeAppLock(pinLock, pin = "135790")
        val vm = viewModel(lock)
        vm.start(chat)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
        assertThat(vm.uiState.value.pinLength).isEqualTo(6)

        vm.type("13579")
        assertThat(vm.uiState.value.entered).isEqualTo(5)
        vm.digit(0)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
        assertThat(lock.unlocked).contains(chat.sessionKey)
    }

    @Test
    fun `wrong PINs shake, count down the tries, then make the owner wait`() {
        val lock = FakeAppLock(pinLock, pin = "135790")
        val vm = viewModel(lock)
        vm.start(chat)

        vm.type("000000")
        val wrong = vm.uiState.value
        assertThat(wrong.step).isEqualTo(UnlockStep.Pin)
        assertThat(wrong.message).isEqualTo(UnlockMessage.WrongPin(triesLeft = 4))
        assertThat(wrong.shakes).isEqualTo(1)
        assertThat(wrong.entered).isEqualTo(0)

        repeat(4) { vm.type("000000") }
        val waiting = vm.uiState.value
        assertThat(waiting.message).isEqualTo(UnlockMessage.Wait(seconds = 30))
        assertThat(waiting.waiting).isTrue()
        // No digit counts while NOOR makes the owner wait, not even the right PIN.
        vm.type("135790")
        assertThat(vm.uiState.value.entered).isEqualTo(0)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
        assertThat(lock.unlocked).isEmpty()
    }

    @Test
    fun `backspace takes a digit back`() {
        val vm = viewModel(FakeAppLock(pinLock, pin = "135790"))
        vm.start(chat)
        vm.type("135")
        vm.backspace()
        assertThat(vm.uiState.value.entered).isEqualTo(2)
    }

    @Test
    fun `a fingerprint comes first when the owner wants it, with the PIN as the other way`() {
        val lock = FakeAppLock(pinLock.copy(fingerprintWithPin = true), pin = "135790")
        val vm = viewModel(lock)
        vm.start(chat)
        val prompt = vm.uiState.value.step as UnlockStep.Prompt
        assertThat(prompt.kind).isEqualTo(PromptKind.FINGERPRINT)
        assertThat(vm.uiState.value.fingerprint).isTrue()

        vm.onPrompt(PromptResult.UsePin)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
        // The fingerprint key on the PIN pad shows the prompt again...
        vm.retryPrompt()
        assertThat((vm.uiState.value.step as UnlockStep.Prompt).attempt).isGreaterThan(prompt.attempt)
        // ...and a finger that matches opens the app.
        vm.onPrompt(PromptResult.Succeeded)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
        assertThat(lock.unlocked).contains(chat.sessionKey)
    }

    @Test
    fun `with no finger enrolled the PIN pad shows at once, without a fingerprint key`() {
        val lock = FakeAppLock(pinLock.copy(fingerprintWithPin = true), pin = "135790")
        val vm = viewModel(lock, FakeDeviceAuth(screenLock = true, biometrics = Biometrics.NOT_ENROLLED))
        vm.start(chat)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
        assertThat(vm.uiState.value.fingerprint).isFalse()
    }

    @Test
    fun `a resting fingerprint sensor leaves the PIN, and says why`() {
        val lock = FakeAppLock(pinLock.copy(fingerprintWithPin = true), pin = "135790")
        val vm = viewModel(lock)
        vm.start(chat)
        vm.onPrompt(PromptResult.LockedOut)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
        assertThat(vm.uiState.value.message).isEqualTo(UnlockMessage.FingerprintLockedOut)
        assertThat(vm.uiState.value.fingerprint).isFalse()
    }

    @Test
    fun `the phone's own lock opens through Android's prompt, and a cancel waits for the owner`() {
        val lock = FakeAppLock(LockSettings(lockedApps = setOf("com.chat")))
        val vm = viewModel(lock)
        vm.start(chat)
        assertThat((vm.uiState.value.step as UnlockStep.Prompt).kind).isEqualTo(PromptKind.PHONE)

        vm.onPrompt(PromptResult.Canceled)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Idle)
        assertThat(lock.unlocked).isEmpty()

        vm.retryPrompt()
        assertThat((vm.uiState.value.step as UnlockStep.Prompt).kind).isEqualTo(PromptKind.PHONE)
        vm.onPrompt(PromptResult.Succeeded)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
    }

    @Test
    fun `without a screen lock the phone's way can't check anyone, and says so`() {
        val vm = viewModel(FakeAppLock(LockSettings(lockedApps = setOf("com.chat"))), FakeDeviceAuth(screenLock = false))
        vm.start(chat)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.CantCheck)
    }

    @Test
    fun `a screen lock removed while NOOR relied on it is said, not ignored`() {
        val vm = viewModel(FakeAppLock(LockSettings(lockedApps = setOf("com.chat"))))
        vm.start(chat)
        vm.onPrompt(PromptResult.NoScreenLock)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.CantCheck)
    }

    @Test
    fun `a forgotten PIN gives way to the phone's own lock`() {
        val lock = FakeAppLock(pinLock, pin = "135790")
        val vm = viewModel(lock)
        vm.start(chat)
        assertThat(vm.uiState.value.canUsePhoneLock).isTrue()
        vm.usePhoneLock()
        assertThat((vm.uiState.value.step as UnlockStep.Prompt).kind).isEqualTo(PromptKind.PHONE)
        vm.onPrompt(PromptResult.Succeeded)
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
    }

    @Test
    fun `without a screen lock there is no phone lock to fall back on`() {
        val vm = viewModel(FakeAppLock(pinLock, pin = "135790"), FakeDeviceAuth(screenLock = false))
        vm.start(chat)
        assertThat(vm.uiState.value.canUsePhoneLock).isFalse()
        vm.usePhoneLock()
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Pin)
    }

    @Test
    fun `an app that isn't locked opens at once, without counting as unlocked`() {
        val lock = FakeAppLock(pinLock, pin = "135790")
        val vm = viewModel(lock)
        vm.start(LockTarget.App("com.other"))
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
        assertThat(lock.unlocked).isEmpty()
    }

    @Test
    fun `starting again for the same app keeps the digits typed so far`() {
        val vm = viewModel(FakeAppLock(pinLock, pin = "135790"))
        vm.start(chat)
        vm.type("13")
        vm.start(chat)
        assertThat(vm.uiState.value.entered).isEqualTo(2)
    }

    @Test
    fun `a 4-digit PIN gets 4 dots`() {
        val lock = FakeAppLock(pinLock, pin = "2580")
        val vm = viewModel(lock)
        vm.start(chat)
        assertThat(vm.uiState.value.pinLength).isEqualTo(4)
        vm.type("2580")
        assertThat(vm.uiState.value.step).isEqualTo(UnlockStep.Open)
    }
}
