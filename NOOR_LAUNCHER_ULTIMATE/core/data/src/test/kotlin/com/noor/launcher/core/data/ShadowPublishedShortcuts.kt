package com.noor.launcher.core.data

import android.content.ComponentName
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.os.UserHandle
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.util.ReflectionHelpers

/**
 * Robolectric answers only queries for dynamic shortcuts, while NOOR asks for every shortcut an
 * app publishes (declared in its manifest and dynamic), as the system's own launcher does. This
 * shadow answers that query from the shortcuts the test added, honouring the same filters.
 */
@Implements(LauncherApps::class)
class ShadowPublishedShortcuts : ShadowLauncherApps() {

    @Implementation
    override fun getShortcuts(query: ShortcutQuery, user: UserHandle): List<ShortcutInfo> {
        val flags = ReflectionHelpers.getField<Int>(query, "mQueryFlags")
        val packageName = ReflectionHelpers.getField<String?>(query, "mPackage")
        val activity = ReflectionHelpers.getField<ComponentName?>(query, "mActivity")
        val ids = ReflectionHelpers.getField<List<String>?>(query, "mShortcutIds")
        val added = ReflectionHelpers.getStaticField<List<ShortcutInfo>>(ShadowLauncherApps::class.java, "shortcuts")
        return added.filter { info ->
            val kind = (flags and ShortcutQuery.FLAG_MATCH_DYNAMIC != 0 && info.isDynamic) ||
                (flags and ShortcutQuery.FLAG_MATCH_MANIFEST != 0 && info.isDeclaredInManifest) ||
                (flags and ShortcutQuery.FLAG_MATCH_PINNED != 0 && info.isPinned)
            kind && (packageName == null || info.`package` == packageName) &&
                (activity == null || info.activity == activity) && (ids == null || info.id in ids)
        }
    }

    companion object {
        /** Marks [info] the way the system does for a shortcut from the app's manifest or a dynamic one. */
        fun published(info: ShortcutInfo, manifest: Boolean = false, enabled: Boolean = true): ShortcutInfo {
            var flags = flag(if (manifest) "FLAG_MANIFEST" else "FLAG_DYNAMIC")
            if (!enabled) flags = flags or flag("FLAG_DISABLED")
            ReflectionHelpers.callInstanceMethod<Unit>(info, "addFlags", ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, flags))
            return info
        }

        private fun flag(name: String) = ReflectionHelpers.getStaticField<Int>(ShortcutInfo::class.java, name)
    }
}
