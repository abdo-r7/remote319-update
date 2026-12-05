@file:OptIn(ExperimentalCoroutinesApi::class)

package com.noor.launcher.core.data

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.security.ElapsedClock
import com.noor.launcher.core.data.security.NoorAppLock
import com.noor.launcher.core.data.security.PinCheck
import com.noor.launcher.core.data.security.PinHasher
import com.noor.launcher.core.data.system.LauncherAppActions
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.datastore.LockDataSource
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockRecord
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.RelockAfter
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.TestPepper
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The lock on disk, in memory: the PIN length follows the stored PIN, as on disk. */
class InMemoryLockDataSource(initial: LockRecord = LockRecord()) : LockDataSource {
    val state = MutableStateFlow(initial)
    override val record: Flow<LockRecord> = state

    override suspend fun edit(transform: (LockRecord) -> LockRecord): LockRecord {
        val next = transform(state.value)
        state.value = next.copy(settings = next.settings.copy(pinLength = next.pin?.length ?: 0))
        return state.value
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppLockTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val store = InMemoryLockDataSource()
    private val hidden = FakeHiddenAppsRepository()
    private val time = FakeTimeSource()
    private var elapsed = 1_000_000L
    private val chat = LockTarget.App("com.chat")

    private fun TestScope.lock() = NoorAppLock(
        context = context,
        store = store,
        hidden = hidden,
        hasher = PinHasher(TestPepper(), iterations = 1_000),
        time = time,
        elapsed = ElapsedClock { elapsed },
        scope = backgroundScope,
        cpu = Dispatchers.Unconfined,
    )

    private fun advanceSeconds(seconds: Long) {
        elapsed += seconds * 1000
    }

    @Test
    fun `nothing asks while nothing is locked`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        assertThat(lock.isLocked(chat)).isFalse()
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()
        assertThat(lock.isLocked(LockTarget.LockPage)).isFalse()
        // The hidden list asks only when it has something to hide.
        assertThat(lock.isLocked(LockTarget.HiddenApps)).isFalse()
        hidden.hide(AppKey("com.secret", "Main", 0))
        assertThat(lock.isLocked(LockTarget.HiddenApps)).isTrue()
        // ...and then the lock's own page asks too, so the list can't be unlocked from there.
        assertThat(lock.isLocked(LockTarget.LockPage)).isTrue()
    }

    @Test
    fun `an unlocked app stays open for the minute the owner chose, then asks again`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { it.copy(lockedApps = setOf("com.chat"), relock = RelockAfter.ONE_MINUTE) }
        assertThat(lock.isLocked(chat)).isTrue()
        assertThat(lock.isLocked(LockTarget.App("com.other"))).isFalse()

