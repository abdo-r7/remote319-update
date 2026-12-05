package com.noor.launcher.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.noor.launcher.core.model.LockRecord
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.StoredPin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The lock's own store, in `no_backup` (see [DataStoreModule]). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LockStore

/** NOOR's lock on disk: what is locked, how, and the NOOR PIN's hash. */
interface LockDataSource {
    val record: Flow<LockRecord>
    suspend fun edit(transform: (LockRecord) -> LockRecord): LockRecord
}

/**
 * [LockRecord] in a Preferences DataStore of its own, in the app's `no_backup` folder: Android
 * leaves that folder out of cloud backups and phone-to-phone transfers whatever the backup rules
 * say, so neither the PIN's hash nor the list of locked apps leaves the phone.
 */
@Singleton
class DataStoreLockDataSource @Inject constructor(
    @param:LockStore private val store: DataStore<Preferences>,
) : LockDataSource {

    override val record: Flow<LockRecord> = store.data.map { it.toRecord() }.distinctUntilChanged()

    override suspend fun edit(transform: (LockRecord) -> LockRecord): LockRecord {
        var result = LockRecord()
        store.edit { p ->
            result = transform(p.toRecord())
            p.write(result)
        }
        return result
    }

    private fun Preferences.toRecord(): LockRecord {
        val d = LockSettings()
        val salt = this[K.pinSalt]
        val hash = this[K.pinHash]
        val iterations = this[K.pinIterations] ?: 0
        val length = this[K.pinLength] ?: 0
        val pin = if (salt != null && hash != null && iterations > 0 && length in LockSettings.pinLengths) {
            StoredPin(salt, hash, iterations, length)
        } else {
            null
        }
        return LockRecord(
            settings = LockSettings(
                method = enumOr(this[K.method], d.method),
                fingerprintWithPin = this[K.fingerprintWithPin] ?: d.fingerprintWithPin,
                lockedApps = this[K.lockedApps] ?: d.lockedApps,
                relock = enumOr(this[K.relock], d.relock),
                lockHiddenApps = this[K.lockHidden] ?: d.lockHiddenApps,
                lockSettings = this[K.lockSettings] ?: d.lockSettings,
                pinLength = pin?.length ?: 0,
            ),
            pin = pin,
            failedAttempts = (this[K.failed] ?: 0).coerceAtLeast(0),
            lockedOutUntil = (this[K.lockedOutUntil] ?: 0L).coerceAtLeast(0L),
        )
    }

    private fun MutablePreferences.write(r: LockRecord) {
        with(r.settings) {
            this@write[K.method] = method.name
            this@write[K.fingerprintWithPin] = fingerprintWithPin
            this@write[K.lockedApps] = lockedApps
            this@write[K.relock] = relock.name
            this@write[K.lockHidden] = lockHiddenApps
            this@write[K.lockSettings] = lockSettings
        }
        val pin = r.pin
        if (pin == null) {
            remove(K.pinSalt); remove(K.pinHash); remove(K.pinIterations); remove(K.pinLength)
        } else {
            this[K.pinSalt] = pin.salt
            this[K.pinHash] = pin.hash
            this[K.pinIterations] = pin.iterations
            this[K.pinLength] = pin.length
        }
        this[K.failed] = r.failedAttempts
        this[K.lockedOutUntil] = r.lockedOutUntil
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private object K {
        val method = stringPreferencesKey("lock.method")
        val fingerprintWithPin = booleanPreferencesKey("lock.fingerprint_with_pin")
        val lockedApps = stringSetPreferencesKey("lock.apps")
        val relock = stringPreferencesKey("lock.relock")
        val lockHidden = booleanPreferencesKey("lock.hidden_apps")
        val lockSettings = booleanPreferencesKey("lock.settings")
        val pinSalt = stringPreferencesKey("pin.salt")
        val pinHash = stringPreferencesKey("pin.hash")
        val pinIterations = intPreferencesKey("pin.iterations")
        val pinLength = intPreferencesKey("pin.length")
        val failed = intPreferencesKey("pin.failed")
        val lockedOutUntil = longPreferencesKey("pin.locked_out_until")
    }
}
