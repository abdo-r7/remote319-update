package com.noor.launcher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.noor.launcher.core.common.text.BidiText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.performance.StartupSummary
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.designsystem.wallpaper.SkyPhases
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.SearchSettings
import com.noor.launcher.core.search.SearchAction
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSection
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.search.contacts.Contact
import com.noor.launcher.core.search.contacts.ContactsDirectory
import com.noor.launcher.core.search.files.SearchFolders
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeGestureService
import com.noor.launcher.core.testing.FakeStartupHistory
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalIconRepository
import com.noor.launcher.feature.appdrawer.AppLibraryScreen
import com.noor.launcher.feature.appdrawer.AppLibraryUiState
import com.noor.launcher.feature.appdrawer.AppSearch
import com.noor.launcher.feature.appdrawer.LibraryMode
import com.noor.launcher.feature.appdrawer.SearchBlock
import com.noor.launcher.feature.home.HomeCallbacks
import com.noor.launcher.feature.home.HomeEntry
import com.noor.launcher.feature.home.HomeUiState
import com.noor.launcher.feature.home.SkyState
import com.noor.launcher.feature.settings.SettingsViewModel
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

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
        onVoiceSearch = {}, onGesture = {}, onPrayerCardClick = {}, onSetLocation = {}, onClockClick = {}, onDateClick = {},
        onMakeDefault = {}, onDismissWelcome = {}, onPageCapacity = {},
    )

    /**
     * The library; with a [query], the apps it finds, then [others] (blocks from the other
     * sources) in the order given. [leading] blocks go before the apps, as when they matched better.
     */
    fun libraryState(
        query: String = "",
        mode: LibraryMode = LibraryMode.CATEGORIES,
        apps: List<LauncherApp> = sample,
        history: List<String> = listOf("أذكار", "خرائط"),
        leading: List<SearchBlock> = emptyList(),
        others: List<SearchBlock> = emptyList(),
    ): AppLibraryUiState {
        val results = AppSearch.search(apps, query)
        val appsBlock = if (results.isEmpty()) emptyList() else listOf(SearchBlock.Apps(results))
        return AppLibraryUiState(
            isLoading = false,
            query = query,
            mode = mode,
            categories = AppSearch.categoryGroups(apps),
            letters = AppSearch.letterGroups(apps.sortedBy { it.label }),
            recents = listOf(app("quran", apps), app("mail", apps), app("maps", apps), app("bank", apps), app("chat", apps)),
            results = results,
            searchBlocks = if (query.isEmpty()) emptyList() else leading + appsBlock + others,
            newApps = setOf(app("health", apps).key),
            history = if (query.isEmpty()) history else emptyList(),
        )
    }

    /** A result row of another source, as the providers build them. */
    fun result(
        source: SearchSource,
        title: String,
        subtitle: String?,
        glyph: SearchGlyph,
        target: SearchTarget = SearchTarget.Copy(title),
        app: AppKey? = null,
        actions: List<SearchAction> = emptyList(),
    ) = SearchResult("${source.name}:$title", source, title, subtitle, MatchRank.PREFIX, target, glyph, app = app, actions = actions)

    fun contact(name: String, number: String) = result(
        SearchSource.CONTACTS, name, BidiText.ltr(number), SearchGlyph.CONTACT,
        actions = listOf(
            SearchAction(SearchAction.Kind.CALL, SearchTarget.Copy(number)),
            SearchAction(SearchAction.Kind.MESSAGE, SearchTarget.Copy(number)),
        ),
    )

    fun shortcut(appPkg: String, id: String, label: String, apps: List<LauncherApp> = sample): SearchResult {
        val owner = app(appPkg, apps)
        val shortcut = AppShortcut(owner.packageName, id, 0, owner.key.className, label, null)
        return result(SearchSource.SHORTCUTS, label, owner.label, SearchGlyph.SHORTCUT, SearchTarget.Shortcut(shortcut), app = owner.key)
    }

    fun section(source: SearchSource, vararg results: SearchResult) = SearchBlock.Section(SearchSection(source, results.toList()))

    /** Settings with no contacts permission given, and [readableFolders] that NOOR may read. */
    fun settingsViewModel(
        settings: NoorSettings,
        readableFolders: List<String> = emptyList(),
        gestureServiceOn: Boolean = false,
        startups: StartupSummary = StartupSummary(supported = true),
    ): SettingsViewModel {
        val context = RuntimeEnvironment.getApplication()
        readableFolders.forEach { context.contentResolver.takePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return SettingsViewModel(
            settingsRepository = FakeSettingsRepository(settings),
            locationRepository = LocationRepository(context, Dispatchers.Unconfined),
            apps = FakeAppsRepository(sample),
            hidden = FakeHiddenAppsRepository(),
            defaultHome = FakeDefaultHomeManager(isDefault = true),
            contactsDirectory = NoContacts,
            searchFolders = SearchFolders(context, Dispatchers.Unconfined),
            gestureService = FakeGestureService(gestureServiceOn),
            startupHistory = FakeStartupHistory(startups),
            io = Dispatchers.Unconfined,
        )
    }

    private object NoContacts : ContactsDirectory {
        override fun canRead() = false
        override suspend fun contacts(): List<Contact> = emptyList()
        override fun forget() = Unit
    }

    const val VERSION = "1.0.0-alpha12"
}

