package com.noor.launcher.core.testing

import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.security.Biometrics
import com.noor.launcher.core.data.security.DeviceAuth
import com.noor.launcher.core.data.security.DeviceAuthState
import com.noor.launcher.core.data.security.NoorAppLock
import com.noor.launcher.core.data.security.NoorPermission
import com.noor.launcher.core.data.security.NoorPermissions
import com.noor.launcher.core.data.security.PermissionStatus
import com.noor.launcher.core.data.security.Pepper
import com.noor.launcher.core.data.security.PinCheck
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The phone's own locks, as a test sets them. */
class FakeDeviceAuth(
    var screenLock: Boolean = true,
    var biometrics: Biometrics = Biometrics.READY,
) : DeviceAuth {
    override fun state(): DeviceAuthState = DeviceAuthState(screenLock, biometrics)
}

/** A pepper without the Keystore: the hash still differs from plain PBKDF2. */
class TestPepper : Pepper {
    override fun apply(input: ByteArray): ByteArray = input.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
}

/**
 * [AppLock] in memory, with the real rules for what a target covers. The PIN is kept in plain text:
 * it never leaves the test. [hiddenApps] stands for whether any app is hidden.
 */
class FakeAppLock(
    initial: LockSettings? = LockSettings(),
    private var pin: String? = null,
    var hiddenApps: Boolean = true,
) : AppLock {
    private val state = MutableStateFlow(initial?.copy(pinLength = pin?.length ?: 0))
    private val unlockedTargets = MutableStateFlow<Set<String>>(emptySet())
    private var failed = 0
    var waitUntil: Long = 0
    var now: Long = 0

    override val settings: StateFlow<LockSettings?> = state.asStateFlow()
    val current: LockSettings get() = checkNotNull(state.value)
    val unlocked: Set<String> get() = unlockedTargets.value

    override fun locked(target: LockTarget): Flow<Boolean?> =
        combine(state, unlockedTargets) { s, _ -> if (s == null) null else isLocked(target) }.distinctUntilChanged()

    override fun isLocked(target: LockTarget): Boolean {
        val s = state.value ?: return true
        if (!s.covers(target, hiddenApps)) return false
        val open = unlockedTargets.value
        // As in NoorAppLock: one unlock opens all of NOOR's own pages; apps unlock one by one.
        return if (target is LockTarget.App) target.sessionKey !in open else open.none { it in PAGES }
    }

    override fun unlocked(target: LockTarget) {
        unlockedTargets.value = unlockedTargets.value + target.sessionKey
    }

    override fun lockAll() {
        unlockedTargets.value = emptySet()
    }

    override suspend fun update(transform: (LockSettings) -> LockSettings) {
        val s = state.value ?: LockSettings()
        state.value = transform(s).copy(pinLength = s.pinLength)
    }

    override suspend fun setPin(pin: String) {
        this.pin = pin
        failed = 0
        state.value = (state.value ?: LockSettings()).copy(pinLength = pin.length)
    }

    override suspend fun removePin() {
        pin = null
        val s = state.value ?: LockSettings()
        state.value = s.copy(pinLength = 0, method = if (s.method == LockMethod.NOOR_PIN) LockMethod.PHONE else s.method)
    }

    override suspend fun checkPin(pin: String): PinCheck {
        val stored = this.pin ?: return PinCheck.NoPin
        if (waitUntil > now) return PinCheck.Wait(waitUntil)
        if (pin == stored) {
            failed = 0
            return PinCheck.Correct
        }
        failed++
        val wait = NoorAppLock.waitAfter(failed)
        if (wait > 0) {
            waitUntil = now + wait
            return PinCheck.Wait(waitUntil)
        }
        return PinCheck.Wrong(NoorAppLock.FREE_TRIES - failed)
    }

    /** Lets a test end the lock-out wait. */
    fun endWait() {
        waitUntil = 0
    }
}

/** NOOR's permissions as a test sets them; [opened] records the pages asked for. */
class FakeNoorPermissions(var allowed: Set<NoorPermission> = emptySet()) : NoorPermissions {
    val opened = mutableListOf<NoorPermission>()
    override fun read(): List<PermissionStatus> = NoorPermission.entries.map { PermissionStatus(it, it in allowed) }
    override fun pages(permission: NoorPermission): List<android.content.Intent> {
        opened += permission
        return listOf(android.content.Intent("noor.test.PAGE_${permission.name}"))
    }
}

private val PAGES = setOf(LockTarget.HiddenApps.sessionKey, LockTarget.Settings.sessionKey, LockTarget.LockPage.sessionKey)

/** Android's record of NOOR's starts, as a test sets it; [reads] counts how often it was asked. */
class FakeStartupHistory(
    var current: com.noor.launcher.core.data.performance.StartupSummary = com.noor.launcher.core.data.performance.StartupSummary(supported = true),
) : com.noor.launcher.core.data.performance.StartupHistory {
    var reads = 0
        private set

    override fun summary(): com.noor.launcher.core.data.performance.StartupSummary {
        reads++
        return current
    }
}
