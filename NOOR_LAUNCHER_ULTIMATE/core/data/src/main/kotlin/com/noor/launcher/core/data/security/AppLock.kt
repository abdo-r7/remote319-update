package com.noor.launcher.core.data.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.DefaultDispatcher
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.datastore.LockDataSource
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** The outcome of checking a NOOR PIN. */
sealed interface PinCheck {
    data object Correct : PinCheck

    /** Wrong. [triesLeft] more wrong PINs and NOOR makes the user wait. */
    data class Wrong(val triesLeft: Int) : PinCheck

    /** Too many wrong PINs: none is checked before [untilMillis] (epoch millis). */
    data class Wait(val untilMillis: Long) : PinCheck

    /** No NOOR PIN is set. */
    data object NoPin : PinCheck
}

/** The phone's monotonic clock (milliseconds since boot), which the user can't set. */
fun interface ElapsedClock {
    fun millis(): Long
}

/**
 * NOOR's lock: which apps and pages ask first, what is unlocked right now, and the NOOR PIN.
 *
 * What it protects, and what it can't, is said in docs/FEATURES.md (section 9): it stands
 * between the owner's NOOR and the app, so an app opened from anywhere else (a notification,
 * recent apps, another app, Android's settings) opens without it.
 */
interface AppLock {
    /** Null until read from the phone. */
    val settings: StateFlow<LockSettings?>

    /** Whether [target] must be unlocked before it shows; null until the lock is read. */
    fun locked(target: LockTarget): Flow<Boolean?>

    /** The same, now. True while the lock is unread: whoever asks then waits for it. */
    fun isLocked(target: LockTarget): Boolean

    /** [target] was just unlocked; it stays open as [LockSettings.relock] says. */
    fun unlocked(target: LockTarget)

    /** Locks everything that is open again. */
    fun lockAll()

    suspend fun update(transform: (LockSettings) -> LockSettings)

    /** Sets the NOOR PIN (4 or 6 digits) in place of any other. */
    suspend fun setPin(pin: String)

    /** Removes the NOOR PIN; the lock goes back to the phone's own. */
    suspend fun removePin()

    suspend fun checkPin(pin: String): PinCheck
}

/**
 * The one [AppLock]. Unlocks live in memory only: a restart of NOOR, the screen turning off, or
 * (for NOOR's own pages) leaving NOOR for longer than the owner chose locks everything again.
 */
