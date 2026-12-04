package com.noor.launcher.core.model

/** The five prayers plus sunrise (shown in timetables, never alerted as a prayer). */
enum class Prayer(val arabicName: String, val englishName: String, val isObligatoryPrayer: Boolean) {
    FAJR("الفجر", "Fajr", true),
    SUNRISE("الشروق", "Sunrise", false),
    DHUHR("الظهر", "Dhuhr", true),
    ASR("العصر", "Asr", true),
    MAGHRIB("المغرب", "Maghrib", true),
    ISHA("العشاء", "Isha", true),
    ;

    /** On Friday the noon prayer is shown as Jumu'ah. */
    fun arabicNameOn(isFriday: Boolean): String = if (this == DHUHR && isFriday) "الجمعة" else arabicName
    fun englishNameOn(isFriday: Boolean): String = if (this == DHUHR && isFriday) "Jumu'ah" else englishName
}

/**
 * Supported calculation methods. Angles/intervals are the published parameters of each
 * authority as implemented by the Adhan library (see docs/ISLAMIC_SOURCES.md).
 */
enum class PrayerMethod(val arabicLabel: String, val englishLabel: String) {
    EGYPTIAN("الهيئة المصرية العامة للمساحة", "Egyptian General Authority of Survey"),
    UMM_AL_QURA("أم القرى (مكة المكرمة)", "Umm al-Qura, Makkah"),
    MUSLIM_WORLD_LEAGUE("رابطة العالم الإسلامي", "Muslim World League"),
    KARACHI("جامعة العلوم الإسلامية بكراتشي", "University of Islamic Sciences, Karachi"),
    DUBAI("دبي (الهيئة العامة للشؤون الإسلامية)", "Dubai"),
    KUWAIT("الكويت", "Kuwait"),
    QATAR("قطر", "Qatar"),
    SINGAPORE("سنغافورة", "Singapore"),
    TURKEY("رئاسة الشؤون الدينية التركية", "Diyanet, Türkiye"),
    NORTH_AMERICA("الجمعية الإسلامية لأمريكا الشمالية (ISNA)", "ISNA, North America"),
    MOON_SIGHTING_COMMITTEE("لجنة رؤية الهلال", "Moonsighting Committee"),
    CUSTOM("مخصص (زوايا يدوية)", "Custom angles"),
}

/** Juristic method for Asr. */
enum class AsrMadhab(val arabicLabel: String, val englishLabel: String) {
    /** Shafi'i, Maliki and Hanbali: shadow length = 1× object length. */
    STANDARD("الجمهور (الشافعي، المالكي، الحنبلي)", "Standard (Shafi'i, Maliki, Hanbali)"),

    /** Hanafi: shadow length = 2× object length. */
    HANAFI("الحنفي", "Hanafi"),
}

/** Rule used where twilight never ends (high latitudes). */
enum class HighLatitudeMode(val arabicLabel: String, val englishLabel: String) {
    MIDDLE_OF_THE_NIGHT("منتصف الليل", "Middle of the night"),
    SEVENTH_OF_THE_NIGHT("سُبع الليل", "Seventh of the night"),
    TWILIGHT_ANGLE("زاوية الشفق", "Twilight angle"),
}

enum class LocationSource { GPS, CITY_LIST, MANUAL }

/** A place used for prayer times and Qibla. Coordinates in decimal degrees (WGS84). */
data class PrayerLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** IANA zone, e.g. `Africa/Cairo`. */
    val zoneId: String,
    val source: LocationSource,
) {
    init {
        require(latitude in -90.0..90.0) { "latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "longitude out of range: $longitude" }
    }
}

/** Minute offsets the user applies on top of the calculation (local mosque alignment). */
data class PrayerOffsets(
    val fajr: Int = 0,
    val sunrise: Int = 0,
    val dhuhr: Int = 0,
    val asr: Int = 0,
    val maghrib: Int = 0,
    val isha: Int = 0,
) {
    fun of(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> fajr
        Prayer.SUNRISE -> sunrise
        Prayer.DHUHR -> dhuhr
        Prayer.ASR -> asr
        Prayer.MAGHRIB -> maghrib
        Prayer.ISHA -> isha
    }

    fun with(prayer: Prayer, minutes: Int): PrayerOffsets = when (prayer) {
        Prayer.FAJR -> copy(fajr = minutes)
        Prayer.SUNRISE -> copy(sunrise = minutes)
        Prayer.DHUHR -> copy(dhuhr = minutes)
        Prayer.ASR -> copy(asr = minutes)
        Prayer.MAGHRIB -> copy(maghrib = minutes)
        Prayer.ISHA -> copy(isha = minutes)
    }
}

/** Custom method parameters, used only when [PrayerMethod.CUSTOM] is selected. */
data class CustomAngles(
    val fajrAngle: Double = 18.0,
    val ishaAngle: Double = 17.0,
    /** When > 0, Isha = Maghrib + this many minutes and [ishaAngle] is ignored. */
    val ishaIntervalMinutes: Int = 0,
)

data class PrayerAlerts(
    val enabled: Set<Prayer> = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA),
    /** 0 = alert at the prayer time only. */
    val reminderMinutesBefore: Int = 0,
    /** Master switch; alerts also need the notification permission. */
    val masterEnabled: Boolean = false,
)

data class PrayerSettings(
    /** null until the user grants location or picks a city — no fake default times. */
    val location: PrayerLocation? = null,
    /** null = recommend from the location's time zone. */
    val method: PrayerMethod? = null,
    val madhab: AsrMadhab = AsrMadhab.STANDARD,
    val highLatitudeMode: HighLatitudeMode = HighLatitudeMode.MIDDLE_OF_THE_NIGHT,
    val offsets: PrayerOffsets = PrayerOffsets(),
    val customAngles: CustomAngles = CustomAngles(),
    /** Local moon-sighting correction applied to the Umm al-Qura Hijri date (−2…+2). */
    val hijriAdjustmentDays: Int = 0,
    val alerts: PrayerAlerts = PrayerAlerts(),
)