/** Search screens shared by several screenshot classes. */
internal object Searches {
    val documents: String = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Documents").toString()

    /** Contacts off (never allowed), files on with one folder: a typical setup. */
    val settings = NoorSettings(search = SearchSettings(files = true, fileFolders = listOf(documents)))

    fun notes(english: Boolean = false): AppLibraryUiState = if (english) {
        Shots.libraryState(
            query = "note",
            apps = Shots.sampleEnglish,
            others = listOf(
                Shots.section(
                    SearchSource.SHORTCUTS,
                    Shots.shortcut("notes", "new", "New note", Shots.sampleEnglish),
                    Shots.shortcut("notes", "voice", "Voice note", Shots.sampleEnglish),
                ),
                Shots.section(
                    SearchSource.FILES,
                    Shots.result(SearchSource.FILES, "Meeting notes.docx", "Documents › Work", SearchGlyph.DOCUMENT),
                    Shots.result(SearchSource.FILES, "Lesson notes.pdf", "Documents", SearchGlyph.DOCUMENT),
                ),
            ),
        )
    } else {
        Shots.libraryState(
            query = "ملاحظ",
            others = listOf(
                Shots.section(SearchSource.SHORTCUTS, Shots.shortcut("notes", "new", "ملاحظة جديدة"), Shots.shortcut("notes", "voice", "ملاحظة صوتية")),
                Shots.section(
                    SearchSource.FILES,
                    Shots.result(SearchSource.FILES, "ملاحظات الاجتماع.docx", "Documents › العمل", SearchGlyph.DOCUMENT),
                    Shots.result(SearchSource.FILES, "ملاحظات الدرس.pdf", "Documents", SearchGlyph.DOCUMENT),
                ),
            ),
        )
    }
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

    // Keyed by label too: the same shortcut in Arabic and English draws its own initial, whichever
    // screenshot runs first in this JVM.
    private val shortcuts = HashMap<Triple<String, String, Int>, Bitmap>()

    override fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap = cache.getOrPut(Triple(key, sizePx, shape)) {
        draw(key.packageName, key.packageName.substringAfter("sample.").first(), sizePx, round = false)
    }
    override suspend fun load(key: AppKey, sizePx: Int, shape: IconShape): Bitmap = peek(key, sizePx, shape)

    override fun peekShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap = shortcuts.getOrPut(Triple(shortcut.key, shortcut.shortLabel, sizePx)) {
        draw(shortcut.packageName, shortcut.shortLabel.first(), sizePx, round = true)
    }
    override suspend fun loadShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap = peekShortcut(shortcut, sizePx)

    private fun draw(packageName: String, initial: Char, size: Int, round: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (start, end) = palette[Math.floorMod(packageName.hashCode(), palette.size)]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), start, end, Shader.TileMode.CLAMP)
        }
        val inset = size * 0.04f
        val corner = if (round) size / 2f else size * 0.28f
        canvas.drawRoundRect(RectF(inset, inset, size - inset, size - inset), corner, corner, paint)
        val letter = initial.uppercaseChar().toString()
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

/** The bundled Islamic texts, read from the source tree as the APK reads its assets. */
internal object DiskAssets : IslamicAssets {
    private val dir: File by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        File(root, "core/data/src/main/assets/islamic")
    }

    override fun read(name: String): String = File(dir, name).readText()
}
