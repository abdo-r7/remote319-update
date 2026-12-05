@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.sample
import com.noor.launcher.core.data.security.NoorPermission
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDeviceAuth
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeNoorPermissions
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.feature.privacy.AiData
import com.noor.launcher.feature.privacy.PrivacyPage
import com.noor.launcher.feature.privacy.PrivacyRoute
import com.noor.launcher.feature.privacy.PrivacyViewModel
import com.noor.launcher.feature.privacy.unlock.BiometricPrompter
import com.noor.launcher.feature.privacy.unlock.LocalBiometricPrompter
import com.noor.launcher.feature.privacy.unlock.LocalUnlockViewModels
import com.noor.launcher.feature.privacy.unlock.PromptKind
import com.noor.launcher.feature.privacy.unlock.PromptResult
import com.noor.launcher.feature.privacy.unlock.UnlockRoute
import com.noor.launcher.feature.privacy.unlock.UnlockViewModel
import com.noor.launcher.feature.privacy.unlock.UnlockViewModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * NOOR's privacy center and lock screen, from the real view models: the lock, the phone's screen
 * lock and fingerprint, and NOOR's permissions as a test sets them. Android's own fingerprint
 * prompt is the system's, so it isn't drawn here; the lock screen behind it is.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class PrivacyScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val time = FakeTimeSource()
    private val bank = sample.single { it.packageName == "sample.bank" }
    private val chat = sample.single { it.packageName == "sample.chat" }
    private val game = sample.single { it.packageName == "sample.game" }
    private val photos = sample.single { it.packageName == "sample.photos" }

    /** NOOR's PIN with the fingerprint first; the bank and the chat app locked. */
    private fun pinLock(fingerprint: Boolean = true) = FakeAppLock(
        LockSettings(method = LockMethod.NOOR_PIN, fingerprintWithPin = fingerprint, lockedApps = setOf(bank.packageName, chat.packageName)),
        pin = "135790",
    ).also { it.now = time.now().toInstant().toEpochMilli() }

    /** Nothing locked and nothing hidden yet, so the lock's own page doesn't ask first. */
    private fun noLock() = FakeAppLock(LockSettings()).also {
        it.hiddenApps = false
        it.now = time.now().toInstant().toEpochMilli()
    }

    private class ShotAiData(conversations: Int, key: Boolean) : AiData {
        override val conversations: Flow<Int> = flowOf(conversations)
        override val hasKey: Flow<Boolean> = flowOf(key)
        override suspend fun refresh() = Unit
        override suspend fun deleteConversations() = Unit
        override suspend fun removeKey() = Unit
    }

    /** Android's prompt stands in for itself: [answer] is how the owner ends it, or null while it is up. */
    private class ShotPrompter(private val answer: PromptResult?) : BiometricPrompter {
        override fun show(kind: PromptKind, title: String, subtitle: String?, usePinLabel: String, onResult: (PromptResult) -> Unit) {
            answer?.let(onResult)
        }
        override fun cancel() = Unit
    }

    private fun privacyViewModel(
        lock: FakeAppLock,
        device: FakeDeviceAuth,
        hidden: FakeHiddenAppsRepository = FakeHiddenAppsRepository(),
    ): PrivacyViewModel {
        val history = FakeSearchHistoryRepository()
        runBlocking { listOf("القبلة", "مواقيت الصلاة", "الحاسبة").forEach { history.record(it) } }
        return PrivacyViewModel(
            settings = FakeSettingsRepository(NoorSettings()),
            lock = lock,
            device = device,
            permissions = FakeNoorPermissions(
                allowed = setOf(NoorPermission.LOCATION, NoorPermission.NOTIFICATIONS, NoorPermission.EXACT_ALARMS, NoorPermission.FULL_SCREEN, NoorPermission.DEFAULT_HOME),
            ),
            apps = FakeAppsRepository(sample),
            hidden = hidden,
            usage = FakeUsageRepository(),
            searchHistory = history,
            ai = ShotAiData(conversations = 4, key = true),
            actions = FakeAppActions(),
            io = Dispatchers.Unconfined,
        )
    }

    private fun showPrivacy(
        page: PrivacyPage,
        lock: FakeAppLock = pinLock(),
        device: FakeDeviceAuth = FakeDeviceAuth(),
        hidden: FakeHiddenAppsRepository = hiddenTwo(),
        prompter: BiometricPrompter = ShotPrompter(null),
    ): Map<String, UnlockViewModel> {
        val vm = privacyViewModel(lock, device, hidden)
        // The lock screen's view models, one per page as in the app, on the same lock.
        val made = HashMap<String, UnlockViewModel>()
        val gates = UnlockViewModels { key -> made.getOrPut(key) { UnlockViewModel(lock, device, time) } }
        compose.setContent {
            Themed {
                CompositionLocalProvider(LocalUnlockViewModels provides gates, LocalBiometricPrompter provides prompter) {
                    PrivacyRoute(startPage = page, onFinish = {}, viewModel = vm)
                }
            }
        }
        compose.waitForIdle()
        return made
    }

    private fun hiddenTwo() = FakeHiddenAppsRepository().also { runBlocking { it.hide(game.key); it.hide(photos.key) } }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
        compose.assertAccessible(name)
    }

    /** The center: the promise, the lock and the hidden apps, then NOOR's permissions as they stand. */
    @Test
    fun privacy_center() {
        showPrivacy(PrivacyPage.Center)
        shot("privacy_center_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun privacy_center_english() {
        showPrivacy(PrivacyPage.Center)
        shot("privacy_center_en")
    }

    /** The lock's page, once opened: NOOR's PIN with the fingerprint first, and when it locks again. */
    @Test
    fun privacy_app_lock() {
        val lock = pinLock().also { it.unlocked(LockTarget.LockPage) }
        showPrivacy(PrivacyPage.AppLock, lock = lock)
        shot("privacy_app_lock_ar")
    }

    /** No screen lock and no NOOR PIN: NOOR says it has nothing to check with, and offers both. */
    @Test
    fun privacy_app_lock_needs_a_lock() {
        showPrivacy(PrivacyPage.AppLock, lock = noLock(), device = FakeDeviceAuth(screenLock = false), hidden = FakeHiddenAppsRepository())
        shot("privacy_app_lock_needs_ar")
    }

    /** The hidden apps ask first: NOOR's PIN pad, two digits in. */
    @Test
    fun privacy_hidden_locked() {
        val gates = showPrivacy(PrivacyPage.Hidden, lock = pinLock(fingerprint = false))
        val gate = checkNotNull(gates["gate:" + LockTarget.HiddenApps.sessionKey])
        "13".forEach { d -> compose.runOnIdle { gate.digit(d - '0') } }
        shot("privacy_hidden_locked_ar")
    }

    /** Unlocked: the hidden apps, to open or show again, and what hiding does and doesn't do. */
    @Test
    fun privacy_hidden_open() {
        val lock = pinLock().also { it.unlocked(LockTarget.HiddenApps) }
        showPrivacy(PrivacyPage.Hidden, lock = lock)
        shot("privacy_hidden_open_ar")
    }

    /** A new NOOR PIN: six digits by default, four on request, typed twice. */
    @Test
    fun privacy_pin_setup() {
        showPrivacy(PrivacyPage.PinSetup, lock = noLock(), hidden = FakeHiddenAppsRepository())
        shot("privacy_pin_setup_ar")
    }

    /** A locked app opened from NOOR: its icon and name, then NOOR's PIN pad. */
    @Test
    fun unlock_app_pin() {
        val lock = pinLock(fingerprint = false)
        val vm = UnlockViewModel(lock, FakeDeviceAuth(), time)
        showUnlock(vm, ShotPrompter(null))
        "13".forEach { d -> compose.runOnIdle { vm.digit(d - '0') } }
        shot("unlock_app_pin_ar")
    }

    /** The phone's own lock, after Android's prompt was closed: one tap shows it again. */
    @Test
    fun unlock_app_fingerprint() {
        val lock = FakeAppLock(LockSettings(lockedApps = setOf(bank.packageName))).also { it.now = time.now().toInstant().toEpochMilli() }
        val vm = UnlockViewModel(lock, FakeDeviceAuth(), time)
        showUnlock(vm, ShotPrompter(PromptResult.Canceled))
        shot("unlock_app_fingerprint_ar")
    }

    private fun showUnlock(vm: UnlockViewModel, prompter: BiometricPrompter) {
        compose.setContent {
            Themed {
                CompositionLocalProvider(LocalBiometricPrompter provides prompter) {
                    Box(Modifier.fillMaxSize().background(Noor.colors.background)) {
                        UnlockRoute(
                            target = LockTarget.App(bank.packageName),
                            title = bank.label,
                            promptTitle = bank.label,
                            header = { AppIcon(bank.key, 72.dp) },
                            onOpen = {},
                            onSetScreenLock = {},
                            onCancel = {},
                            onOpenAnyway = {},
                            viewModel = vm,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }
}
