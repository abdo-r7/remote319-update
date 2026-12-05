package com.noor.launcher.islamic

import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.graphics.drawable.IconCompat
import com.noor.launcher.R
import com.noor.launcher.feature.islamic.IslamicDestinations

/**
 * The Islamic Center icon's shortcuts (touch and hold it in NOOR or in another launcher): the
 * Quran, the Qibla, the tasbih and the morning and evening adhkar. Published with the spaces',
 * see NoorShortcuts.
 */
object IslamicShortcuts {
    /** The launcher alias in the manifest; the shortcuts belong to its icon. */
    private const val LAUNCHER_ALIAS = "com.noor.launcher.IslamicCenterLauncher"

    /** Hisn al-Muslim's chapter of morning and evening adhkar. */
    private const val MORNING_EVENING_CHAPTER = 27

    private data class Entry(
        val id: String,
        val destination: String,
        @StringRes val shortLabel: Int,
        @StringRes val longLabel: Int,
        @DrawableRes val icon: Int,
    )

    private val entries = listOf(
        Entry("quran", IslamicDestinations.QURAN, R.string.shortcut_quran, R.string.shortcut_quran_long, R.drawable.ic_shortcut_quran),
        Entry("qibla", IslamicDestinations.QIBLA, R.string.shortcut_qibla, R.string.shortcut_qibla_long, R.drawable.ic_shortcut_qibla),
        Entry("tasbih", IslamicDestinations.TASBIH, R.string.shortcut_tasbih, R.string.shortcut_tasbih_long, R.drawable.ic_shortcut_tasbih),
        Entry(
            "adhkar_morning_evening",
            IslamicDestinations.adhkarChapter(MORNING_EVENING_CHAPTER),
            R.string.shortcut_adhkar,
            R.string.shortcut_adhkar_long,
            R.drawable.ic_shortcut_adhkar,
        ),
    )

    /** The shortcut that opens [destination], if one does. */
    fun idFor(destination: String?): String? = entries.firstOrNull { it.destination == destination }?.id

    fun shortcuts(context: Context): List<ShortcutInfoCompat> {
        val activity = ComponentName(context, LAUNCHER_ALIAS)
        return entries.mapIndexed { rank, entry ->
            ShortcutInfoCompat.Builder(context, entry.id)
                .setShortLabel(context.getString(entry.shortLabel))
                .setLongLabel(context.getString(entry.longLabel))
                .setIcon(IconCompat.createWithResource(context, entry.icon))
                .setIntent(IslamicActivity.intent(context, entry.destination))
                .setActivity(activity)
                .setRank(rank)
                .build()
        }
    }
}
