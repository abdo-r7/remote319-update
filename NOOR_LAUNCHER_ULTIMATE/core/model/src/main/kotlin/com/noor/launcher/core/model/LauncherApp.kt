package com.noor.launcher.core.model

/** A launchable activity as shown by NOOR (app library, search, home, dock). */
data class LauncherApp(
    val key: AppKey,
    val label: String,
    /** Label normalised for matching (diacritics removed, letter forms unified, lower case). */
    val searchKey: String,
    val category: AppCategory,
    val isWorkProfile: Boolean,
    val isSystemApp: Boolean,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    /** Suspended by the system or a device policy; launching shows a system dialog instead. */
    val isSuspended: Boolean = false,
    /** NOOR's own category for the app. [category] differs only when the user chose another one. */
    val automaticCategory: AppCategory = category,
) {
    val packageName: String get() = key.packageName
}
