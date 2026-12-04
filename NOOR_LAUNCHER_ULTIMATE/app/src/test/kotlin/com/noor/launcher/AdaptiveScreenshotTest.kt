package com.noor.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.github.takahirom.roborazzi.captureRoboImage
import com.noor.launcher.Shots.appsPageState
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.homeState
import com.noor.launcher.Shots.libraryState
import com.noor.launcher.Shots.settingsViewModel
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WallpaperMode
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.settings.SettingsPage
import com.noor.launcher.feature.settings.SettingsRoute
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The same screens under the settings people change most: larger text (130% and the maximum,
 * 200%), a larger display size (the window shrinks to 360 dp wide), and English (LTR). Plus the
 * home over a bright photo used as system wallpaper, where NOOR adds a scrim and text shadows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class AdaptiveScreenshotTest {

    private val prayerSettings = NoorSettings(prayer = PrayerSettings(location = cairo))

    private fun today(name: String) {
        val state = homeState(cairoTime(10, 22), withLocation = true)
        captureRoboImage("src/test/screenshots/$name.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0) } }
    }

    private fun appsPage(name: String, english: Boolean = false) {
        val state = if (english) appsPageState(Shots.sampleEnglish, folderTitle = "Islamic") else appsPageState()
        captureRoboImage("src/test/screenshots/$name.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0, initialPage = 1) } }
    }

    private fun library(name: String, english: Boolean = false) {
        val state = if (english) libraryState(apps = Shots.sampleEnglish, history = listOf("athkar", "maps")) else libraryState()
        captureRoboImage("src/test/screenshots/$name.png") { Themed { Library(state) } }
    }

    private fun search(name: String, english: Boolean = false) {
        captureRoboImage("src/test/screenshots/$name.png") { Themed { Library(Searches.notes(english)) } }
    }

    private fun settings(name: String, page: SettingsPage) {
        val vm = settingsViewModel(prayerSettings)
        captureRoboImage("src/test/screenshots/$name.png") {
            Themed(prayerSettings) { SettingsRoute(startPage = page, appVersion = Shots.VERSION, onFinish = {}, viewModel = vm) }
        }
    }

    // Larger text ---------------------------------------------------------------------------------

    @Test @Config(fontScale = 1.3f)
    fun home_today_font130() = today("home_today_font130_ar")

    @Test @Config(fontScale = 2.0f)
    fun home_today_font200() = today("home_today_font200_ar")

    @Test @Config(fontScale = 2.0f)
    fun home_apps_page_font200() = appsPage("home_apps_page_font200_ar")

    @Test @Config(fontScale = 2.0f)
    fun library_categories_font200() = library("library_categories_font200_ar")

    @Test @Config(fontScale = 2.0f)
    fun library_search_font200() = search("library_search_sources_font200_ar")

    @Test @Config(fontScale = 2.0f)
    fun settings_main_font200() = settings("settings_main_font200_ar", SettingsPage.Main)

    @Test @Config(fontScale = 2.0f)
    fun settings_prayer_font200() = settings("settings_prayer_font200_ar", SettingsPage.Prayer)

    // Larger display size: the same phone, a narrower window ------------------------------------------

    @Test @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
    fun home_today_w360() = today("home_today_w360_ar")

    @Test @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi", fontScale = 1.3f)
    fun home_today_w360_font130() = today("home_today_w360_font130_ar")

    @Test @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
    fun home_apps_page_w360() = appsPage("home_apps_page_w360_ar")

    @Test @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
    fun library_categories_w360() = library("library_categories_w360_ar")

    @Test @Config(qualifiers = "ar-rEG-w360dp-h800dp-xxhdpi")
    fun settings_main_w360() = settings("settings_main_w360_ar", SettingsPage.Main)

    // English (LTR) ---------------------------------------------------------------------------------

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun home_apps_page_english() = appsPage("home_apps_page_en", english = true)

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun library_categories_english() = library("library_categories_en", english = true)

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun library_search_english() = search("library_search_sources_en", english = true)

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun settings_main_english() = settings("settings_main_en", SettingsPage.Main)

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun settings_search_english() {
        val vm = settingsViewModel(Searches.settings, listOf(Searches.documents))
        captureRoboImage("src/test/screenshots/settings_search_en.png") {
            Themed(Searches.settings) { SettingsRoute(startPage = SettingsPage.Search, appVersion = Shots.VERSION, onFinish = {}, viewModel = vm) }
        }
    }

    @Test @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun settings_prayer_english() = settings("settings_prayer_en", SettingsPage.Prayer)

    // The user's own wallpaper -----------------------------------------------------------------------

    /** A bright, photo-like wallpaper (pale sky, sun, sand): the hard case for white text. */
    @Test
    fun home_photo_wallpaper() {
        val settings = NoorSettings(appearance = AppearanceSettings(wallpaperMode = WallpaperMode.SYSTEM))
        val state = homeState(cairoTime(10, 22), withLocation = true, settings = settings)
        captureRoboImage("src/test/screenshots/home_photo_wallpaper_ar.png") {
            Themed(state.settings) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(Brush.verticalGradient(listOf(Color(0xFFB9DDF7), Color(0xFFE9F4FB), Color(0xFFF3E3C3), Color(0xFFE2C79A))))
                        drawCircle(Color(0xFFFFFBEA), radius = size.width * 0.16f, center = Offset(size.width * 0.72f, size.height * 0.16f))
                        drawCircle(Color.White.copy(alpha = 0.7f), radius = size.width * 0.3f, center = Offset(size.width * 0.25f, size.height * 0.42f))
                    }
                    HomeScreen(state, callbacks, 0)
                }
            }
        }
    }
}
