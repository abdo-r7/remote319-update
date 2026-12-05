package com.noor.launcher.core.model

/** How NOOR checks that it is the owner before it opens something locked (Phase 9). */
enum class LockMethod {
    /** Android's own prompt: a fingerprint, or the phone's PIN, pattern or password. */
    PHONE,

    /**
     * A PIN for NOOR only, different from the phone's, for a phone others know the code of. A
     * fingerprint opens too when [LockSettings.fingerprintWithPin] is on.
     */
    NOOR_PIN,
}

/**
 * How long a locked app stays open from NOOR once unlocked, and how long NOOR's own locked pages
 * stay open after the user leaves NOOR. The screen turning off locks everything again.
 */
enum class RelockAfter(val seconds: Long?) {
    /** Every open asks; the app just unlocked opens without asking again for a few seconds. */
    EVERY_TIME(0),
    ONE_MINUTE(60),
    FIVE_MINUTES(300),

    /** Until the screen turns off. */
    SCREEN_OFF(null),
}

/**
 * NOOR's lock. Stored on this phone only, never in a backup or a phone-to-phone transfer: a
 * restored phone starts with nothing locked, and the owner sets the lock again.
 */
data class LockSettings(
    val method: LockMethod = LockMethod.PHONE,
    /** With [LockMethod.NOOR_PIN]: a fingerprint opens too. */
    val fingerprintWithPin: Boolean = true,
    /** Packages that ask first when opened from NOOR (every launcher entry of the package). */
    val lockedApps: Set<String> = emptySet(),
    val relock: RelockAfter = RelockAfter.SCREEN_OFF,
    /** The list of hidden apps asks first. */
    val lockHiddenApps: Boolean = true,
    /** NOOR's settings, and NOOR AI's, ask first. */
    val lockSettings: Boolean = false,
    /** Digits of the NOOR PIN; 0 when there is none. */
    val pinLength: Int = 0,
) {
    val hasPin: Boolean get() = pinLength > 0

    /**
     * Whether [target] is behind the lock at all (whatever is unlocked right now). [hiddenApps]
     * says whether any app is hidden: an empty hidden list has nothing to protect.
     */
    fun covers(target: LockTarget, hiddenApps: Boolean = true): Boolean = when (target) {
        is LockTarget.App -> target.packageName in lockedApps
        LockTarget.HiddenApps -> lockHiddenApps && hiddenApps
        LockTarget.Settings -> lockSettings
        // The lock's own page asks first whenever it protects anything, so it can't be undone by
        // whoever holds the phone.
        LockTarget.LockPage -> lockedApps.isNotEmpty() || lockSettings || (lockHiddenApps && hiddenApps)
    }

    companion object {
        /** Lengths a NOOR PIN may have, as on iOS: six digits, or four. */
        val pinLengths: List<Int> = listOf(6, 4)
    }
}

/** Something NOOR can lock. [sessionKey] names its unlock while it lasts. */
sealed interface LockTarget {
    val sessionKey: String

    /** An app (every launcher entry and shortcut of its package) opened from NOOR. */
    data class App(val packageName: String) : LockTarget {
        override val sessionKey: String get() = "app:$packageName"
    }

    /** The list of apps hidden from NOOR's surfaces. */
    data object HiddenApps : LockTarget {
        override val sessionKey: String get() = "noor:hidden"
    }

    /** NOOR's settings, and NOOR AI's. */
    data object Settings : LockTarget {
        override val sessionKey: String get() = "noor:settings"
    }

    /** The lock's own page: what is locked, how, and the NOOR PIN. */
    data object LockPage : LockTarget {
        override val sessionKey: String get() = "noor:lock"
    }
}

/** A NOOR PIN as stored: never the PIN, only a salted, slow hash of it (Base64). */
data class StoredPin(val salt: String, val hash: String, val iterations: Int, val length: Int)

/** Everything the lock keeps on the phone. */
data class LockRecord(
    val settings: LockSettings = LockSettings(),
    val pin: StoredPin? = null,
    /** Wrong NOOR PINs in a row. */
    val failedAttempts: Int = 0,
    /** Epoch millis until which no NOOR PIN is checked; 0 when none. */
    val lockedOutUntil: Long = 0,
)
