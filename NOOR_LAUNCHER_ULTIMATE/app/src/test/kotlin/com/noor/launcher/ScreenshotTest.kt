package com.noor.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.github.takahirom.roborazzi.captureRoboImage
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.designsystem.wallpaper.SkyPhase
import com.noor.launcher.core.designsystem.wallpaper.SkyPhases
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalIconRepository
import com.noor.launcher.feature.appdrawer.AppLibraryScreen
import com.noor.launcher.feature.appdrawer.AppLibraryUiState
import com.noor.launcher.feature.appdrawer.AppSearch
import com.noor.launcher.feature.appdrawer.LibraryMode
import com.noor.launcher.feature.home.HomeCallbacks
import com.noor.launcher.feature.home.HomeEntry
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.home.HomeUiState
import com.noor.launcher.feature.home.SkyState
import com.noor.launcher.feature.settings.SettingsPage
import com.noor.launcher.feature.settings.SettingsRoute
import com.noor.launcher.feature.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Renders NOOR's real screens on the JVM at the Hot 60 Pro's window size (1224×2720 px at
 * xxhdpi ≈ 408×907 dp). App icons are neutral sample tiles: real icons come from the phone.
 * Record: ./gradlew :app:recordRoborazziDebug — compare: ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class ScreenshotTest {

    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val hijri = JavaTimeHijriConverter()

    private val sample = listOf(
        testApp("sample.phone", "الهاتف", AppCategory.COMMUNICATION, isSystem = true),
        testApp("sample.messages", "الرسائل", AppCategory.COMMUNICATION, isSystem = true),
        testApp("sample.browser", "المتصفح", AppCategory.PRODUCTIVITY, isSystem = true),
        testApp("sample.camera", "الكاميرا", AppCategory.PHOTOS_CREATIVITY, isSystem = true),
        testApp("sample.quran", "المصحف", AppCategory.ISLAMIC),
        testApp("sample.athkar", "الأذكار", AppCategory.ISLAMIC),
        testApp("sample.maps", "الخرائط", AppCategory.NAVIGATION_TRAVEL),
        testApp("sample.calendar", "التقويم", AppCategory.PRODUCTIVITY),
        testApp("sample.mail", "البريد", AppCategory.COMMUNICATION),
        testApp("sample.photos", "الصور", AppCategory.PHOTOS_CREATIVITY),
        testApp("sample.calc", "الحاسبة", AppCategory.PRODUCTIVITY),
        testApp("sample.notes", "الملاحظات", AppCategory.PRODUCTIVITY),
        testApp("sample.music", "الموسيقى", AppCategory.ENTERTAINMENT),
        testApp("sample.bank", "البنك", AppCategory.SHOPPING_FINANCE),
        testApp("sample.store", "المتجر", AppCategory.SHOPPING_FINANCE),
        testApp("sample.health", "الصحة", AppCategory.HEALTH_EDUCATION),
        testApp("sample.chat", "دردشة", AppCategory.SOCIAL),
        testApp("sample.game", "لعبة الألغاز", AppCategory.GAMES),
    )
    private fun app(pkg: String) = sample.first { it.packageName == "sample.$pkg" }

    private fun prayerState(settings: NoorSettings, time: ZonedDateTime): PrayerState = runBlocking {
        PrayerRepository(FakeSettingsRepository(settings), FakeTimeSource(time), PrayerTimesCalculator(hijri), hijri).state.first()
    }

    private fun homeState(time: ZonedDateTime, withLocation: Boolean, onboarded: Boolean = true): HomeUiState {
        val settings = NoorSettings(
            prayer = if (withLocation) PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN) else PrayerSettings(),
            onboardingCompleted = onboarded,
        )
        val prayer = prayerState(settings, time)
        val day = (prayer as? PrayerState.Ready)?.today
        val phase = day?.let {
            SkyPhases.from(time, it[Prayer.FAJR]!!, it[Prayer.SUNRISE]!!, it[Prayer.ASR]!!, it[Prayer.MAGHRIB]!!, it[Prayer.ISHA]!!)
        } ?: SkyPhases.fromHour(time.hour)
        val instant = time.toInstant()
        var id = 1L
        return HomeUiState(
            isLoading = false,
            now = time,
            hijri = hijri.toHijri(time.toLocalDate(), 0),
            prayer = prayer,
            pages = listOf(listOf("quran", "athkar", "maps", "calendar", "mail", "photos", "calc", "notes", "music", "bank").map { HomeEntry.App(id++, app(it)) }),
            dock = listOf("phone", "messages", "browser", "camera").map { HomeEntry.App(id++, app(it)) },
            suggestions = listOf(app("quran"), app("mail"), app("maps"), app("athkar")),
            settings = settings,
            sky = SkyState(phase, MoonPhase.illumination(instant).toFloat(), MoonPhase.isWaxing(instant)),
            isDefaultHome = onboarded,
        )
    }

    private val callbacks = HomeCallbacks(
        onLaunch = { _, _ -> }, onAppLongPress = { _, _, _ -> }, onOpenFolder = {}, onOpenLibrary = {}, onOpenSearch = {},
        onVoiceSearch = {}, onCustomize = {}, onPrayerCardClick = {}, onSetLocation = {}, onClockClick = {}, onDateClick = {},
        onMakeDefault = {}, onDismissWelcome = {}, onPageCapacity = {},
    )

    @Composable
    private fun Themed(settings: NoorSettings = NoorSettings(), dark: Boolean = true, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalIconRepository provides SampleIcons, LocalAppearance provides settings.appearance) {
            NoorTheme(darkTheme = dark, islamicAccent = settings.appearance.islamicAccent, content = content)
        }
    }

    private fun cairoTime(hour: Int, minute: Int) = ZonedDateTime.of(2026, 12, 3, hour, minute, 0, 0, ZoneId.of("Africa/Cairo"))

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
        val state = homeState(cairoTime(12, 50), withLocation = true)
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

    /** The first app page, with a folder made by dropping one Islamic app on the other. */
    private fun appsPageState(): HomeUiState {
        val base = homeState(cairoTime(10, 22), withLocation = true)
        var id = 100L
        val folder = HomeEntry.Folder(id++, "إسلامي", listOf(app("quran"), app("athkar")))
        val apps = listOf("maps", "calendar", "mail", "photos", "calc", "notes", "music", "bank", "store", "health", "chat", "game")
            .map { HomeEntry.App(id++, app(it)) }
        return base.copy(pages = listOf(listOf(folder) + apps))
    }

    @Test
    fun home_apps_page() {
        val state = appsPageState()
        captureRoboImage("src/test/screenshots/home_apps_page_ar.png") { Themed(state.settings) { HomeScreen(state, callbacks, 0, initialPage = 1) } }
    }

    @Test
    fun home_edit_mode() {
        val state = appsPageState()
        captureRoboImage("src/test/screenshots/home_edit_mode_ar.png") {
            Themed(state.settings) { HomeScreen(state, callbacks, 0, editing = true, initialPage = 1) }
        }
    }

    private fun libraryState(query: String = "", mode: LibraryMode = LibraryMode.CATEGORIES) = AppLibraryUiState(
        isLoading = false,
        query = query,
        mode = mode,
        categories = AppSearch.categoryGroups(sample),
        letters = AppSearch.letterGroups(sample.sortedBy { it.label }),
        recents = listOf(app("quran"), app("mail"), app("maps"), app("bank"), app("chat")),
        results = AppSearch.search(sample, query),
        newApps = setOf(app("health").key),
        history = if (query.isEmpty()) listOf("أذكار", "خرائط") else emptyList(),
    )

    @Composable
    private fun Library(state: AppLibraryUiState) = AppLibraryScreen(
        state = state, text = state.query, onTextChange = {}, searchRequest = 0, onLaunch = { _, _ -> }, onLongPress = {},
        onModeChange = {}, onExpand = {}, onGo = {}, onWebSearch = {}, onDeleteHistory = {}, onClose = {},
    )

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

    @Test
    fun library_search() {
        captureRoboImage("src/test/screenshots/library_search_ar.png") { Themed { Library(libraryState(query = "ال")) } }
    }

    @Test
    fun library_alphabetical() {
        captureRoboImage("src/test/screenshots/library_alphabetical_ar.png") { Themed { Library(libraryState(mode = LibraryMode.ALPHABETICAL)) } }
    }

    private fun settingsViewModel(settings: NoorSettings) = SettingsViewModel(
        settingsRepository = FakeSettingsRepository(settings),
        locationRepository = LocationRepository(RuntimeEnvironment.getApplication(), Dispatchers.Unconfined),
        apps = FakeAppsRepository(sample),
        hidden = FakeHiddenAppsRepository(),
        usage = FakeUsageRepository(),
        searchHistory = FakeSearchHistoryRepository(),
        defaultHome = FakeDefaultHomeManager(isDefault = true),
    )

    private fun settingsShot(name: String, page: SettingsPage, settings: NoorSettings = NoorSettings(prayer = PrayerSettings(location = cairo))) {
        val vm = settingsViewModel(settings)
        captureRoboImage("src/test/screenshots/$name.png") {
            Themed(settings) { SettingsRoute(startPage = page, appVersion = "1.0.0-alpha02", onFinish = {}, viewModel = vm) }
        }
    }

    @Test fun settings_main() = settingsShot("settings_main_ar", SettingsPage.Main)
    @Test fun settings_prayer() = settingsShot("settings_prayer_ar", SettingsPage.Prayer)
    @Test fun settings_location() = settingsShot("settings_location_ar", SettingsPage.Location)
    @Test fun settings_privacy() = settingsShot("settings_privacy_ar", SettingsPage.Privacy)

    @Test
    fun settings_appearance_light() {
        val settings = NoorSettings()
        val vm = settingsViewModel(settings)
        captureRoboImage("src/test/screenshots/settings_appearance_light_ar.png") {
            Themed(settings, dark = false) { SettingsRoute(startPage = SettingsPage.Appearance, appVersion = "1.0.0-alpha02", onFinish = {}, viewModel = vm) }
        }
    }
}

