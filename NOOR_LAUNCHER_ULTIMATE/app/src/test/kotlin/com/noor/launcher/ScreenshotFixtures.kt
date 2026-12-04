package com.noor.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.theme.NoorTheme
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
import com.noor.launcher.feature.home.HomeUiState
import com.noor.launcher.feature.home.SkyState
import com.noor.launcher.feature.settings.SettingsViewModel
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment

/**
 * Shared data for the screenshot tests: sample apps (neutral tiles, never real brand artwork),
 * real prayer times for Cairo, and the screens' states. All times are on 3 December 2026.
 */
internal object Shots {
    val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val hijri = JavaTimeHijriConverter()

    val sample: List<LauncherApp> = listOf(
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

    /** The same apps with English labels, for the English screenshots. */
    val sampleEnglish: List<LauncherApp> = sample.map {
        testApp(it.packageName, englishLabels.getValue(it.packageName.removePrefix("sample.")), it.category, isSystem = it.isSystemApp)
    }

    private val englishLabels get() = mapOf(
        "phone" to "Phone", "messages" to "Messages", "browser" to "Browser", "camera" to "Camera",
        "quran" to "Quran", "athkar" to "Athkar", "maps" to "Maps", "calendar" to "Calendar", "mail" to "Mail",
        "photos" to "Photos", "calc" to "Calculator", "notes" to "Notes", "music" to "Music", "bank" to "Bank",
        "store" to "Store", "health" to "Health", "chat" to "Chat", "game" to "Puzzle Game",
    )

    fun app(pkg: String, apps: List<LauncherApp> = sample) = apps.first { it.packageName == "sample.$pkg" }

    fun cairoTime(hour: Int, minute: Int): ZonedDateTime = ZonedDateTime.of(2026, 12, 3, hour, minute, 0, 0, ZoneId.of("Africa/Cairo"))

    private fun prayerState(settings: NoorSettings, time: ZonedDateTime): PrayerState = runBlocking {
        PrayerRepository(FakeSettingsRepository(settings), FakeTimeSource(time), PrayerTimesCalculator(hijri), hijri).state.first()
    }

    fun homeState(
        time: ZonedDateTime,
        withLocation: Boolean,
        onboarded: Boolean = true,
        apps: List<LauncherApp> = sample,
        settings: NoorSettings = NoorSettings(),
    ): HomeUiState {
        val withPrayer = settings.copy(
            prayer = if (withLocation) PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN) else PrayerSettings(),
            onboardingCompleted = onboarded,
        )
        val prayer = prayerState(withPrayer, time)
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
            pages = listOf(
                listOf("quran", "athkar", "maps", "calendar", "mail", "photos", "calc", "notes", "music", "bank")
                    .map { HomeEntry.App(id++, app(it, apps)) },
            ),
            dock = listOf("phone", "messages", "browser", "camera").map { HomeEntry.App(id++, app(it, apps)) },
            suggestions = listOf(app("quran", apps), app("mail", apps), app("maps", apps), app("athkar", apps)),
            settings = withPrayer,
            sky = SkyState(phase, MoonPhase.illumination(instant).toFloat(), MoonPhase.isWaxing(instant)),
            isDefaultHome = onboarded,
        )
    }

    /** The first app page, with a folder made by dropping one Islamic app on the other. */
    fun appsPageState(apps: List<LauncherApp> = sample, folderTitle: String = "إسلامي"): HomeUiState {
        val base = homeState(cairoTime(10, 22), withLocation = true, apps = apps)
        var id = 100L
        val folder = HomeEntry.Folder(id++, folderTitle, listOf(app("quran", apps), app("athkar", apps)))
        val rest = listOf("maps", "calendar", "mail", "photos", "calc", "notes", "music", "bank", "store", "health", "chat", "game")
            .map { HomeEntry.App(id++, app(it, apps)) }
        return base.copy(pages = listOf(listOf(folder) + rest))
    }

    val callbacks = HomeCallbacks(
        onLaunch = { _, _ -> }, onAppLongPress = { _, _, _ -> }, onOpenFolder = {}, onOpenLibrary = {}, onOpenSearch = {},
        onVoiceSearch = {}, onCustomize = {}, onPrayerCardClick = {}, onSetLocation = {}, onClockClick = {}, onDateClick = {},
        onMakeDefault = {}, onDismissWelcome = {}, onPageCapacity = {},
    )

    fun libraryState(
        query: String = "",
        mode: LibraryMode = LibraryMode.CATEGORIES,
        apps: List<LauncherApp> = sample,
        history: List<String> = listOf("أذكار", "خرائط"),
    ) = AppLibraryUiState(
        isLoading = false,
        query = query,
        mode = mode,
        categories = AppSearch.categoryGroups(apps),
        letters = AppSearch.letterGroups(apps.sortedBy { it.label }),
        recents = listOf(app("quran", apps), app("mail", apps), app("maps", apps), app("bank", apps), app("chat", apps)),
        results = AppSearch.search(apps, query),
        newApps = setOf(app("health", apps).key),
        history = if (query.isEmpty()) history else emptyList(),
    )

    fun settingsViewModel(settings: NoorSettings) = SettingsViewModel(
        settingsRepository = FakeSettingsRepository(settings),
        locationRepository = LocationRepository(RuntimeEnvironment.getApplication(), Dispatchers.Unconfined),
        apps = FakeAppsRepository(sample),
        hidden = FakeHiddenAppsRepository(),
        usage = FakeUsageRepository(),
        searchHistory = FakeSearchHistoryRepository(),
        defaultHome = FakeDefaultHomeManager(isDefault = true),
    )

    const val VERSION = "1.0.0-alpha03"
}

@Composable
internal fun Themed(
    settings: NoorSettings = NoorSettings(),
    dark: Boolean = true,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalIconRepository provides SampleIcons, LocalAppearance provides settings.appearance) {
        NoorTheme(darkTheme = dark, islamicAccent = settings.appearance.islamicAccent, reduceMotion = reduceMotion, content = content)
    }
}

@Composable
internal fun Library(state: AppLibraryUiState) = AppLibraryScreen(
    state = state, text = state.query, onTextChange = {}, searchRequest = 0, onLaunch = { _, _ -> }, onLongPress = {},
    onModeChange = {}, onExpand = {}, onGo = {}, onWebSearch = {}, onDeleteHistory = {}, onClose = {},
)

/** Neutral sample icons (gradient tile + first letter); never real brand artwork. */
internal object SampleIcons : IconRepository {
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
