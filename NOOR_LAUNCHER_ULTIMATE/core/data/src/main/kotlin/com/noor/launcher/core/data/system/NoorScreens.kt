package com.noor.launcher.core.data.system

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut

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

    const val PRIVACY_ACTIVITY = "com.noor.launcher.privacy.PrivacyActivity"

    /** Which page PrivacyActivity opens first: [PRIVACY_APP_LOCK], [PRIVACY_HIDDEN], or its center. */
    const val EXTRA_PRIVACY_PAGE = "com.noor.launcher.extra.PRIVACY_PAGE"
    const val PRIVACY_APP_LOCK = "app_lock"
    const val PRIVACY_HIDDEN = "hidden"

    /** NOOR's privacy center, or one of its pages, from NOOR's settings and search. */
    fun privacy(context: Context, page: String? = null): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, PRIVACY_ACTIVITY)
            .putExtra(EXTRA_PRIVACY_PAGE, page)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    const val SPACES_ACTIVITY = "com.noor.launcher.spaces.SpacesActivity"

    /** Which space SpacesActivity opens: a `NoorSpace` id, or the spaces hub when absent. */
    const val EXTRA_SPACE = "com.noor.launcher.extra.SPACE"

    /** NOOR's spaces, or one of them (a `NoorSpace` id), in a task of their own. */
    fun spaces(context: Context, space: String? = null): Intent =
        Intent(Intent.ACTION_VIEW)
            .setClassName(context, SPACES_ACTIVITY)
            .putExtra(EXTRA_SPACE, space)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    const val UNLOCK_ACTIVITY = "com.noor.launcher.security.UnlockActivity"

    /** The app to open once unlocked: an [AppKey], flattened. */
    const val EXTRA_UNLOCK_APP = "com.noor.launcher.extra.UNLOCK_APP"

    /** The shortcut to open once unlocked: its package, id and profile. */
    const val EXTRA_UNLOCK_SHORTCUT_PACKAGE = "com.noor.launcher.extra.UNLOCK_SHORTCUT_PACKAGE"
    const val EXTRA_UNLOCK_SHORTCUT_ID = "com.noor.launcher.extra.UNLOCK_SHORTCUT_ID"
    const val EXTRA_UNLOCK_SHORTCUT_USER = "com.noor.launcher.extra.UNLOCK_SHORTCUT_USER"

    /** Where the tapped icon was, for the app's opening animation. */
    const val EXTRA_UNLOCK_BOUNDS = "com.noor.launcher.extra.UNLOCK_BOUNDS"

    /** Something to open in a locked app once unlocked (a contact, a file), and that app. */
    const val EXTRA_UNLOCK_INTENT = "com.noor.launcher.extra.UNLOCK_INTENT"
    const val EXTRA_UNLOCK_INTENT_PACKAGE = "com.noor.launcher.extra.UNLOCK_INTENT_PACKAGE"

    /** NOOR's lock screen for a locked app, in a task of its own that leaves no trace in Recents. */
    fun unlockApp(context: Context, key: AppKey, bounds: Rect?): Intent =
        unlock(context).putExtra(EXTRA_UNLOCK_APP, key.flatten()).putExtra(EXTRA_UNLOCK_BOUNDS, bounds)

    /** NOOR's lock screen for a shortcut of a locked app. */
    fun unlockShortcut(context: Context, shortcut: AppShortcut, bounds: Rect?): Intent =
        unlock(context)
            .putExtra(EXTRA_UNLOCK_SHORTCUT_PACKAGE, shortcut.packageName)
            .putExtra(EXTRA_UNLOCK_SHORTCUT_ID, shortcut.id)
            .putExtra(EXTRA_UNLOCK_SHORTCUT_USER, shortcut.userSerial)
            .putExtra(EXTRA_UNLOCK_BOUNDS, bounds)

    /**
     * NOOR's lock screen for [target], which opens in [packageName], a locked app. The lock
     * screen isn't exported, so only NOOR can hand it something to open.
     */
    fun unlockIntent(context: Context, target: Intent, packageName: String): Intent =
        unlock(context).putExtra(EXTRA_UNLOCK_INTENT, target).putExtra(EXTRA_UNLOCK_INTENT_PACKAGE, packageName)

    /** The lock screen fades in over whatever NOOR showed. */
    fun unlockAnimation(context: Context): Bundle =
        ActivityOptions.makeCustomAnimation(context, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()

    private fun unlock(context: Context): Intent =
        Intent()
            .setClassName(context, UNLOCK_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
