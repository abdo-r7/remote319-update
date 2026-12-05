package com.noor.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.github.takahirom.roborazzi.captureRoboImage
import com.noor.launcher.Shots.appsPageState
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.contact
import com.noor.launcher.Shots.homeState
import com.noor.launcher.Shots.libraryState
import com.noor.launcher.Shots.result
import com.noor.launcher.Shots.section
import com.noor.launcher.Shots.settingsViewModel
import com.noor.launcher.core.data.performance.StartKind
import com.noor.launcher.core.data.performance.StartupRecord
import com.noor.launcher.core.data.performance.StartupSummary
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.ThemeMode
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.calculator.CalculatorProvider
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.feature.appdrawer.LibraryMode
import com.noor.launcher.feature.appdrawer.SearchBlock
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.settings.SettingsPage
import com.noor.launcher.feature.settings.SettingsRoute
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders NOOR's real screens on the JVM at the Hot 60 Pro's window size (1224×2720 px at
 * xxhdpi ≈ 408×907 dp). App icons are neutral sample tiles: real icons come from the phone.
 * Record: ./gradlew :app:recordRoborazziDebug — compare: ./gradlew :app:verifyRoborazziDebug
 *
 * Large text, a smaller display and English live in [AdaptiveScreenshotTest].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class ScreenshotTest {

    @Test
    fun home_today_morning() {
        val state = homeState(cairoTime(10, 22), withLocation = true)
        captureRoboImage("src/test/screenshots/home_today_morning_ar.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0) } }
    }

    @Test
    fun home_today_night() {
        val state = homeState(cairoTime(20, 40), withLocation = true)
        captureRoboImage("src/test/screenshots/home_today_night_ar.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0) } }
    }

    @Test
    fun home_first_run_without_location() {
        val state = homeState(cairoTime(17, 5), withLocation = false, onboarded = false)
        captureRoboImage("src/test/screenshots/home_first_run_ar.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0) } }
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun home_today_english() {
        val state = homeState(cairoTime(12, 50), withLocation = true, apps = Shots.sampleEnglish)
        captureRoboImage("src/test/screenshots/home_today_en.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0) } }
    }

    /**
     * The launcher icon as a 512 px full-bleed square (the Play Store size; the store applies its
     * own mask). Adaptive-icon layers are 108 dp with the visible 72 dp in the centre, so they are
     * drawn at 1.5x and cropped, as the launcher does.
     */
    @Test
    fun app_icon() {
        captureRoboImage("src/test/screenshots/app_icon_512.png") {
            val side = with(LocalDensity.current) { 512.toDp() }
            Box(Modifier.size(side).clipToBounds(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(side * 1.5f))
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(side * 1.5f))
            }
        }
    }

    @Test
    fun home_apps_page() {
        val state = appsPageState()
        captureRoboImage("src/test/screenshots/home_apps_page_ar.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0, initialPage = 1) } }
    }

    /**
     * Captured with Reduce Motion, so the edit halo holds still at half strength (as those users
     * see it). Otherwise it pulses without end and the capture waits minutes for the screen to
     * settle; nothing else in the frame differs.
     */
    @Test
    fun home_edit_mode() {
        val state = appsPageState()
        captureRoboImage("src/test/screenshots/home_edit_mode_ar.png") {
            Themed(state.settings, reduceMotion = true) { HomeScreen(state, callbacks, 0, editing = true, initialPage = 1) }
        }
    }

    @Test
    fun library_categories() {
        val home = homeState(cairoTime(10, 22), withLocation = true)
        captureRoboImage("src/test/screenshots/library_categories_ar.png") {
            Themed {
                HomeScreen(home, callbacks, 0)
                Library(libraryState())
            }
        }
    }

    /**
     * The light theme. As in HomeActivity, the home stays on its night sky in either theme and the
     * App Library over it follows the chosen one: chips, cards and labels on a light page.
     */
    @Test
    fun library_categories_light() {
        val home = homeState(cairoTime(10, 22), withLocation = true)
        val settings = home.settings.copy(appearance = home.settings.appearance.copy(themeMode = ThemeMode.LIGHT))
        captureRoboImage("src/test/screenshots/library_categories_light_ar.png") {
            Themed(settings, dark = false) {
                Themed(settings) { HomeScreen(home, callbacks, 0) }
                Library(libraryState())
            }
        }
    }

    @Test
    fun library_search() {
        captureRoboImage("src/test/screenshots/library_search_ar.png") { Themed { Library(libraryState(query = "ال")) } }
    }

    /** Apps, then the other sources: shortcuts from inside an app and files from a chosen folder. */
    @Test
    fun library_search_sources() {
        captureRoboImage("src/test/screenshots/library_search_sources_ar.png") { Themed { Library(Searches.notes()) } }
    }

    /** No app matches, so the best source leads: contacts with call and message buttons. */
    @Test
    fun library_search_contacts() {
        val state = libraryState(
            query = "أحمد",
            leading = listOf(section(SearchSource.CONTACTS, contact("أحمد", "+20 100 123 4567"), contact("أحمد سمير", "0122 345 6789"))),
            others = listOf(section(SearchSource.FILES, result(SearchSource.FILES, "عقد أحمد.pdf", "Download", SearchGlyph.DOCUMENT))),
        )
        captureRoboImage("src/test/screenshots/library_search_contacts_ar.png") { Themed { Library(state) } }
    }

    /** Settings by their own names: NOOR's and the phone's, each saying where it lives. */
    @Test
    fun library_search_settings() {
        val phone = "إعدادات الهاتف"
        val state = libraryState(
            query = "الشاشة",
            leading = listOf(
                section(
                    SearchSource.SETTINGS,
                    result(SearchSource.SETTINGS, "الشاشة", phone, SearchGlyph.SETTINGS),
                    result(SearchSource.SETTINGS, "الشاشة الرئيسية", "إعدادات نور", SearchGlyph.HOME),
                    result(SearchSource.SETTINGS, "بث الشاشة", phone, SearchGlyph.SETTINGS),
                    result(SearchSource.SETTINGS, "تطبيق الشاشة الرئيسية", phone, SearchGlyph.SETTINGS),
                ),
            ),
        )
        captureRoboImage("src/test/screenshots/library_search_settings_ar.png") { Themed { Library(state) } }
    }

    /** A sum: the answer first, in the user's digits, with a copy button. The row is the real provider's. */
    @Test
    fun library_search_calculator() {
        val sum = "١٢×٨+٤"
        val eastern = FakeSettingsRepository(NoorSettings(appearance = AppearanceSettings(numerals = NumeralStyle.EASTERN_ARABIC)))
        val answer = runBlocking { CalculatorProvider(eastern).search(SearchQuery(sum)).single() }
        val state = libraryState(query = sum, leading = listOf(SearchBlock.Calculator(answer)))
        captureRoboImage("src/test/screenshots/library_search_calculator_ar.png") { Themed { Library(state) } }
    }

    @Test
    fun library_alphabetical() {
        captureRoboImage("src/test/screenshots/library_alphabetical_ar.png") { Themed { Library(libraryState(mode = LibraryMode.ALPHABETICAL)) } }
    }

    private fun settingsShot(
        name: String,
        page: SettingsPage,
        settings: NoorSettings = NoorSettings(prayer = PrayerSettings(location = cairo)),
        readableFolders: List<String> = emptyList(),
        gestureServiceOn: Boolean = false,
        startups: StartupSummary = StartupSummary(supported = true),
    ) {
        val vm = settingsViewModel(settings, readableFolders, gestureServiceOn, startups)
        captureRoboImage("src/test/screenshots/$name.png") {
            Themed(settings) { SettingsRoute(startPage = page, appVersion = Shots.VERSION, onFinish = {}, viewModel = vm) }
        }
    }

    @Test fun settings_main() = settingsShot("settings_main_ar", SettingsPage.Main)
    @Test fun settings_prayer() = settingsShot("settings_prayer_ar", SettingsPage.Prayer)
    @Test fun settings_location() = settingsShot("settings_location_ar", SettingsPage.Location)
    @Test fun settings_search() = settingsShot("settings_search_ar", SettingsPage.Search, Searches.settings, listOf(Searches.documents))

    /** Every home gesture and what it does. The optional gesture service is off, as on a new phone. */
    @Test fun settings_gestures() = settingsShot("settings_gestures_ar", SettingsPage.Gestures)

    /** With the gesture service on, NOOR offers to turn it off again. */
    @Test fun settings_gestures_service_on() = settingsShot("settings_gestures_service_on_ar", SettingsPage.Gestures, gestureServiceOn = true)

    /** What swipe up does: NOOR's actions (those that need the gesture service say so) or an app. */
    @Test fun settings_gesture_action() = settingsShot("settings_gesture_action_ar", SettingsPage.GestureAction)

    /**
     * Performance & battery with Android's record of NOOR's starts. The times are round test values
     * to check the layout, not a measurement: the real ones come from the phone.
     */
    @Test
    fun settings_performance() = settingsShot(
        "settings_performance_ar", SettingsPage.Performance,
        startups = StartupSummary(
            supported = true,
            cold = StartupRecord(StartKind.COLD, firstFrameMillis = 480, fullyDrawnMillis = 720),
            warm = StartupRecord(StartKind.WARM, firstFrameMillis = 210, fullyDrawnMillis = 330),
            hot = StartupRecord(StartKind.HOT, firstFrameMillis = 90, fullyDrawnMillis = null),
        ),
    )

    /** A pinch on Home: every page as a card, to open, move, delete, or add a page. */
    @Test
    fun home_page_overview() {
        val single = appsPageState()
        val entries = single.pages.single()
        val state = single.copy(pages = listOf(entries.take(9), entries.drop(9)))
        captureRoboImage("src/test/screenshots/home_page_overview_ar.png") {
            Themed(state.settings) { HomeScreen(state, callbacks, 0, initialPage = 1, overview = true) }
        }
    }

    @Test
    fun settings_appearance_light() {
        val settings = NoorSettings(appearance = AppearanceSettings(themeMode = ThemeMode.LIGHT))
        val vm = settingsViewModel(settings)
        captureRoboImage("src/test/screenshots/settings_appearance_light_ar.png") {
            Themed(settings, dark = false) { SettingsRoute(startPage = SettingsPage.Appearance, appVersion = Shots.VERSION, onFinish = {}, viewModel = vm) }
        }
    }
}
