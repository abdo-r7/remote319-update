package com.noor.launcher

import com.google.common.truth.Truth.assertWithMessage
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.ai.NoorAiActivity
import com.noor.launcher.alarm.AlarmRingActivity
import com.noor.launcher.alarm.AlarmRingService
import com.noor.launcher.alarm.AlarmsActivity
import com.noor.launcher.core.ai.AssistantDestinations
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.feature.alarms.AlarmsDestinations
import com.noor.launcher.feature.appdrawer.LibraryDestinations
import com.noor.launcher.feature.controlcenter.ControlCenterDestinations
import com.noor.launcher.feature.home.HomeDestinations
import com.noor.launcher.feature.islamic.IslamicDestinations
import com.noor.launcher.feature.islamic.IslamicScreen
import com.noor.launcher.feature.islamic.IslamicSettingsLinks
import com.noor.launcher.feature.privacy.PrivacyPage
import com.noor.launcher.feature.privacy.privacyPage
import com.noor.launcher.feature.settings.SettingsDestinations
import com.noor.launcher.feature.settings.SettingsPage
import com.noor.launcher.feature.spaces.SpacesDestinations
import com.noor.launcher.feature.spaces.SpacesLinks
import com.noor.launcher.feature.spaces.SpacesScreen
import com.noor.launcher.feature.widgets.WidgetDestinations
import com.noor.launcher.islamic.IslamicActivity
import com.noor.launcher.privacy.PrivacyActivity
import com.noor.launcher.security.UnlockActivity
import com.noor.launcher.spaces.SpacesActivity
import org.junit.Test

/** Features name settings pages by id, as they cannot see each other: every id must open its page. */
class DestinationsTest {
    @Test
    fun `every settings page another screen opens exists`() {
        mapOf(
            HomeDestinations.SETTINGS_PRAYER to SettingsPage.Prayer,
            HomeDestinations.SETTINGS_LOCATION to SettingsPage.Location,
            HomeDestinations.SETTINGS_APPEARANCE to SettingsPage.Appearance,
            HomeDestinations.SETTINGS_GESTURES to SettingsPage.Gestures,
            LibraryDestinations.SEARCH_SETTINGS to SettingsPage.Search,
            IslamicSettingsLinks.PRAYER to SettingsPage.Prayer,
            IslamicSettingsLinks.LOCATION to SettingsPage.Location,
            IslamicSettingsLinks.ALERTS to SettingsPage.PrayerAlerts,
            WidgetDestinations.SETTINGS_LOCATION to SettingsPage.Location,
            WidgetDestinations.SETTINGS_MEDIA_ACCESS to SettingsPage.ControlCenter,
            AssistantDestinations.SETTINGS_PRAYER_LOCATION to SettingsPage.Location,
            AlarmsDestinations.SETTINGS_LOCATION to SettingsPage.Location,
            AlarmsDestinations.SETTINGS_PRAYER to SettingsPage.Prayer,
            ControlCenterDestinations.SETTINGS_CONTROL_CENTER to SettingsPage.ControlCenter,
            ControlCenterDestinations.SETTINGS_LOCATION to SettingsPage.Location,
        ).forEach { (id, page) -> assertWithMessage(id).that(SettingsDestinations.fromId(id)).isEqualTo(page) }
    }

    @Test
    fun `every Islamic Center page the home and its Control Center open exists`() {
        mapOf(
            HomeDestinations.ISLAMIC_HUB to IslamicScreen.Hub,
            HomeDestinations.ISLAMIC_PRAYERS to IslamicScreen.Prayers,
            HomeDestinations.ISLAMIC_QIBLA to IslamicScreen.Qibla,
            HomeDestinations.ISLAMIC_NIGHT to IslamicScreen.Night,
            ControlCenterDestinations.ISLAMIC_PRAYERS to IslamicScreen.Prayers,
        ).forEach { (id, screen) -> assertWithMessage(id).that(IslamicDestinations.parse(id)).isEqualTo(screen) }
    }

    @Test
    fun `every Islamic Center page a Smart Tools widget opens exists`() {
        mapOf(
            WidgetDestinations.ISLAMIC_PRAYERS to IslamicScreen.Prayers,
            WidgetDestinations.ISLAMIC_QURAN to IslamicScreen.Quran,
            WidgetDestinations.quranReader(2, 255) to IslamicScreen.Reader(2, 255),
            WidgetDestinations.ISLAMIC_TASBIH to IslamicScreen.Tasbih,
            WidgetDestinations.ISLAMIC_CALENDAR to IslamicScreen.Calendar,
        ).forEach { (id, screen) -> assertWithMessage(id).that(IslamicDestinations.parse(id)).isEqualTo(screen) }
    }

    @Test
    fun `every Islamic Center page NOOR AI opens exists`() {
        mapOf(
            AssistantDestinations.ISLAMIC_PRAYERS to IslamicScreen.Prayers,
            AssistantDestinations.ISLAMIC_QURAN to IslamicScreen.Quran,
            AssistantDestinations.quranReader(2, 255) to IslamicScreen.Reader(2, 255),
            AssistantDestinations.quranReader(114, 1) to IslamicScreen.Reader(114, 1),
            AssistantDestinations.ISLAMIC_ADHKAR to IslamicScreen.Adhkar,
            AssistantDestinations.adhkarChapter(27) to IslamicScreen.AdhkarChapter(27),
            AssistantDestinations.ISLAMIC_TASBIH to IslamicScreen.Tasbih,
            AssistantDestinations.ISLAMIC_CALENDAR to IslamicScreen.Calendar,
            AssistantDestinations.ISLAMIC_QIBLA to IslamicScreen.Qibla,
            AssistantDestinations.ISLAMIC_NIGHT to IslamicScreen.Night,
        ).forEach { (id, screen) -> assertWithMessage(id).that(IslamicDestinations.parse(id)).isEqualTo(screen) }
    }

