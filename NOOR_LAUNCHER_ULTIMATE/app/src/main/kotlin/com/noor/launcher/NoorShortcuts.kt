package com.noor.launcher

import android.content.Context
import android.util.Log
import androidx.core.content.pm.ShortcutManagerCompat
import com.noor.launcher.islamic.IslamicShortcuts
import com.noor.launcher.spaces.SpacesShortcuts

/**
 * The shortcuts of NOOR's own icons: the Islamic Center's and the spaces'. Android keeps one list
 * of dynamic shortcuts per app, so they are published together, at every start, so their names
 * follow the language.
 */
object NoorShortcuts {
    private const val TAG = "NoorShortcuts"

    /** Call off the main thread: it talks to the system's shortcut service. */
    fun publish(context: Context) {
        val shortcuts = IslamicShortcuts.shortcuts(context) + SpacesShortcuts.shortcuts(context)
        try {
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        } catch (e: IllegalStateException) {
            // Rate limited or the launcher refused: the shortcuts stay as they were.
            Log.w(TAG, "NOOR's shortcuts not published", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "NOOR's shortcuts not published", e)
        }
    }
}
