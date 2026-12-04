package com.noor.launcher.core.ai

/**
 * Pages of other screens that NOOR AI opens, by the ids those screens read: it cannot see their
 * classes. The app's DestinationsTest checks that each id opens its page.
 */
object AssistantDestinations {
    const val ISLAMIC_PRAYERS = "prayers"
    const val ISLAMIC_QURAN = "quran"
    const val ISLAMIC_ADHKAR = "adhkar"
    const val ISLAMIC_TASBIH = "tasbih"
    const val ISLAMIC_CALENDAR = "calendar"
    const val ISLAMIC_QIBLA = "qibla"
    const val ISLAMIC_NIGHT = "night"

    fun quranReader(surah: Int, ayah: Int): String = "$ISLAMIC_QURAN/$surah:$ayah"

    fun adhkarChapter(id: Int): String = "$ISLAMIC_ADHKAR/$id"

    /** NOOR's settings pages (SettingsDestinations). */
    const val SETTINGS_PRAYER_LOCATION = "prayer_location"
}