/** Neutral sample icons (gradient tile + first letter); never real brand artwork. */
private object SampleIcons : IconRepository {
    private val cache = HashMap<Triple<AppKey, Int, IconShape>, Bitmap>()
    private val palette = listOf(
        0xFF1677FF.toInt() to 0xFF36D9FF.toInt(),
        0xFF0E7C66.toInt() to 0xFF35C29A.toInt(),
        0xFFB9852E.toInt() to 0xFFE3B45F.toInt(),
        0xFF6B4FD8.toInt() to 0xFFA48CFF.toInt(),
        0xFFD9485F.toInt() to 0xFFFF8A80.toInt(),
        0xFF2B3A55.toInt() to 0xFF5E7396.toInt(),
    )

    override fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap = cache.getOrPut(Triple(key, sizePx, shape)) { draw(key, sizePx) }
    override suspend fun load(key: AppKey, sizePx: Int, shape: IconShape): Bitmap = peek(key, sizePx, shape)

    private fun draw(key: AppKey, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (start, end) = palette[Math.floorMod(key.packageName.hashCode(), palette.size)]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), start, end, Shader.TileMode.CLAMP)
        }
        val inset = size * 0.04f
        canvas.drawRoundRect(RectF(inset, inset, size - inset, size - inset), size * 0.28f, size * 0.28f, paint)
        val letter = key.packageName.substringAfter("sample.").first().uppercaseChar().toString()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xF2FFFFFF.toInt()
            textSize = size * 0.42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(letter, size / 2f, size / 2f - (text.descent() + text.ascent()) / 2f, text)
        return bitmap
    }
}
