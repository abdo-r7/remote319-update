package com.noor.launcher.core.data.apps

import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp

/** Immutable snapshot of every launchable activity NOOR can see. */
data class AppCatalog(
    val apps: List<LauncherApp>,
    val isLoaded: Boolean,
) {
    private val byKey: Map<AppKey, LauncherApp> by lazy { apps.associateBy { it.key } }

    operator fun get(key: AppKey): LauncherApp? = byKey[key]

    /** First launchable activity of [packageName], preferring the main profile ([userSerial]). */
    fun firstOfPackage(packageName: String, userSerial: Long? = null): LauncherApp? =
        apps.firstOrNull { it.packageName == packageName && (userSerial == null || it.key.userSerial == userSerial) }
            ?: apps.firstOrNull { it.packageName == packageName }

    companion object {
        val Loading = AppCatalog(emptyList(), isLoaded = false)
    }
}
