package com.noor.launcher.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.AiDepth
import com.noor.launcher.core.model.AiModel
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AsrMadhab
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.SearchSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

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
        // What alpha04 wrote for every user who changed any setting: its unbuilt Control Center default.
        store.edit {
            it[stringPreferencesKey("gesture.two_finger_down")] = "control_center"
            it[stringPreferencesKey("gesture.double_tap")] = "flashlight"
            it[stringPreferencesKey("gesture.swipe_up")] = "no_such_action"
        }
        val gestures = SettingsDataSource(store).settings.first().gestures
        assertThat(gestures.twoFingerSwipeDown).isEqualTo(GestureAction.OpenQuickSettings)
        assertThat(gestures.doubleTap).isEqualTo(GestureAction.None)
        assertThat(gestures.swipeUp).isEqualTo(GestureAction.OpenAppLibrary)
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
}
