@file:OptIn(ExperimentalCoroutinesApi::class)

package com.noor.launcher.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockRecord
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.RelockAfter
import com.noor.launcher.core.model.StoredPin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LockDataSourceTest {
    @get:Rule val tmp = TemporaryFolder()

    private val file: File by lazy { File(tmp.root, "lock/noor_lock.preferences_pb") }

    private fun TestScope.store() = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })

    @Test
    fun `a fresh phone has nothing locked and no PIN`() = runTest(UnconfinedTestDispatcher()) {
        val record = DataStoreLockDataSource(store()).record.first()
        assertThat(record).isEqualTo(LockRecord())
        assertThat(record.settings.hasPin).isFalse()
    }

    @Test
    fun `everything round-trips, and the PIN length follows the stored PIN`() = runTest(UnconfinedTestDispatcher()) {
        val source = DataStoreLockDataSource(store())
        val pin = StoredPin(salt = "c2FsdA==", hash = "aGFzaA==", iterations = 60_000, length = 6)
        val settings = LockSettings(
            method = LockMethod.NOOR_PIN,
            fingerprintWithPin = false,
            lockedApps = setOf("com.chat", "com.bank"),
            relock = RelockAfter.FIVE_MINUTES,
            lockHiddenApps = false,
            lockSettings = true,
        )
        source.edit { LockRecord(settings = settings, pin = pin, failedAttempts = 3, lockedOutUntil = 42L) }
        val read = source.record.first()
        assertThat(read.settings).isEqualTo(settings.copy(pinLength = 6))
        assertThat(read.pin).isEqualTo(pin)
        assertThat(read.failedAttempts).isEqualTo(3)
        assertThat(read.lockedOutUntil).isEqualTo(42L)

        source.edit { it.copy(pin = null) }
        val cleared = source.record.first()
        assertThat(cleared.pin).isNull()
        assertThat(cleared.settings.pinLength).isEqualTo(0)
        assertThat(cleared.settings.lockedApps).containsExactly("com.chat", "com.bank")
    }

    @Test
    fun `a half-written or odd PIN counts as none, and unknown names fall back`() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.edit {
            it[stringPreferencesKey("pin.salt")] = "c2FsdA=="
            it[stringPreferencesKey("pin.hash")] = "aGFzaA=="
            it[intPreferencesKey("pin.iterations")] = 60_000
            it[intPreferencesKey("pin.length")] = 5
            it[stringPreferencesKey("lock.method")] = "FACE"
            it[stringPreferencesKey("lock.relock")] = "NEVER"
        }
        val record = DataStoreLockDataSource(store).record.first()
        assertThat(record.pin).isNull()
        assertThat(record.settings.method).isEqualTo(LockMethod.PHONE)
        assertThat(record.settings.relock).isEqualTo(RelockAfter.SCREEN_OFF)
    }
}
