package com.noor.launcher.feature.settings.search

import android.content.Context
import androidx.annotation.StringRes
import com.noor.launcher.core.search.BilingualIndex
import com.noor.launcher.core.search.IndexEntry
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.settings.R
import com.noor.launcher.feature.settings.SettingsDestinations as D
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A NOOR setting that search can open. [title] is the row's own name on its page (one source for
 * both); [section] names the page it sits on, `null` for a page itself. [aliases] are other words
 * for it, in Arabic and English whatever NOOR's language.
 */
internal data class NoorSetting(
    val key: String,
    val destination: String,
    @StringRes val title: Int,
    @StringRes val section: Int?,
    val glyph: SearchGlyph,
    val aliases: List<String> = emptyList(),
)

internal object NoorSettingsIndex {
    private val appearance = R.string.settings_appearance
    private val home = R.string.settings_home
    private val gestures = R.string.settings_gestures
    private val controlCenter = R.string.settings_control_center
    private val search = R.string.settings_search
    private val prayer = R.string.settings_prayer
    private val privacy = R.string.settings_privacy
    private val performance = R.string.settings_performance
    private val about = R.string.settings_about

    val entries: List<NoorSetting> = listOf(
        NoorSetting("main", D.MAIN, R.string.settings_title, null, SearchGlyph.SETTINGS, listOf("settings", "noor settings", "اعدادات نور")),
        NoorSetting(
            "default_home", D.MAIN, R.string.settings_default_home_title, null, SearchGlyph.HOME,
            listOf("default launcher", "launcher", "لانشر", "الواجهة الافتراضية"),
        ),

        NoorSetting("appearance", D.APPEARANCE, appearance, null, SearchGlyph.APPEARANCE, listOf("appearance", "look", "شكل", "مظهر")),
        NoorSetting(
            "appearance.theme", D.APPEARANCE, R.string.appearance_theme, appearance, SearchGlyph.APPEARANCE,
            listOf("theme", "dark", "dark mode", "light", "داكن", "الوضع الداكن", "فاتح", "ليلي", "ثيم"),
        ),
        NoorSetting(
            "appearance.wallpaper", D.APPEARANCE, R.string.appearance_wallpaper, appearance, SearchGlyph.APPEARANCE,
            listOf("wallpaper", "background", "sky", "سماء", "سماء نور"),
        ),
        NoorSetting(
            "appearance.stars", D.APPEARANCE, R.string.appearance_animated_wallpaper, appearance, SearchGlyph.APPEARANCE,
            listOf("stars", "نجوم", "animated wallpaper", "خلفية متحركة"),
        ),
        NoorSetting(
            "appearance.icons", D.APPEARANCE, R.string.appearance_icons, appearance, SearchGlyph.APPEARANCE,
            listOf("icons", "icon shape", "شكل الايقونات"),
        ),
        NoorSetting(
            "appearance.icon_size", D.APPEARANCE, R.string.appearance_icon_size, appearance, SearchGlyph.APPEARANCE,
            listOf("icon size", "تكبير الايقونات", "تصغير الايقونات"),
        ),
        NoorSetting(
            "appearance.labels", D.APPEARANCE, R.string.appearance_labels, appearance, SearchGlyph.APPEARANCE,
            listOf("labels", "app names", "اسماء التطبيقات"),
        ),
        NoorSetting(
            "appearance.numbers", D.APPEARANCE, R.string.appearance_numbers_time, appearance, SearchGlyph.APPEARANCE,
            listOf("numbers", "digits", "numerals", "ارقام هندية", "ارقام عربية", "24 hour", "12 hour", "ساعة", "clock"),
        ),
        NoorSetting(
            "appearance.accent", D.APPEARANCE, R.string.appearance_accent, appearance, SearchGlyph.APPEARANCE,
            listOf("accent", "colour", "color", "gold", "ذهبي", "سماوي", "لون"),
        ),
        NoorSetting(
            "appearance.language", D.APPEARANCE, R.string.appearance_language, appearance, SearchGlyph.APPEARANCE,
            listOf("language", "لغة", "english", "انجليزي", "arabic", "عربي"),
        ),

        NoorSetting("home", D.HOME, home, null, SearchGlyph.HOME, listOf("home screen", "layout", "تخطيط")),
        NoorSetting("home.columns", D.HOME, R.string.home_columns, home, SearchGlyph.HOME, listOf("columns", "grid", "شبكة", "اعمدة")),
        NoorSetting("home.search_bar", D.HOME, R.string.home_search_bar, home, SearchGlyph.HOME, listOf("search bar")),
        NoorSetting("home.prayer_card", D.HOME, R.string.home_prayer_card, home, SearchGlyph.HOME, listOf("prayer card")),
        NoorSetting(
            "home.suggestions", D.HOME, R.string.home_suggestions, home, SearchGlyph.HOME,
            listOf("suggestions", "smart suggestions", "اقتراحات"),
        ),

        NoorSetting(
            "gestures", D.GESTURES, gestures, null, SearchGlyph.GESTURE,
            listOf("gestures", "swipe", "سحب", "ايماءات", "حركات", "اشارات", "double tap", "نقر مزدوج", "pinch", "قرص"),
        ),
        NoorSetting(
            "gestures.service", D.GESTURES, R.string.gestures_section_service, gestures, SearchGlyph.GESTURE,
            listOf("accessibility", "accessibility service", "امكانية الوصول", "lock screen", "قفل الشاشة", "notifications", "الاشعارات", "quick settings", "الاعدادات السريعة"),
        ),
        NoorSetting(
            "gestures.haptics", D.GESTURES, R.string.gestures_haptics, gestures, SearchGlyph.GESTURE,
            listOf("haptics", "vibration", "اهتزاز", "vibrate"),
        ),

        NoorSetting(
            "control_center", D.CONTROL_CENTER, controlCenter, null, SearchGlyph.CONTROL_CENTER,
            listOf("control center", "control centre", "quick settings", "toggles", "مركز التحكم", "التحكم السريع", "ازرار سريعة", "مفاتيح"),
        ),
        NoorSetting(
            "control_center.quick_apps", D.CONTROL_CENTER, R.string.cc_settings_quick_apps, controlCenter, SearchGlyph.CONTROL_CENTER,
            listOf("quick apps", "camera", "calculator", "تطبيقات سريعة", "كاميرا", "حاسبة"),
        ),
        NoorSetting(
            "control_center.media", D.CONTROL_CENTER, R.string.cc_settings_media_show, controlCenter, SearchGlyph.CONTROL_CENTER,
            listOf("media", "music", "now playing", "notification access", "وسائط", "موسيقى", "ما يشغل", "الوصول الى الاشعارات"),
        ),
        NoorSetting(
            "control_center.write_settings", D.CONTROL_CENTER, R.string.cc_settings_write, controlCenter, SearchGlyph.CONTROL_CENTER,
            listOf("brightness", "rotation", "auto rotate", "modify system settings", "سطوع", "اضاءة", "تدوير الشاشة", "تعديل اعدادات النظام"),
        ),

        NoorSetting("search", D.SEARCH, search, null, SearchGlyph.SEARCH, listOf("search", "search sources", "find", "بحث", "مصادر البحث")),
        NoorSetting(
            "search.contacts", D.SEARCH, R.string.search_source_contacts, search, SearchGlyph.CONTACT,
            listOf("contacts", "people", "contacts permission", "اسماء", "ارقام", "اذن جهات الاتصال"),
        ),
        NoorSetting(
            "search.files", D.SEARCH, R.string.search_source_files, search, SearchGlyph.DOCUMENT,
            listOf("files", "documents", "folders", "ملفات", "مستندات", "مجلدات"),
        ),
        NoorSetting(
            "search.calculator", D.SEARCH, R.string.search_source_calculator, search, SearchGlyph.CALCULATOR,
            listOf("calculator", "math", "حاسبة", "حساب"),
        ),
        NoorSetting("search.shortcuts", D.SEARCH, R.string.search_source_shortcuts, search, SearchGlyph.SHORTCUT, listOf("shortcuts", "اختصارات")),

        NoorSetting(
            "prayer", D.PRAYER, prayer, null, SearchGlyph.PRAYER,
            listOf("prayer", "prayer times", "salah", "صلاة", "اذان", "adhan", "azan", "تقويم", "calendar"),
        ),
        NoorSetting(
            "prayer.method", D.METHOD, R.string.prayer_method, prayer, SearchGlyph.PRAYER,
            listOf("calculation method", "method", "ام القرى", "umm al qura", "الهيئة المصرية", "egyptian", "رابطة العالم الاسلامي"),
        ),
        NoorSetting(
            "prayer.madhab", D.PRAYER, R.string.prayer_madhab, prayer, SearchGlyph.PRAYER,
            listOf("asr", "عصر", "hanafi", "حنفي", "شافعي", "madhab", "مذهب"),
        ),
        NoorSetting("prayer.high_latitude", D.PRAYER, R.string.prayer_high_latitude, prayer, SearchGlyph.PRAYER, listOf("high latitude")),
        NoorSetting(
            "prayer.hijri", D.PRAYER, R.string.prayer_hijri_adjust, prayer, SearchGlyph.PRAYER,
            listOf("hijri", "هجري", "hijri date", "رؤية الهلال"),
        ),
        NoorSetting(
            "prayer.offsets", D.PRAYER, R.string.prayer_offsets, prayer, SearchGlyph.PRAYER,
            listOf("mosque", "مسجد", "offsets", "تعديل المواقيت", "دقائق"),
        ),
        NoorSetting(
            "prayer.alerts", D.PRAYER_ALERTS, R.string.settings_prayer_alerts, prayer, SearchGlyph.PRAYER,
            listOf("alerts", "notifications", "adhan alert", "reminder", "تنبيهات", "تنبيه الصلاة", "اشعارات", "منبه", "تذكير"),
        ),
        NoorSetting(
            "prayer.location", D.LOCATION, R.string.location_title, prayer, SearchGlyph.LOCATION,
            listOf("location", "city", "مدينة", "gps", "موقعي", "coordinates", "احداثيات"),
        ),

        NoorSetting("privacy", D.PRIVACY, privacy, null, SearchGlyph.PRIVACY, listOf("privacy", "خصوصية", "security", "امان")),
        NoorSetting(
            "privacy.app_lock", D.PRIVACY_APP_LOCK, R.string.settings_app_lock, privacy, SearchGlyph.PRIVACY,
            listOf("app lock", "lock apps", "قفل التطبيقات", "قفل", "fingerprint", "بصمة", "pin", "رمز", "password", "كلمة سر"),
        ),
        NoorSetting(
            "privacy.hidden", D.PRIVACY_HIDDEN, R.string.privacy_hidden_apps, privacy, SearchGlyph.PRIVACY,
            listOf("hidden apps", "hide", "unhide", "اخفاء", "اظهار", "مخفية"),
        ),
        NoorSetting(
            "privacy.permissions", D.PRIVACY, R.string.settings_permissions, privacy, SearchGlyph.PRIVACY,
            listOf("permissions", "أذونات", "اذونات", "صلاحيات"),
        ),
        NoorSetting(
            "privacy.search_history", D.PRIVACY, R.string.privacy_search_history, privacy, SearchGlyph.PRIVACY,
            listOf("search history", "سجل البحث", "clear history", "مسح السجل"),
        ),
        NoorSetting(
            "privacy.usage", D.PRIVACY, R.string.privacy_usage, privacy, SearchGlyph.PRIVACY,
            listOf("usage history", "سجل الاستخدام"),
        ),

        NoorSetting(
            "backup", D.BACKUP, R.string.settings_backup, null, SearchGlyph.DOCUMENT,
            listOf(
                "backup", "back up", "restore", "transfer", "new phone", "export", "import", "move settings",
                "نسخ احتياطي", "نسخة احتياطية", "استعادة", "نقل", "هاتف جديد", "تصدير", "استيراد", "نقل الاعدادات",
            ),
        ),
        NoorSetting(
            "backup.export", D.BACKUP, R.string.backup_export, R.string.settings_backup, SearchGlyph.DOCUMENT,
            listOf("save backup", "export settings", "حفظ نسخة", "تصدير الاعدادات"),
        ),
        NoorSetting(
            "backup.import", D.BACKUP, R.string.backup_import, R.string.settings_backup, SearchGlyph.DOCUMENT,
            listOf("restore backup", "import settings", "استرجاع", "استيراد الاعدادات"),
        ),

        NoorSetting(
            "performance", D.PERFORMANCE, performance, null, SearchGlyph.PERFORMANCE,
            listOf("performance", "battery", "بطارية", "اداء", "speed", "سرعة"),
        ),
        NoorSetting(
            "performance.refresh", D.PERFORMANCE, R.string.performance_refresh, performance, SearchGlyph.PERFORMANCE,
            listOf("refresh rate", "hz", "120hz", "144hz", "هرتز", "smooth", "سلاسة"),
        ),
        NoorSetting(
            "performance.motion", D.PERFORMANCE, R.string.performance_reduce_motion, performance, SearchGlyph.PERFORMANCE,
            listOf("reduce motion", "animations", "انيميشن", "حركة"),
        ),

        NoorSetting(
            "about", D.ABOUT, R.string.settings_about, null, SearchGlyph.ABOUT,
            listOf("about", "version", "اصدار"),
        ),
        NoorSetting(
            "about.licenses", D.LICENSES, R.string.settings_licenses, about, SearchGlyph.ABOUT,
            listOf("licenses", "licences", "open source", "sources", "tanzil", "تراخيص", "مصادر", "تنزيل", "حصن المسلم"),
        ),
    )
}

/** NOOR's own settings pages and rows. Opens the page the row is on. */
@Singleton
class NoorSettingsSearchProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : SearchProvider {
    override val source = SearchSource.SETTINGS

    private val index: BilingualIndex<NoorSetting> by lazy {
        BilingualIndex(context, NoorSettingsIndex.entries.map { IndexEntry(it, it.title, it.aliases) })
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val noor = context.getString(R.string.search_noor_settings)
        return index.search(query).map { match ->
            val setting = match.item
            SearchResult(
                id = "noor-settings:${setting.key}",
                source = source,
                // Read on every search, so names follow a change of NOOR's language.
                title = context.getString(setting.title),
                subtitle = setting.section?.let { context.getString(R.string.search_noor_settings_in, context.getString(it)) } ?: noor,
                rank = match.rank,
                target = SearchTarget.NoorSettings(setting.destination),
                glyph = setting.glyph,
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface NoorSettingsSearchModule {
    @Binds @IntoSet
    fun noorSettings(impl: NoorSettingsSearchProvider): SearchProvider
}