        lock.unlocked(chat)
        assertThat(lock.isLocked(chat)).isFalse()
        advanceSeconds(59)
        assertThat(lock.isLocked(chat)).isFalse()
        advanceSeconds(2)
        assertThat(lock.isLocked(chat)).isTrue()
    }

    @Test
    fun `every time means one open per unlock`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { it.copy(lockedApps = setOf("com.chat"), relock = RelockAfter.EVERY_TIME) }
        lock.unlocked(chat)
        // The launch right after the unlock goes through...
        assertThat(lock.isLocked(chat)).isFalse()
        // ...the next open, later, asks again.
        advanceSeconds(6)
        assertThat(lock.isLocked(chat)).isTrue()
    }

    @Test
    fun `the screen turning off locks everything that was open`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { it.copy(lockedApps = setOf("com.chat"), lockSettings = true, relock = RelockAfter.SCREEN_OFF) }
        lock.unlocked(chat)
        lock.unlocked(LockTarget.Settings)
        advanceSeconds(3_600)
        assertThat(lock.isLocked(chat)).isFalse()
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()

        context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(lock.isLocked(chat)).isTrue()
        assertThat(lock.isLocked(LockTarget.Settings)).isTrue()
    }

    @Test
    fun `one unlock opens all of NOOR's pages, but no app`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        hidden.hide(AppKey("com.secret", "Main", 0))
        lock.update { it.copy(lockedApps = setOf("com.chat"), lockSettings = true) }
        lock.unlocked(LockTarget.HiddenApps)
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()
        assertThat(lock.isLocked(LockTarget.LockPage)).isFalse()
        assertThat(lock.isLocked(chat)).isTrue()
        // An app's unlock is that app's alone.
        lock.lockAll()
        lock.unlocked(chat)
        assertThat(lock.isLocked(LockTarget.Settings)).isTrue()
    }

    @Test
    fun `NOOR's pages stay open while NOOR is in front, and lock after it is away too long`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { it.copy(lockSettings = true, relock = RelockAfter.ONE_MINUTE) }
        lock.unlocked(LockTarget.Settings)
        // In front, time doesn't matter.
        advanceSeconds(600)
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()

        lock.noorLeft()
        advanceSeconds(30)
        lock.noorReturned()
        assertThat(lock.isLocked(LockTarget.Settings)).isFalse()

        lock.noorLeft()
        advanceSeconds(61)
        lock.noorReturned()
        assertThat(lock.isLocked(LockTarget.Settings)).isTrue()

        // Every time: leaving NOOR locks its pages at once.
        lock.update { it.copy(relock = RelockAfter.EVERY_TIME) }
        lock.unlocked(LockTarget.Settings)
        lock.noorLeft()
        assertThat(lock.isLocked(LockTarget.Settings)).isTrue()
    }

    @Test
    fun `the PIN is kept as a salted hash, never as the PIN`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.setPin("482913")
        val first = checkNotNull(store.state.value.pin)
        assertThat(first.hash).doesNotContain("482913")
        assertThat(first.length).isEqualTo(6)
        assertThat(lock.settings.first { it?.hasPin == true }?.pinLength).isEqualTo(6)

        // The same PIN again: a new salt, so a new hash.
        lock.setPin("482913")
        val second = checkNotNull(store.state.value.pin)
        assertThat(second.salt).isNotEqualTo(first.salt)
        assertThat(second.hash).isNotEqualTo(first.hash)

        assertThat(lock.checkPin("482913")).isEqualTo(PinCheck.Correct)
        assertThat(lock.checkPin("482914")).isEqualTo(PinCheck.Wrong(triesLeft = 4))
        // A four-digit guess at a six-digit PIN is simply wrong.
        assertThat(lock.checkPin("4829")).isEqualTo(PinCheck.Wrong(triesLeft = 3))
    }

    @Test
    fun `five wrong PINs in a row make the owner wait, and longer after each further one`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.setPin("2580")
        repeat(4) { lock.checkPin("0000") }
        val now = time.now().toInstant().toEpochMilli()
        assertThat(lock.checkPin("0000")).isEqualTo(PinCheck.Wait(now + 30_000))
        // While waiting, even the right PIN isn't checked.
        assertThat(lock.checkPin("2580")).isEqualTo(PinCheck.Wait(now + 30_000))

        time.set(time.now().plusSeconds(31))
        val later = time.now().toInstant().toEpochMilli()
        assertThat(lock.checkPin("1111")).isEqualTo(PinCheck.Wait(later + 60_000))

        time.set(time.now().plusSeconds(61))
        // The right PIN ends it and starts the count again.
        assertThat(lock.checkPin("2580")).isEqualTo(PinCheck.Correct)
        assertThat(store.state.value.failedAttempts).isEqualTo(0)
        assertThat(lock.checkPin("1111")).isEqualTo(PinCheck.Wrong(triesLeft = 4))
    }

    @Test
    fun `a clock set back can't stretch the wait`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.setPin("2580")
        repeat(5) { lock.checkPin("0000") }
        time.set(time.now().minusDays(2))
        val now = time.now().toInstant().toEpochMilli()
        val check = lock.checkPin("2580") as PinCheck.Wait
        assertThat(check.untilMillis - now).isAtMost(60 * 60_000L)
    }

    @Test
    fun `removing the PIN goes back to the phone's own lock, and a settings change can't fake a PIN`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.setPin("2580")
        lock.update { it.copy(method = LockMethod.NOOR_PIN, pinLength = 6) }
        assertThat(store.state.value.settings.pinLength).isEqualTo(4)

        lock.removePin()
        assertThat(store.state.value.pin).isNull()
        assertThat(store.state.value.settings.method).isEqualTo(LockMethod.PHONE)
        assertThat(lock.checkPin("2580")).isEqualTo(PinCheck.NoPin)
    }

    @Test
    fun `a locked app opened from NOOR shows the lock screen first, an unlocked one opens`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { LockSettings(lockedApps = setOf("com.chat")) }
        val chatApp = testApp("com.chat", "Chat")
        val actions = LauncherAppActions(
            context = context,
            apps = FakeAppsRepository(listOf(chatApp)),
            usage = FakeUsageRepository(),
            settings = FakeSettingsRepository(),
            lock = lock,
            scope = backgroundScope,
        )
        assertThat(actions.launch(chatApp.key)).isTrue()
        val started = shadowOf(context).nextStartedActivity
        assertThat(started.component?.className).isEqualTo(NoorScreens.UNLOCK_ACTIVITY)
        assertThat(started.getStringExtra(NoorScreens.EXTRA_UNLOCK_APP)).isEqualTo(chatApp.key.flatten())
        assertThat(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
    }

    @Test
    fun `something opened in a locked app from NOOR asks first too, and opens as it is once unlocked`() = runTest(UnconfinedTestDispatcher()) {
        val lock = lock()
        lock.update { LockSettings(lockedApps = setOf("com.chat")) }
        val actions = LauncherAppActions(
            context = context,
            apps = FakeAppsRepository(listOf(testApp("com.chat", "Chat"))),
            usage = FakeUsageRepository(),
            settings = FakeSettingsRepository(),
            lock = lock,
            scope = backgroundScope,
        )
        // A message to a contact, in the chat app: the lock screen, holding what to open.
        val message = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:0100")).setPackage("com.chat")
        assertThat(actions.open(message)).isTrue()
        val asked = shadowOf(context).nextStartedActivity
        assertThat(asked.component?.className).isEqualTo(NoorScreens.UNLOCK_ACTIVITY)
        assertThat(asked.getStringExtra(NoorScreens.EXTRA_UNLOCK_INTENT_PACKAGE)).isEqualTo("com.chat")
        val held = androidx.core.content.IntentCompat.getParcelableExtra(asked, NoorScreens.EXTRA_UNLOCK_INTENT, Intent::class.java)
        assertThat(held?.action).isEqualTo(Intent.ACTION_SENDTO)
        assertThat(held?.data.toString()).isEqualTo("smsto:0100")

        // Unlocked, the same message opens in the app itself.
        lock.unlocked(chat)
        assertThat(actions.open(message)).isTrue()
        val opened = shadowOf(context).nextStartedActivity
        assertThat(opened.`package`).isEqualTo("com.chat")
        assertThat(opened.action).isEqualTo(Intent.ACTION_SENDTO)

        // An app nothing locks opens straight away.
        assertThat(actions.open(Intent(Intent.ACTION_VIEW).setPackage("com.reader"))).isTrue()
        assertThat(shadowOf(context).nextStartedActivity.`package`).isEqualTo("com.reader")
    }
}
