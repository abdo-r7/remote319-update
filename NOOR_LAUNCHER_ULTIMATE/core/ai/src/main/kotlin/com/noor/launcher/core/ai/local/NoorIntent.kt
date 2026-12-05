package com.noor.launcher.core.ai.local

import com.noor.launcher.core.model.Prayer

/**
 * What the user asked for, when NOOR understands it on the phone, without the online assistant.
 * [IntentParser] reads it from Arabic or English text.
 */
sealed interface NoorIntent {
    /** [name] as the user wrote it. */
    data class OpenApp(val name: String) : NoorIntent

    data class OpenPage(val page: NoorPage) : NoorIntent

    /** Ayahs [from]..[to] of [surah], quoted from the bundled mushaf text. */
    data class QuranAyahs(val surah: Int, val from: Int, val to: Int = from) : NoorIntent

    /** A surah by name or number; [open] when the user asked to open it rather than about it. */
    data class QuranSurah(val surah: Int, val open: Boolean) : NoorIntent

    /** Ayahs containing [words]. */
    data class QuranSearch(val words: String) : NoorIntent

    /** A chapter of Hisn al-Muslim matching [query] ("أذكار الصباح", "دعاء السفر"). */
    data class Adhkar(val query: String) : NoorIntent

    /** Today's timetable. */
    data object PrayerTimes : NoorIntent

    /** When [prayer] is (today, or tomorrow once it has passed); null: the next prayer. */
    data class PrayerTime(val prayer: Prayer?) : NoorIntent

    data object HijriDate : NoorIntent
    data object Today : NoorIntent
    data object Time : NoorIntent
    data object Battery : NoorIntent

    /** [expression] as typed, for the calculator. */
    data class Calculate(val expression: String) : NoorIntent

    data class AddTask(val title: String) : NoorIntent
    data object ListTasks : NoorIntent
    data class CompleteTask(val title: String) : NoorIntent

    /** Smart Tools widgets the user hasn't added yet. */
    data object SuggestTools : NoorIntent

    /** NOOR's search: apps, settings, and the contacts and files the user allowed. */
    data class Search(val query: String) : NoorIntent

    data class Greeting(val kind: Kind) : NoorIntent {
        enum class Kind { SALAM, HELLO, THANKS }
    }

    data object Help : NoorIntent
}

/** NOOR's own pages, which NOOR AI opens by name. */
enum class NoorPage {
    ISLAMIC_CENTER, QURAN, ADHKAR, TASBIH, QIBLA, HIJRI_CALENDAR, PRAYER_TIMES, NIGHT_CLOCK,
    SMART_TOOLS, APP_LIBRARY, NOOR_SETTINGS, AI_SETTINGS, DRIVING_MODE, SPACES, TASKS,
}
