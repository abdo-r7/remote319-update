package com.noor.launcher.core.model

/** A shortcut an app offers on its icon, such as "New chat" or "Scan a code". */
data class AppShortcut(
    val packageName: String,
    val id: String,
    val userSerial: Long,
    /** The launcher activity it belongs to; `null` when the app didn't say. */
    val activity: String?,
    val shortLabel: String,
    val longLabel: String?,
) {
    /** The app it belongs to, when the activity is known. */
    val appKey: AppKey? get() = activity?.let { AppKey(packageName, it, userSerial) }

    /** Unique across apps and profiles. */
    val key: String get() = "$packageName/$userSerial/$id"

    /** The long label when it fits a menu row, otherwise the short one. */
    val menuLabel: String get() = longLabel?.takeIf { it.isNotBlank() && it.length <= MENU_LABEL_MAX } ?: shortLabel

    private companion object {
        const val MENU_LABEL_MAX = 25
    }
}
