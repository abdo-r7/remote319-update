package com.noor.launcher.core.data.system

import android.content.Context
import android.content.Intent

/**
 * Screens of the app module that code beneath it opens by name, since it cannot see their classes.
 * The app's DestinationsTest checks that each name is the real one.
 */
object NoorScreens {
    const val ISLAMIC_ACTIVITY = "com.noor.launcher.islamic.IslamicActivity"
    const val EXTRA_ISLAMIC_DESTINATION = "com.noor.launcher.extra.ISLAMIC_DESTINATION"

    /** The Islamic Center's prayer timetable (IslamicDestinations.PRAYERS). */
    const val ISLAMIC_PRAYERS = "prayers"

    /** Opens the Islamic Center at [destination] (its hub when null), as a fresh task of its own. */
    fun islamic(context: Context, destination: String?): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, ISLAMIC_ACTIVITY)
            .putExtra(EXTRA_ISLAMIC_DESTINATION, destination)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
}
