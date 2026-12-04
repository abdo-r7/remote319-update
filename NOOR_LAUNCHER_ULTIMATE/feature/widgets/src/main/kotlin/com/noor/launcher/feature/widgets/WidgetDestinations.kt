package com.noor.launcher.feature.widgets

/**
 * Pages of other screens that NOOR's widgets open, by id: features cannot see each other, so the
 * app's DestinationsTest checks that each id opens its page.
 */
object WidgetDestinations {
    const val ISLAMIC_PRAYERS = "prayers"
    const val ISLAMIC_QURAN = "quran"
    const val ISLAMIC_TASBIH = "tasbih"
    const val ISLAMIC_CALENDAR = "calendar"
    const val SETTINGS_LOCATION = "prayer_location"

    /** The Quran reader at an ayah, as the Islamic Center names it: `quran/18:10`. */
    fun quranReader(surah: Int, ayah: Int): String = "$ISLAMIC_QURAN/$surah:$ayah"
}
