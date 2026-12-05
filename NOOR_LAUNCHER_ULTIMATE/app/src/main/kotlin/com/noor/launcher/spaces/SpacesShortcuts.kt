package com.noor.launcher.spaces

import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.graphics.drawable.IconCompat
import com.noor.launcher.R
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.feature.spaces.SpacesDestinations

/**
 * The NOOR spaces icon's shortcuts (touch and hold it in NOOR or in another launcher): driving
 * mode first, then travel, entertainment and a new task. Published with the Islamic Center's, see
 * NoorShortcuts.
 */
object SpacesShortcuts {
    /** The launcher alias in the manifest; the shortcuts belong to its icon. */
    private const val LAUNCHER_ALIAS = "com.noor.launcher.SpacesLauncher"

    /** A shortcut into [space], at [destination] (the space's own page unless said otherwise). */
    private data class Entry(
        val space: NoorSpace,
        @StringRes val shortLabel: Int,
        @StringRes val longLabel: Int,
        @DrawableRes val icon: Int,
        val destination: String = space.id,
    ) {
        val id: String get() = "space_${space.id}"
    }

    private val entries = listOf(
        Entry(NoorSpace.DRIVING, R.string.shortcut_driving, R.string.shortcut_driving_long, R.drawable.ic_shortcut_driving),
        Entry(NoorSpace.TRAVEL, R.string.shortcut_travel, R.string.shortcut_travel_long, R.drawable.ic_shortcut_travel),
        Entry(NoorSpace.ENTERTAINMENT, R.string.shortcut_entertainment, R.string.shortcut_entertainment_long, R.drawable.ic_shortcut_entertainment),
        Entry(NoorSpace.TASKS, R.string.shortcut_new_task, R.string.shortcut_new_task_long, R.drawable.ic_shortcut_tasks, SpacesDestinations.TASKS_NEW),
    )

    /** The shortcut that opens [destination] (a space id, or a page of one), if one does. */
    fun idFor(destination: String?): String? = entries.firstOrNull { it.destination == destination }?.id

    fun shortcuts(context: Context): List<ShortcutInfoCompat> {
        val activity = ComponentName(context, LAUNCHER_ALIAS)
        return entries.mapIndexed { rank, entry ->
            ShortcutInfoCompat.Builder(context, entry.id)
                .setShortLabel(context.getString(entry.shortLabel))
                .setLongLabel(context.getString(entry.longLabel))
                .setIcon(IconCompat.createWithResource(context, entry.icon))
                .setIntent(SpacesActivity.intent(context, entry.destination))
                .setActivity(activity)
                .setRank(rank)
                .build()
        }
    }
}
