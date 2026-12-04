package com.noor.launcher

import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.feature.appdrawer.LibraryDestinations
import com.noor.launcher.feature.home.HomeDestinations
import com.noor.launcher.feature.settings.SettingsDestinations
import com.noor.launcher.feature.settings.SettingsPage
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
        ).forEach { (id, page) -> assertWithMessage(id).that(SettingsDestinations.fromId(id)).isEqualTo(page) }
    }
}
