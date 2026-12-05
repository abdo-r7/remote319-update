package com.noor.launcher.core.data.controls

import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.LauncherApp

/** The apps at the foot of the Control Center. */
object QuickApps {
    /**
     * The user's picks that are still installed, in their order; with no choice made ([chosen]
     * null), NOOR's choice from [defaultPackages], in the personal profile. Hidden apps never show.
     * At most [ControlCenterSettings.MAX_QUICK_APPS].
     */
    fun resolve(chosen: List<AppKey>?, defaultPackages: List<String>, catalog: AppCatalog, hidden: Set<AppKey>): List<LauncherApp> {
        val apps = chosen?.mapNotNull { catalog[it] }
            ?: defaultPackages.mapNotNull { pkg -> catalog.apps.firstOrNull { it.packageName == pkg && !it.isWorkProfile } }
        return apps.filterNot { it.key in hidden }.distinctBy { it.key }.take(ControlCenterSettings.MAX_QUICK_APPS)
    }

    /**
     * The user's list after tapping [app] in the picker: removed if it is in, added at the end if
     * there is room. Starts from what the panel shows ([shown]), NOOR's choice included, so the
     * first tap changes only that one app.
     */
    fun toggle(shown: List<AppKey>, app: AppKey): List<AppKey> = when {
        app in shown -> shown - app
        shown.size < ControlCenterSettings.MAX_QUICK_APPS -> shown + app
        else -> shown
    }
}
