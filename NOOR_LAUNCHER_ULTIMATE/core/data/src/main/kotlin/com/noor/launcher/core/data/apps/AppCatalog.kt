package com.noor.launcher.core.data.apps

import com.noor.launcher.core.model.AppCategory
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

    /** The same apps with the user's category choices (by package) in place of NOOR's own. */
    fun withCategoryOverrides(overrides: Map<String, AppCategory>): AppCatalog {
        if (overrides.isEmpty()) return this
        return copy(apps = apps.map { app -> overrides[app.packageName]?.let { app.copy(category = it) } ?: app })
    }

    companion object {
        val Loading = AppCatalog(emptyList(), isLoaded = false)
    }
}
