package com.noor.launcher.core.model

/**
 * Stable identity of one launchable activity inside one user profile.
 *
 * [userSerial] is the `UserManager` serial number of the profile (main profile, work profile,
 * private space…). Serial numbers survive reboots, unlike `UserHandle` ids.
 */
data class AppKey(
    val packageName: String,
    val className: String,
    val userSerial: Long,
) {
    /** Persistent text form, e.g. `com.whatsapp/com.whatsapp.Main#0`. */
    fun flatten(): String = "$packageName/$className#$userSerial"

    companion object {
        fun unflatten(value: String?): AppKey? {
            if (value.isNullOrBlank()) return null
            val slash = value.indexOf('/')
            val hash = value.lastIndexOf('#')
            if (slash <= 0 || hash <= slash + 1) return null
            val serial = value.substring(hash + 1).toLongOrNull() ?: return null
            return AppKey(
                packageName = value.substring(0, slash),
                className = value.substring(slash + 1, hash),
                userSerial = serial,
            )
        }
    }
}
