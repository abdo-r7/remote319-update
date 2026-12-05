package com.noor.launcher.core.model

/** Complete, immutable NOOR configuration. Persisted by `core:datastore`. */
data class NoorSettings(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val home: HomeSettings = HomeSettings(),
    val gestures: GestureSettings = GestureSettings(),
    val prayer: PrayerSettings = PrayerSettings(),
    val privacy: PrivacySettings = PrivacySettings(),
    val performance: PerformanceSettings = PerformanceSettings(),
    val search: SearchSettings = SearchSettings(),
    val islamic: IslamicSettings = IslamicSettings(),
    val ai: AiSettings = AiSettings(),
    val alarms: AlarmSettings = AlarmSettings(),
    val controlCenter: ControlCenterSettings = ControlCenterSettings(),
    val driving: DrivingSettings = DrivingSettings(),
    val onboardingCompleted: Boolean = false,
)

/** Preferences of the Islamic Center (Phase 5). */
data class IslamicSettings(
    /** Quran and adhkar text size, in percent of the default. */
    val quranTextScale: Int = 100,
    /** The tasbih phrase last counted (its id). */
    val tasbihPhrase: String = "subhanallah",
    /** A light tick on every tasbih count (a stronger one ends a round either way). */
    val tasbihHaptics: Boolean = true,
    /** The night screen lowers this window's brightness while it shows. */
    val nightDimScreen: Boolean = true,
) {
    companion object {
        val textScales: List<Int> = listOf(80, 90, 100, 115, 130, 150, 175)
    }
}

enum class ThemeMode { DARK, LIGHT, SYSTEM }

enum class WallpaperMode {
    /** NOOR's own dynamic scene (time-of-day sky, real moon phase). */
    NOOR_DYNAMIC,

    /** The user's system wallpaper shows through the launcher window. */
    SYSTEM,
}

enum class IconShape { SQUIRCLE, CIRCLE, ROUNDED_SQUARE, TEARDROP, SYSTEM_DEFAULT }

enum class NumeralStyle {
    /** 0123456789 */
    WESTERN,

    /** ٠١٢٣٤٥٦٧٨٩ */
    EASTERN_ARABIC,
}

/** Accent used for sacred/Islamic glyphs only. */
enum class IslamicAccent {
    /** From the NOOR Design Book (page 1 mockup). */
    SACRED_GOLD,

    /** The brief's Neon Cyan, for a fully blue interface. */
    NEON_CYAN,
}

enum class AppLanguage { SYSTEM, ARABIC, ENGLISH }

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val wallpaperMode: WallpaperMode = WallpaperMode.NOOR_DYNAMIC,
    val animatedWallpaper: Boolean = false,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val iconScalePercent: Int = 100,
    val showLabels: Boolean = true,
    val numerals: NumeralStyle = NumeralStyle.WESTERN,
    /** null = follow the system 12/24-hour setting. */
    val use24HourClock: Boolean? = null,
    val islamicAccent: IslamicAccent = IslamicAccent.SACRED_GOLD,
    val language: AppLanguage = AppLanguage.SYSTEM,
)

data class HomeSettings(
    val gridColumns: Int = 4,
    val showSearchBar: Boolean = true,
    val showPrayerCard: Boolean = true,
    val showIslamicShortcuts: Boolean = true,
    /** Adaptive Home: local, on-device suggestions from NOOR's own launch history. */
    val smartSuggestions: Boolean = true,
)

data class PrivacySettings(
    val recordUsageForSuggestions: Boolean = true,
    val keepSearchHistory: Boolean = true,
)

/**
 * Where NOOR's search looks besides the apps. Sources holding the user's own data (contacts,
 * files) start off: the user turns them on, and only then is asked for access.
 */
data class SearchSettings(
    val settings: Boolean = true,
    val calculator: Boolean = true,
    val shortcuts: Boolean = true,
    val contacts: Boolean = false,
    val files: Boolean = false,
    /** Folders the user picked for file search, as document-tree URIs. */
    val fileFolders: List<String> = emptyList(),
    /** The bundled Quran text, adhkar chapters and the Islamic Center's tools. */
    val islamic: Boolean = true,
    /** NOOR AI's commands (a surah by name, an ayah by number...) and "Ask NOOR AI" for questions. */
    val assistant: Boolean = true,
)

enum class RefreshRateMode {
    /** Leave the display mode entirely to XOS / Android. */
    SYSTEM,

    /** Ask for the highest refresh rate while NOOR is in front (up to 144 Hz on the Hot 60 Pro). */
    SMOOTH,

    /** Ask for 60 Hz while NOOR is in front. */
    BATTERY,
}

data class PerformanceSettings(
    val refreshRateMode: RefreshRateMode = RefreshRateMode.SYSTEM,
    /** Reduce motion beyond the system setting (also forced on in Battery Saver). */
    val reduceMotion: Boolean = false,
)
