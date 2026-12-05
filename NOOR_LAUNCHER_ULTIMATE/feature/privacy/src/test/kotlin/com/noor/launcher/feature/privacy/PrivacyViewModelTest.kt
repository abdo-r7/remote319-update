package com.noor.launcher.feature.privacy

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.security.NoorPermission
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.model.RelockAfter
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDeviceAuth
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeNoorPermissions
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

/** NOOR AI's data as a test sets it. */
class FakeAiData(conversations: Int = 0, key: Boolean = false) : AiData {
    private val count = MutableStateFlow(conversations)
    private val stored = MutableStateFlow(key)
    override val conversations: Flow<Int> = count
    override val hasKey: Flow<Boolean> = stored
    override suspend fun refresh() = Unit
    override suspend fun deleteConversations() {
        count.value = 0
    }
    override suspend fun removeKey() {
        stored.value = false
    }
}

class PrivacyViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val chat = testApp("com.chat", "محادثة")
    private val bank = testApp("com.bank", "البنك")
    private val quran = testApp("com.quran", "القرآن")
    private val noor = testApp("com.noor.launcher.debug", "نور")

    private val settings = FakeSettingsRepository()
    private val apps = FakeAppsRepository(listOf(chat, bank, quran, noor))
    private val hidden = FakeHiddenAppsRepository()
    private val usage = FakeUsageRepository()
    private val history = FakeSearchHistoryRepository()
    private val permissions = FakeNoorPermissions(allowed = setOf(NoorPermission.NOTIFICATIONS))
    private val device = FakeDeviceAuth()
    private val actions = FakeAppActions()
    private val ai = FakeAiData(conversations = 3, key = true)

    private fun viewModel(lock: FakeAppLock = FakeAppLock()) = PrivacyViewModel(
        settings = settings,
        lock = lock,
        device = device,
        permissions = permissions,
        apps = apps,
        hidden = hidden,
        usage = usage,
        searchHistory = history,
        ai = ai,
        actions = actions,
        io = Dispatchers.Unconfined,
    )

    @Test
    fun `the center shows what is on the phone, read from it`() = runTest {
        hidden.hide(quran.key)
        history.record("قبلة")
        history.record("مواقيت")
        val vm = viewModel(FakeAppLock(LockSettings(lockedApps = setOf("com.bank"))))
        vm.uiState.test {
            val state = awaitUntil { it.loaded && it.lockableApps.isNotEmpty() && it.searches == 2 }
            assertThat(state.hiddenApps).containsExactly(quran)
            // NOOR itself and the hidden apps aren't offered; a locked app comes first.
            assertThat(state.lockableApps).containsExactly(bank, chat).inOrder()
            assertThat(state.lockedCount).isEqualTo(1)
            assertThat(state.conversations).isEqualTo(3)
            assertThat(state.aiKey).isTrue()
            assertThat(state.permissions.single { it.permission == NoorPermission.NOTIFICATIONS }.allowed).isTrue()
            assertThat(state.permissions.single { it.permission == NoorPermission.LOCATION }.allowed).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a permission changed in Android's settings shows on return`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.loaded }
            permissions.allowed = setOf(NoorPermission.LOCATION)
            vm.refresh()
            val state = awaitUntil { s -> s.permissions.any { it.permission == NoorPermission.LOCATION && it.allowed } }
            assertThat(state.permissions.single { it.permission == NoorPermission.NOTIFICATIONS }.allowed).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
        vm.pages(NoorPermission.MICROPHONE)
        assertThat(permissions.opened).containsExactly(NoorPermission.MICROPHONE)
    }

    @Test
    fun `an app locked from the open page keeps the page open under the owner's finger`() = runTest {
        val lock = FakeAppLock()
        val vm = viewModel(lock)
        vm.uiState.test {
            awaitUntil { it.loaded }
            vm.setLocked(chat, true)
            assertThat(awaitUntil { it.lockedCount == 1 }.lock.lockedApps).containsExactly("com.chat")
            assertThat(lock.isLocked(LockTarget.LockPage)).isFalse()
            assertThat(lock.isLocked(LockTarget.App("com.chat"))).isTrue()
            vm.setLocked(chat, false)
            assertThat(awaitUntil { it.lockedCount == 0 }.lock.lockedApps).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `nothing is locked while the lock has nothing to check with`() = runTest {
        device.screenLock = false
        val lock = FakeAppLock()
        val vm = viewModel(lock)
        vm.uiState.test {
            assertThat(awaitUntil { it.loaded }.canCheck).isFalse()
            vm.setLocked(chat, true)
            vm.setLockSettings(true)
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(lock.current.lockedApps).isEmpty()
        assertThat(lock.current.lockSettings).isFalse()
    }

    @Test
    fun `the phone's way needs a screen lock, and says so`() = runTest {
        device.screenLock = false
        val lock = FakeAppLock(LockSettings(method = LockMethod.NOOR_PIN), pin = "135790")
        val vm = viewModel(lock)
        vm.privacyEvents.test {
            vm.uiState.first { it.loaded }
            vm.setMethod(LockMethod.PHONE)
            assertThat(awaitItem()).isEqualTo(PrivacyEvent.NEEDS_SCREEN_LOCK)
        }
        assertThat(lock.current.method).isEqualTo(LockMethod.NOOR_PIN)
    }

    @Test
    fun `NOOR's way needs a PIN first`() = runTest {
        val lock = FakeAppLock()
        val vm = viewModel(lock)
        vm.uiState.test {
            awaitUntil { it.loaded }
            vm.setMethod(LockMethod.NOOR_PIN)
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(lock.current.method).isEqualTo(LockMethod.PHONE)
    }

    @Test
    fun `an easy PIN is refused, a good one becomes the way to unlock`() = runTest {
        val lock = FakeAppLock()
        val vm = viewModel(lock)
        listOf("111111", "123456", "987654", "0000", "1234", "12345", "12a456", "1234567").forEach { pin ->
            assertWithPin(pin).that(vm.savePin(pin)).isFalse()
        }
        vm.privacyEvents.test {
            assertThat(vm.savePin("135790")).isTrue()
            assertThat(awaitItem()).isEqualTo(PrivacyEvent.PIN_SAVED)
        }
        assertThat(lock.current.method).isEqualTo(LockMethod.NOOR_PIN)
        assertThat(lock.current.pinLength).isEqualTo(6)
        assertThat(lock.checkPin("135790")).isEqualTo(com.noor.launcher.core.data.security.PinCheck.Correct)
        // Whoever just set it stays in: NOOR's pages don't lock under them.
        assertThat(lock.unlocked).contains(LockTarget.LockPage.sessionKey)
    }

    private fun assertWithPin(pin: String) = com.google.common.truth.Truth.assertWithMessage(pin)

    @Test
    fun `removing the PIN gives the lock back to the phone`() = runTest {
        val lock = FakeAppLock(LockSettings(method = LockMethod.NOOR_PIN), pin = "135790")
        val vm = viewModel(lock)
        vm.privacyEvents.test {
            vm.removePin()
            assertThat(awaitItem()).isEqualTo(PrivacyEvent.PIN_REMOVED)
        }
        assertThat(lock.current.method).isEqualTo(LockMethod.PHONE)
        assertThat(lock.current.hasPin).isFalse()
    }

    @Test
    fun `the lock's other choices are kept`() = runTest {
        val lock = FakeAppLock()
        val vm = viewModel(lock)
        vm.uiState.test {
            awaitUntil { it.loaded }
            vm.setRelock(RelockAfter.ONE_MINUTE)
            vm.setFingerprintWithPin(false)
            vm.setLockHidden(false)
            vm.setLockSettings(true)
            val state = awaitUntil { it.lock.lockSettings }
            assertThat(state.lock.relock).isEqualTo(RelockAfter.ONE_MINUTE)
            assertThat(state.lock.fingerprintWithPin).isFalse()
            assertThat(state.lock.lockHiddenApps).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
        // Turned on from inside the settings: they stay open for the owner.
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()
    }

    @Test
    fun `histories are cleared and kept no more when switched off`() = runTest {
        usage.recordLaunch(chat.key)
        history.record("قرآن")
        val vm = viewModel()
        vm.privacyEvents.test {
            vm.clearUsage()
            assertThat(awaitItem()).isEqualTo(PrivacyEvent.CLEARED)
            vm.clearSearchHistory()
            assertThat(awaitItem()).isEqualTo(PrivacyEvent.CLEARED)
        }
        assertThat(usage.recentApps(5).first()).isEmpty()
        assertThat(history.recent(5).first()).isEmpty()

        vm.setUsage(false)
        vm.setSearchHistory(false)
        assertThat(settings.current.privacy).isEqualTo(PrivacySettings(recordUsageForSuggestions = false, keepSearchHistory = false))
        assertThat(settings.current).isNotEqualTo(NoorSettings())
    }

    @Test
    fun `NOOR AI's conversations and key are deleted on request`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.conversations == 3 && it.aiKey }
            vm.deleteConversations()
            vm.removeKey()
            val state = awaitUntil { it.conversations == 0 && !it.aiKey }
            assertThat(state.conversations).isEqualTo(0)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a hidden app opens from its page, and can be shown again`() = runTest {
        hidden.hide(quran.key)
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.hiddenApps.isNotEmpty() }
            vm.open(quran, bounds = null)
            assertThat(actions.launched).containsExactly(quran.key)
            vm.unhide(quran)
            assertThat(awaitUntil { it.hiddenApps.isEmpty() }.lockableApps).contains(quran)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `easy PINs are the ones anyone tries first`() {
        listOf("000000", "1111", "123456", "456789", "6543", "987654").forEach { assertWithPin(it).that(PrivacyViewModel.isWeak(it)).isTrue() }
        // 9 to 0 is not a run: digits don't wrap around.
        listOf("135790", "2580", "908172", "112233", "890123", "098765").forEach { assertWithPin(it).that(PrivacyViewModel.isWeak(it)).isFalse() }
    }
}
