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

    /** The Quran reader at [surah]:[ayah] (IslamicDestinations.reader). */
    fun islamicQuran(surah: Int, ayah: Int): String = "quran/$surah:$ayah"

    /** A chapter of adhkar (IslamicDestinations.adhkarChapter). */
    fun islamicAdhkar(chapter: Int): String = "adhkar/$chapter"

    /** Opens the Islamic Center at [destination] (its hub when null), as a fresh task of its own. */
    fun islamic(context: Context, destination: String?): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, ISLAMIC_ACTIVITY)
            .putExtra(EXTRA_ISLAMIC_DESTINATION, destination)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    const val NOOR_AI_ACTIVITY = "com.noor.launcher.ai.NoorAiActivity"

    /** What NoorAiActivity shows first: [AI_SETTINGS] or the conversation. */
    const val EXTRA_AI_PAGE = "com.noor.launcher.extra.AI_PAGE"
    const val AI_SETTINGS = "settings"

    /** NOOR AI's settings, from NOOR's own settings. */
    fun noorAiSettings(context: Context): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, NOOR_AI_ACTIVITY)
            .putExtra(EXTRA_AI_PAGE, AI_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    const val ALARMS_ACTIVITY = "com.noor.launcher.alarm.AlarmsActivity"
    const val ALARM_RING_ACTIVITY = "com.noor.launcher.alarm.AlarmRingActivity"
    const val ALARM_RING_SERVICE = "com.noor.launcher.alarm.AlarmRingService"

    /** Which alarm AlarmsActivity opens: an `AlarmKind` name, or its list when absent. */
    const val EXTRA_ALARM = "com.noor.launcher.extra.ALARM"

    /** NOOR's alarms: the list, or one alarm's page when [alarm] names it (an `AlarmKind` name). */
    fun alarms(context: Context, alarm: String? = null): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, ALARMS_ACTIVITY)
            .putExtra(EXTRA_ALARM, alarm)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    /** The screen of the alarm ringing now, over the lock screen. */
    fun alarmRing(context: Context): Intent =
        Intent()
            .setClassName(context, ALARM_RING_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
}