    @Test
    fun `screens named below the app are the real ones`() {
        assertThat(NoorScreens.ISLAMIC_ACTIVITY).isEqualTo(IslamicActivity::class.java.name)
        assertThat(NoorScreens.NOOR_AI_ACTIVITY).isEqualTo(NoorAiActivity::class.java.name)
        assertThat(IslamicDestinations.parse(NoorScreens.ISLAMIC_PRAYERS)).isEqualTo(IslamicScreen.Prayers)
        assertThat(NoorScreens.ALARMS_ACTIVITY).isEqualTo(AlarmsActivity::class.java.name)
        assertThat(NoorScreens.ALARM_RING_ACTIVITY).isEqualTo(AlarmRingActivity::class.java.name)
        assertThat(NoorScreens.ALARM_RING_SERVICE).isEqualTo(AlarmRingService::class.java.name)
        assertThat(NoorScreens.PRIVACY_ACTIVITY).isEqualTo(PrivacyActivity::class.java.name)
        assertThat(NoorScreens.UNLOCK_ACTIVITY).isEqualTo(UnlockActivity::class.java.name)
        assertThat(NoorScreens.SPACES_ACTIVITY).isEqualTo(SpacesActivity::class.java.name)
    }

    @Test
    fun `every page the spaces open exists, and every built space opens its own page`() {
        mapOf(
            SpacesLinks.ISLAMIC_QIBLA to IslamicScreen.Qibla,
            SpacesLinks.ISLAMIC_PRAYERS to IslamicScreen.Prayers,
            SpacesLinks.ISLAMIC_NIGHT to IslamicScreen.Night,
        ).forEach { (id, screen) -> assertWithMessage(id).that(IslamicDestinations.parse(id)).isEqualTo(screen) }
        assertThat(SettingsDestinations.fromId(SpacesLinks.SETTINGS_LOCATION)).isEqualTo(SettingsPage.Location)
        assertThat(SettingsDestinations.fromId(SpacesLinks.SETTINGS_MEDIA_ACCESS)).isEqualTo(SettingsPage.ControlCenter)
        // The night screen is the Islamic Center's own (the activity hands it over); the others are pages here.
        mapOf(
            NoorSpace.DRIVING to SpacesScreen.Driving,
            NoorSpace.TRAVEL to SpacesScreen.Travel,
            NoorSpace.ENTERTAINMENT to SpacesScreen.Entertainment,
            NoorSpace.TASKS to SpacesScreen.Tasks(),
        ).forEach { (space, screen) -> assertWithMessage(space.id).that(SpacesDestinations.parse(space.id)).isEqualTo(screen) }
        // The tasks widget's links: the page, and the page ready to write a new task.
        assertThat(SpacesDestinations.parse(WidgetDestinations.SPACES_TASKS)).isEqualTo(SpacesScreen.Tasks())
        assertThat(SpacesDestinations.parse(WidgetDestinations.SPACES_TASKS_NEW)).isEqualTo(SpacesScreen.Tasks(adding = true))
        assertThat(SpacesDestinations.parse(SpacesDestinations.idOf(SpacesScreen.Tasks(adding = true)))).isEqualTo(SpacesScreen.Tasks(adding = true))
        assertThat(NoorSpace.shown.filter { it != NoorSpace.NIGHT_SCREEN }.map { SpacesDestinations.parse(it.id) }).doesNotContain(SpacesScreen.Hub)
    }

    @Test
    fun `every privacy page settings and search open exists`() {
        mapOf(
            SettingsDestinations.PRIVACY to PrivacyPage.Center,
            SettingsDestinations.PRIVACY_APP_LOCK to PrivacyPage.AppLock,
            SettingsDestinations.PRIVACY_HIDDEN to PrivacyPage.Hidden,
        ).forEach { (id, page) ->
            val name = checkNotNull(SettingsDestinations.privacyPage(id)) { id }
            assertWithMessage(id).that(privacyPage(name.ifEmpty { null })).isEqualTo(page)
        }
        // Settings' own pages are not the privacy center's.
        assertThat(SettingsDestinations.privacyPage(SettingsDestinations.PRAYER)).isNull()
    }

    @Test
    fun `every Islamic Center page an alarm opens exists`() {
        mapOf(
            // Surat al-Kahf, from the Jumu'ah alarm and its reminder.
            NoorScreens.islamicQuran(18, 1) to IslamicScreen.Reader(18, 1),
            // The adhkar after each alarm: waking up, going to the mosque, leaving home.
            NoorScreens.islamicAdhkar(1) to IslamicScreen.AdhkarChapter(1),
            NoorScreens.islamicAdhkar(12) to IslamicScreen.AdhkarChapter(12),
            NoorScreens.islamicAdhkar(10) to IslamicScreen.AdhkarChapter(10),
        ).forEach { (id, screen) -> assertWithMessage(id).that(IslamicDestinations.parse(id)).isEqualTo(screen) }
    }
}
