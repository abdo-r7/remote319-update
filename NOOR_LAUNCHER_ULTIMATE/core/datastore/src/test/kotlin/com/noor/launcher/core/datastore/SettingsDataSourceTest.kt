@file:OptIn(ExperimentalCoroutinesApi::class)

package com.noor.launcher.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.AiDepth
import com.noor.launcher.core.model.AiModel
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.AlarmSound
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AsrMadhab
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.DrivingSettings
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.JumuahAlarm
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.SearchSettings
import com.noor.launcher.core.model.WorkAlarm
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek

class SettingsDataSourceTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.source(file: File = tmp.newFile("s.preferences_pb").also { it.delete() }) =
        SettingsDataSource(
            PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }),
        )

    @Test
    fun `fresh install exposes defaults without a prayer location`() = runTest(UnconfinedTestDispatcher()) {
        val settings = source().settings.first()
        assertThat(settings).isEqualTo(NoorSettings())
        assertThat(settings.prayer.location).isNull()
    }

    @Test
    fun `every section round-trips`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val target = AppKey("com.example", "com.example.Main", 0)
        ds.update {
            it.copy(
                appearance = it.appearance.copy(iconShape = IconShape.CIRCLE, numerals = NumeralStyle.EASTERN_ARABIC, use24HourClock = true),
                gestures = it.gestures.copy(doubleTap = GestureAction.LaunchApp(target)),
                prayer = it.prayer.copy(
                    location = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST),
                    method = PrayerMethod.EGYPTIAN,
                    madhab = AsrMadhab.HANAFI,
                    hijriAdjustmentDays = -1,
                    alerts = it.prayer.alerts.copy(enabled = setOf(Prayer.FAJR), masterEnabled = true),
                ),
                onboardingCompleted = true,
            )
        }
        val s = ds.settings.first()
        assertThat(s.appearance.iconShape).isEqualTo(IconShape.CIRCLE)
        assertThat(s.appearance.numerals).isEqualTo(NumeralStyle.EASTERN_ARABIC)
        assertThat(s.appearance.use24HourClock).isTrue()
        assertThat(s.gestures.doubleTap).isEqualTo(GestureAction.LaunchApp(target))
        assertThat(s.prayer.location?.zoneId).isEqualTo("Africa/Cairo")
        assertThat(s.prayer.method).isEqualTo(PrayerMethod.EGYPTIAN)
        assertThat(s.prayer.madhab).isEqualTo(AsrMadhab.HANAFI)
        assertThat(s.prayer.hijriAdjustmentDays).isEqualTo(-1)
        assertThat(s.prayer.alerts.enabled).containsExactly(Prayer.FAJR)
        assertThat(s.onboardingCompleted).isTrue()
    }

    @Test
    fun `search sources holding personal data start off, and every source round-trips`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val fresh = ds.settings.first().search
        assertThat(fresh.contacts).isFalse()
        assertThat(fresh.files).isFalse()
        assertThat(fresh.fileFolders).isEmpty()

        val folders = listOf("content://docs/tree/primary%3ADocuments", "content://docs/tree/primary%3ADownload")
        val chosen = SearchSettings(settings = false, calculator = false, shortcuts = false, contacts = true, files = true, fileFolders = folders)
        ds.update { it.copy(search = chosen) }
        assertThat(ds.settings.first().search).isEqualTo(chosen)
    }

    @Test
    fun `clearing the location removes it`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        ds.update { it.copy(prayer = it.prayer.copy(location = PrayerLocation("x", 1.0, 2.0, "UTC", LocationSource.MANUAL))) }
        ds.update { it.copy(prayer = it.prayer.copy(location = null)) }
        assertThat(ds.settings.first().prayer.location).isNull()
    }

    @Test
    fun `every gesture round-trips, the two page-edge swipes included`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val app = AppKey("com.example", "com.example.Main", 0)
        var chosen = NoorSettings().gestures
        HomeGesture.entries.forEachIndexed { i, gesture ->
            chosen = chosen.with(gesture, if (i % 2 == 0) GestureAction.LaunchApp(app) else GestureAction.LockScreen)
        }
        ds.update { it.copy(gestures = chosen.copy(haptics = false)) }
        assertThat(ds.settings.first().gestures).isEqualTo(chosen.copy(haptics = false))
    }

    @Test
    fun `an action this version does not offer falls back to the gesture's default`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("old.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        // A newer version's action, or one no version knows. And what alpha04 wrote for every user
        // who changed any setting, its then unbuilt Control Center: offered now, so it holds.
        store.edit {
            it[stringPreferencesKey("gesture.two_finger_down")] = "control_center"
            it[stringPreferencesKey("gesture.double_tap")] = "flashlight"
            it[stringPreferencesKey("gesture.swipe_up")] = "no_such_action"
            it[stringPreferencesKey("gesture.long_press")] = "time_travel"
        }
        val gestures = SettingsDataSource(store).settings.first().gestures
        assertThat(gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenControlCenter)
        assertThat(gestures.doubleTap).isEqualTo(GestureAction.ToggleFlashlight)
        assertThat(gestures.swipeUp).isEqualTo(GestureAction.OpenAppLibrary)
        assertThat(gestures.longPress).isEqualTo(GestureAction.HomeCustomization)
    }

    @Test
    fun `keys an older version wrote are dropped at the next save`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("alpha06.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val legacy = listOf(
            booleanPreferencesKey("home.smart_tools"),
            booleanPreferencesKey("home.ai_panel"),
            // Restored from a cloud backup onto a new phone, this kept its first-run dock away.
            booleanPreferencesKey("home.layout_seeded"),
        )
        val legacyEdges = listOf(stringPreferencesKey("gesture.past_first_page"), stringPreferencesKey("gesture.past_last_page"))
        store.edit { p ->
            legacy.forEach { p[it] = true }
            legacyEdges.forEach { p[it] = "search" }
        }

        SettingsDataSource(store).update { it.copy(onboardingCompleted = true) }

        val saved = store.data.first().asMap().keys.map { it.name }
        assertThat(saved).containsNoneIn((legacy + legacyEdges).map { it.name })
        assertThat(saved).contains("gesture.edge_right")
    }
    @Test
    fun `NOOR AI starts local only and its settings round-trip`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val fresh = ds.settings.first()
        assertThat(fresh.ai.cloudEnabled).isFalse()
        assertThat(fresh.ai.cloudAllowed).isFalse()
        assertThat(fresh.ai.model).isEqualTo(AiModel.OPUS)
        assertThat(fresh.ai.depth).isEqualTo(AiDepth.FAST)
        assertThat(fresh.search.assistant).isTrue()

        val chosen = AiSettings(
            cloudEnabled = true,
            consentVersion = AiSettings.CONSENT_VERSION,
            model = AiModel.HAIKU,
            depth = AiDepth.DEEP,
            voiceAutoSend = false,
        )
        ds.update { it.copy(ai = chosen, search = it.search.copy(assistant = false)) }
        val saved = ds.settings.first()
        assertThat(saved.ai).isEqualTo(chosen)
        assertThat(saved.ai.cloudAllowed).isTrue()
        assertThat(saved.search.assistant).isFalse()
    }

    @Test
    fun `the alarms start off and every field round-trips`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val fresh = ds.settings.first().alarms
        assertThat(fresh.fajr.enabled).isFalse()
        assertThat(fresh.jumuah.enabled).isFalse()
        assertThat(fresh.work.enabled).isFalse()
        assertThat(fresh.work.days).isNull()
        assertThat(fresh.jumuah.kahfReminderAt).isNull()
        assertThat(fresh.skippedDays).isEmpty()

        val chosen = AlarmSettings(
            fajr = FajrAlarm(
                enabled = true, offsetMinutes = -20, days = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                sound = AlarmSound(uri = "content://media/internal/audio/media/7", title = "Dawn", vibrate = false, riseSeconds = 120),
                snoozeMinutes = 3, maxSnoozes = 1, challenge = AlarmChallenge.MATH, wakeCheckMinutes = 10,
            ),
            jumuah = JumuahAlarm(enabled = true, minutesBefore = 90, snoozeMinutes = 15, maxSnoozes = 0, challenge = AlarmChallenge.HOLD, kahfReminderAt = 9 * 60 + 30),
            work = WorkAlarm(enabled = true, timeOfDay = 6 * 60 + 45, days = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY), snoozeMinutes = 5, maxSnoozes = 5),
            skippedDays = mapOf(AlarmKind.FAJR to 20_500L, AlarmKind.WORK to 20_501L),
            bedtimeHours = 7,
        )
        ds.update { it.copy(alarms = chosen) }
        assertThat(ds.settings.first().alarms).isEqualTo(chosen)

        // Back to Android's sound and the region's work week: the stored values go.
        val cleared = chosen.copy(
            fajr = chosen.fajr.copy(sound = AlarmSound()),
            work = chosen.work.copy(days = null),
            jumuah = chosen.jumuah.copy(kahfReminderAt = null),
            skippedDays = emptyMap(),
        )
        ds.update { it.copy(alarms = cleared) }
        assertThat(ds.settings.first().alarms).isEqualTo(cleared)
    }

    @Test
    fun `an alarm value no version offers reads as the default`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("odd.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        store.edit {
            it[intPreferencesKey("alarm.fajr.offset_minutes")] = -7
            it[intPreferencesKey("alarm.work.time")] = 99_999
            it[stringSetPreferencesKey("alarm.fajr.days")] = setOf("NOT_A_DAY")
            it[stringPreferencesKey("alarm.work.challenge")] = "DANCE"
        }
        val alarms = SettingsDataSource(store).settings.first().alarms
        val defaults = AlarmSettings()
        assertThat(alarms.fajr.offsetMinutes).isEqualTo(defaults.fajr.offsetMinutes)
        assertThat(alarms.work.timeOfDay).isEqualTo(defaults.work.timeOfDay)
        assertThat(alarms.fajr.days).isEqualTo(defaults.fajr.days)
        assertThat(alarms.work.challenge).isEqualTo(AlarmChallenge.NONE)
    }

    @Test
    fun `the left edge opens NOOR AI after an update, unless it was set to nothing since`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("alpha07.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        // alpha07 saved "none", the left edge's default then, with every change of any setting.
        store.edit { it[stringPreferencesKey("gesture.edge_left")] = "none" }
        val ds = SettingsDataSource(store)
        assertThat(ds.settings.first().gestures.edgeSwipeLeft).isEqualTo(GestureAction.OpenNoorAi)

        ds.update { it.copy(gestures = it.gestures.copy(edgeSwipeLeft = GestureAction.None)) }
        assertThat(SettingsDataSource(store).settings.first().gestures.edgeSwipeLeft).isEqualTo(GestureAction.None)
    }

    @Test
    fun `two fingers down open the Control Center after an update, unless Quick Settings was chosen since`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("alpha08.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        // alpha08 saved Quick Settings, this gesture's default then, with every change of any setting.
        store.edit {
            it[stringPreferencesKey("gesture.two_finger_down")] = "quick_settings"
            it[stringPreferencesKey("gesture.edge_left")] = "noor_ai"
            it[booleanPreferencesKey("gesture.edge_left_saved_since_alpha08")] = true
        }
        val ds = SettingsDataSource(store)
        assertThat(ds.settings.first().gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenControlCenter)

        ds.update { it.copy(gestures = it.gestures.copy(twoFingerSwipeDown = GestureAction.OpenQuickSettings)) }
        assertThat(SettingsDataSource(store).settings.first().gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenQuickSettings)
        // Another setting saved later keeps the choice.
        ds.update { it.copy(home = it.home.copy(gridColumns = 5)) }
        assertThat(SettingsDataSource(store).settings.first().gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenQuickSettings)
    }

    @Test
    fun `driving mode's apps are the user's own picks, kept, and none until they pick one`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("driving.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val ds = SettingsDataSource(store)
        assertThat(ds.settings.first().driving).isEqualTo(DrivingSettings())
        val maps = AppKey("com.maps", "com.maps.Main", 0)
        val car = AppKey("com.carmaker.app", "com.carmaker.app.Home", 10)
        ds.update { it.copy(driving = DrivingSettings(navigationApp = maps, carApp = car, keepScreenOn = false)) }
        val read = SettingsDataSource(store).settings.first().driving
        assertThat(read).isEqualTo(DrivingSettings(navigationApp = maps, mediaApp = null, carApp = car, keepScreenOn = false))
        // Cleared again: no app, not an empty one.
        ds.update { it.copy(driving = it.driving.copy(carApp = null)) }
        assertThat(SettingsDataSource(store).settings.first().driving.carApp).isNull()
    }

    @Test
    fun `the Control Center's quick apps keep their order, four at most, and none is not NOOR's choice`() = runTest(UnconfinedTestDispatcher()) {
        val file = tmp.newFile("quick.preferences_pb").also { it.delete() }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val ds = SettingsDataSource(store)
        assertThat(ds.settings.first().controlCenter.quickApps).isNull()
        val apps = (1..6).map { AppKey("com.example.app$it", "com.example.app$it.Main", if (it == 2) 10 else 0) }
        ds.update { it.copy(controlCenter = ControlCenterSettings(quickApps = listOf(apps[3], apps[1], apps[3]) + apps)) }
        assertThat(SettingsDataSource(store).settings.first().controlCenter.quickApps).containsExactly(apps[3], apps[1], apps[0], apps[2]).inOrder()

        // The user may want no quick apps at all: that is kept, and is not NOOR's choice.
        ds.update { it.copy(controlCenter = ControlCenterSettings(quickApps = emptyList())) }
        assertThat(SettingsDataSource(store).settings.first().controlCenter.quickApps).isEmpty()

        ds.update { it.copy(controlCenter = ControlCenterSettings()) }
        assertThat(SettingsDataSource(store).settings.first().controlCenter.quickApps).isNull()
    }

    /** Settings with every optional value set, so a backup of them holds every key that can be stored. */
    private fun everything(): NoorSettings {
        val app = AppKey("com.example", "com.example.Main", 0)
        val d = NoorSettings()
        return d.copy(
            appearance = d.appearance.copy(iconShape = IconShape.CIRCLE, numerals = NumeralStyle.EASTERN_ARABIC, use24HourClock = true, iconScalePercent = 110),
            home = d.home.copy(gridColumns = 5, showSearchBar = false),
            gestures = d.gestures.copy(doubleTap = GestureAction.LaunchApp(app), haptics = false),
            prayer = d.prayer.copy(
                location = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST),
                method = PrayerMethod.EGYPTIAN,
                madhab = AsrMadhab.HANAFI,
                hijriAdjustmentDays = -1,
                offsets = d.prayer.offsets.copy(fajr = 2, isha = -3),
                alerts = d.prayer.alerts.copy(enabled = setOf(Prayer.FAJR, Prayer.MAGHRIB), reminderMinutesBefore = 10, masterEnabled = true),
            ),
            search = d.search.copy(contacts = true, files = true, fileFolders = listOf("content://docs/tree/primary%3ADocuments")),
            islamic = d.islamic.copy(tasbihPhrase = "سبحان الله", nightDimScreen = false),
            ai = d.ai.copy(cloudEnabled = true, consentVersion = 2, model = AiModel.entries.last(), depth = AiDepth.entries.last(), voiceAutoSend = true),
            alarms = AlarmSettings(
                fajr = FajrAlarm(
                    enabled = true, offsetMinutes = -20, days = setOf(DayOfWeek.FRIDAY),
                    sound = AlarmSound(uri = "content://media/internal/audio/media/7", title = "Dawn", vibrate = false, riseSeconds = 120),
                ),
                jumuah = JumuahAlarm(enabled = true, minutesBefore = 90, kahfReminderAt = 9 * 60 + 30),
                work = WorkAlarm(enabled = true, timeOfDay = 6 * 60 + 45, days = setOf(DayOfWeek.SUNDAY)),
                skippedDays = mapOf(AlarmKind.FAJR to 20_500L),
                bedtimeHours = 7,
            ),
            controlCenter = ControlCenterSettings(quickApps = listOf(app)),
            driving = DrivingSettings(navigationApp = app, mediaApp = app, carApp = app, keepScreenOn = false),
            onboardingCompleted = true,
        )
    }

    @Test
    fun `a backup carries every choice, but not the online assistant's consent, the search folders or what belongs to this phone`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        ds.update { everything() }
        val keys = ds.backupSettings().map { it.key }
        assertThat(keys).containsAtLeast("appearance.icon_shape", "prayer.location.lat", "alarm.fajr.sound_uri", "driving.car_app", "control_center.quick_apps")
        assertThat(keys).containsNoneOf(
            "ai.cloud_enabled", "ai.consent_version", "search.file_folders", "onboarding.completed", "alarm.fajr.skipped_day",
        )
    }

    @Test
    fun `restoring a backup puts back every choice and keeps this phone's own`() = runTest(UnconfinedTestDispatcher()) {
        val from = source(tmp.newFile("from.preferences_pb").also { it.delete() })
        from.update { everything() }
        val backup = from.backupSettings()

        val to = source(tmp.newFile("to.preferences_pb").also { it.delete() })
        to.update { it.copy(ai = it.ai.copy(cloudEnabled = false, consentVersion = 0), onboardingCompleted = true, home = it.home.copy(showPrayerCard = false)) }
        assertThat(to.restoreSettings(backup)).isEqualTo(backup.size)

        val restored = to.settings.first()
        val expected = everything()
        // The assistant stays off until it is agreed to on this phone, the files search has no
        // folders here, and no alarm is skipped today because it was on the other phone.
        assertThat(restored.ai).isEqualTo(expected.ai.copy(cloudEnabled = false, consentVersion = 0))
        assertThat(restored.search).isEqualTo(expected.search.copy(fileFolders = emptyList()))
        assertThat(restored.alarms).isEqualTo(expected.alarms.copy(skippedDays = emptyMap()))
        // Everything else is as it was chosen, including the prayer card this phone had hidden.
        assertThat(restored.copy(ai = expected.ai, search = expected.search, alarms = expected.alarms)).isEqualTo(expected)
    }

    @Test
    fun `a gesture set to nothing stays nothing when restored on a phone that never saved its settings`() = runTest(UnconfinedTestDispatcher()) {
        val from = source(tmp.newFile("from.preferences_pb").also { it.delete() })
        from.update { it.copy(gestures = it.gestures.copy(edgeSwipeLeft = GestureAction.None, twoFingerSwipeDown = GestureAction.OpenQuickSettings)) }
        val backup = from.backupSettings()

        val fresh = source(tmp.newFile("fresh.preferences_pb").also { it.delete() })
        fresh.restoreSettings(backup)
        val gestures = fresh.settings.first().gestures
        assertThat(gestures.edgeSwipeLeft).isEqualTo(GestureAction.None)
        assertThat(gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenQuickSettings)
    }

    @Test
    fun `restoring an empty backup brings every carried setting back to its default`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        ds.update { everything() }
        assertThat(ds.restoreSettings(emptyList())).isEqualTo(0)
        val s = ds.settings.first()
        val d = NoorSettings()
        assertThat(s.appearance).isEqualTo(d.appearance)
        assertThat(s.prayer).isEqualTo(d.prayer)
        assertThat(s.driving).isEqualTo(d.driving)
        // What is not in a backup is this phone's own and stays.
        assertThat(s.ai.cloudEnabled).isTrue()
        assertThat(s.onboardingCompleted).isTrue()
        assertThat(s.search.fileFolders).isEqualTo(everything().search.fileFolders)
    }

    @Test
    fun `a backup value of another type, under an unknown key, out of bounds or a sound that is a file is left out`() = runTest(UnconfinedTestDispatcher()) {
        val ds = source()
        val used = ds.restoreSettings(
            listOf(
                StoredSetting("home.grid_columns", StoredType.STRING, "five"),
                StoredSetting("no.such.key", StoredType.BOOLEAN, true),
                StoredSetting("alarm.fajr.sound_uri", StoredType.STRING, "file:///data/data/com.noor.launcher/databases/noor.db"),
                StoredSetting("ai.cloud_enabled", StoredType.BOOLEAN, true),
                StoredSetting("prayer.offset.fajr", StoredType.INT, 500),
                StoredSetting("prayer.custom.fajr_angle", StoredType.DOUBLE, Double.NaN),
                StoredSetting("appearance.icon_scale", StoredType.INT, 120),
            ),
        )
        assertThat(used).isEqualTo(2)
        val s = ds.settings.first()
        assertThat(s.home.gridColumns).isEqualTo(NoorSettings().home.gridColumns)
        assertThat(s.alarms.fajr.sound.uri).isNull()
        assertThat(s.ai.cloudEnabled).isFalse()
        assertThat(s.prayer.offsets.fajr).isEqualTo(30)
        assertThat(s.prayer.customAngles).isEqualTo(NoorSettings().prayer.customAngles)
        assertThat(s.appearance.iconScalePercent).isEqualTo(120)
    }
}