@Singleton
class NoorAppLock @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: LockDataSource,
    hidden: HiddenAppsRepository,
    private val hasher: PinHasher,
    private val time: TimeSource,
    private val elapsed: ElapsedClock,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:DefaultDispatcher private val cpu: CoroutineDispatcher,
) : AppLock {

    override val settings: StateFlow<LockSettings?> =
        store.record.map { it.settings }.stateIn(scope, SharingStarted.Eagerly, null)

    private val anyHidden: StateFlow<Boolean> =
        hidden.hidden.map { it.isNotEmpty() }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)

    /** Unlocked apps: session key → [ElapsedClock] time of the unlock. */
    private val apps = ConcurrentHashMap<String, Long>()

    /**
     * NOOR's own pages (its settings, the lock's page, the hidden apps) are open. One unlock opens
     * them all: the owner has just shown who they are, and asking again a page later only annoys.
     */
    @Volatile private var pagesOpen = false

    /** When NOOR last went to the background, or null while it is in front. */
    @Volatile private var leftAt: Long? = null

    /** Bumped on every unlock and lock, so [locked] flows ask again. */
    private val version = MutableStateFlow(0)
    private val pinMutex = Mutex()

    init {
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) = lockAll()
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch(Dispatchers.Main.immediate) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) = noorReturned()
                    override fun onStop(owner: LifecycleOwner) = noorLeft()
                },
            )
        }
    }

    override fun locked(target: LockTarget): Flow<Boolean?> =
        combine(settings, anyHidden, version) { s, _, _ -> if (s == null) null else isLocked(target) }.distinctUntilChanged()

    override fun isLocked(target: LockTarget): Boolean {
        val s = settings.value ?: return true
        if (!s.covers(target, anyHidden.value)) return false
        return when (target) {
            is LockTarget.App -> {
                val at = apps[target.sessionKey] ?: return true
                val window = s.relock.seconds ?: return false
                elapsed.millis() - at > if (window == 0L) PASS_MILLIS else window * 1000
            }
            else -> !pagesOpen
        }
    }

    override fun unlocked(target: LockTarget) {
        when (target) {
            is LockTarget.App -> apps[target.sessionKey] = elapsed.millis()
            else -> pagesOpen = true
        }
        version.value++
    }

    override fun lockAll() {
        apps.clear()
        pagesOpen = false
        version.value++
    }

    /** NOOR went to the background. Every-time unlocks of its pages end now. */
    internal fun noorLeft() {
        leftAt = elapsed.millis()
        if (settings.value?.relock?.seconds == 0L) {
            pagesOpen = false
            version.value++
        }
    }

    /** NOOR is back in front: its pages lock again if it was away longer than the owner chose. */
    internal fun noorReturned() {
        val away = leftAt?.let { elapsed.millis() - it } ?: return
        leftAt = null
        val window = settings.value?.relock?.seconds ?: return
        if (away > window * 1000) {
            pagesOpen = false
            version.value++
        }
    }

    override suspend fun update(transform: (LockSettings) -> LockSettings) {
        store.edit { record -> record.copy(settings = transform(record.settings).copy(pinLength = record.settings.pinLength)) }
    }

    override suspend fun setPin(pin: String) {
        val stored = withContext(cpu) { hasher.hash(pin) }
        pinMutex.withLock {
            store.edit { it.copy(pin = stored, failedAttempts = 0, lockedOutUntil = 0) }
        }
    }

    override suspend fun removePin() {
        pinMutex.withLock {
            store.edit { record ->
                val settings = if (record.settings.method == LockMethod.NOOR_PIN) record.settings.copy(method = LockMethod.PHONE) else record.settings
                record.copy(settings = settings, pin = null, failedAttempts = 0, lockedOutUntil = 0)
            }
        }
    }

    override suspend fun checkPin(pin: String): PinCheck = pinMutex.withLock {
        val record = store.record.first()
        val stored = record.pin ?: return@withLock PinCheck.NoPin
        val now = time.now().toInstant().toEpochMilli()
        if (record.lockedOutUntil > now) {
            // A clock set back must not stretch the wait past its longest step.
            return@withLock PinCheck.Wait(minOf(record.lockedOutUntil, now + WAITS.last()))
        }
        if (withContext(cpu) { hasher.matches(pin, stored) }) {
            if (record.failedAttempts != 0 || record.lockedOutUntil != 0L) {
                store.edit { it.copy(failedAttempts = 0, lockedOutUntil = 0) }
            }
            return@withLock PinCheck.Correct
        }
        val failed = record.failedAttempts + 1
        val wait = waitAfter(failed)
        store.edit { it.copy(failedAttempts = failed, lockedOutUntil = if (wait > 0) now + wait else 0) }
        if (wait > 0) PinCheck.Wait(now + wait) else PinCheck.Wrong(triesLeft = FREE_TRIES - failed)
    }

    companion object {
        /** After an every-time unlock, the app opens without asking again for this long. */
        const val PASS_MILLIS = 5_000L

        /** Wrong PINs in a row before NOOR makes the user wait. */
        const val FREE_TRIES = 5

        /** The waits after the 5th, 6th, 7th, 8th and every further wrong PIN in a row. */
        private val WAITS = listOf(30_000L, 60_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L)

        /** How long NOOR waits after [failed] wrong PINs in a row; 0 for no wait. */
        fun waitAfter(failed: Int): Long =
            if (failed < FREE_TRIES) 0 else WAITS[minOf(failed - FREE_TRIES, WAITS.lastIndex)]
    }
}
