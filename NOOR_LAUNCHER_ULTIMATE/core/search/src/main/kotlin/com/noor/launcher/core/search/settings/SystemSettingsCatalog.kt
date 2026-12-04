package com.noor.launcher.core.search.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import com.noor.launcher.core.search.R

/**
 * A page of the phone's own Settings app. [aliases] are other words people type for it, in
 * Arabic and English whatever the phone's language: "wifi" finds "واي فاي".
 */
internal data class SystemSetting(
    val id: String,
    val action: String,
    @StringRes val title: Int,
    val aliases: List<String>,
) {
    fun intent(): Intent = Intent(action)
}

/**
 * Only public Settings actions. Some arrived after Android 10 and XOS may leave others out:
 * [SystemSettingsProvider] offers a page only when this phone can open it. Every action is also
 * declared in this module's manifest, which Android 11+ requires for that check.
 */
@SuppressLint("InlinedApi")
internal object SystemSettingsCatalog {
    val entries: List<SystemSetting> = listOf(
        SystemSetting(
            "wifi", Settings.ACTION_WIFI_SETTINGS, R.string.system_setting_wifi,
            listOf("wifi", "wlan", "wireless", "وايفاي", "انترنت", "internet"),
        ),
        SystemSetting(
            "bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, R.string.system_setting_bluetooth,
            listOf("bt", "سماعة", "سماعات", "headphones", "earbuds"),
        ),
        SystemSetting(
            "airplane", Settings.ACTION_AIRPLANE_MODE_SETTINGS, R.string.system_setting_airplane,
            listOf("flight mode", "طيران", "طياره"),
        ),
        SystemSetting(
            "data_usage", Settings.ACTION_DATA_USAGE_SETTINGS, R.string.system_setting_data_usage,
            listOf("mobile data", "بيانات الهاتف", "باقة الانترنت", "internet usage"),
        ),
        SystemSetting(
            "mobile_network", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, R.string.system_setting_mobile_network,
            listOf("sim", "شريحة", "carrier", "operator", "مشغل الشبكة", "4g", "5g", "lte", "roaming", "تجوال"),
        ),
        SystemSetting(
            "network", Settings.ACTION_WIRELESS_SETTINGS, R.string.system_setting_network,
            listOf("hotspot", "نقطة اتصال", "tethering", "مشاركة الانترنت", "شبكات"),
        ),
        SystemSetting("vpn", Settings.ACTION_VPN_SETTINGS, R.string.system_setting_vpn, listOf("في بي ان", "شبكة افتراضية")),
        SystemSetting("nfc", Settings.ACTION_NFC_SETTINGS, R.string.system_setting_nfc, listOf("contactless", "الدفع بدون تلامس")),
        SystemSetting(
            "cast", Settings.ACTION_CAST_SETTINGS, R.string.system_setting_cast,
            listOf("screen mirroring", "mirror", "عرض على التلفاز", "تلفزيون", "tv", "chromecast"),
        ),
        SystemSetting(
            "display", Settings.ACTION_DISPLAY_SETTINGS, R.string.system_setting_display,
            listOf("screen", "brightness", "سطوع", "dark mode", "الوضع الداكن", "font size", "حجم الخط", "screen timeout", "مهلة الشاشة"),
        ),
        SystemSetting(
            "night_light", Settings.ACTION_NIGHT_DISPLAY_SETTINGS, R.string.system_setting_night_light,
            listOf("eye comfort", "eye care", "راحة العين", "حماية العين", "blue light", "الضوء الازرق"),
        ),
        SystemSetting(
            "auto_rotate", Settings.ACTION_AUTO_ROTATE_SETTINGS, R.string.system_setting_auto_rotate,
            listOf("rotation", "تدوير", "دوران الشاشة"),
        ),
        SystemSetting(
            "sound", Settings.ACTION_SOUND_SETTINGS, R.string.system_setting_sound,
            listOf("volume", "مستوى الصوت", "ringtone", "نغمة", "رنين", "vibration", "اهتزاز", "silent", "صامت"),
        ),
        SystemSetting("dnd", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, R.string.system_setting_dnd, listOf("dnd", "ازعاج", "silence")),
        SystemSetting(
            "notifications", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, R.string.system_setting_notifications,
            listOf("notification", "تنبيهات", "alerts"),
        ),
        SystemSetting(
            "battery", Intent.ACTION_POWER_USAGE_SUMMARY, R.string.system_setting_battery,
            listOf("power", "طاقة", "شحن", "charging", "battery usage", "استهلاك البطارية"),
        ),
        SystemSetting(
            "battery_saver", Settings.ACTION_BATTERY_SAVER_SETTINGS, R.string.system_setting_battery_saver,
            listOf("power saving", "توفير البطارية", "low power"),
        ),
        SystemSetting(
            "storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, R.string.system_setting_storage,
            listOf("memory", "ذاكرة", "space", "مساحة", "تنظيف", "clean up"),
        ),
        SystemSetting(
            "apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, R.string.system_setting_apps,
            listOf("applications", "برامج", "app info", "uninstall", "الغاء التثبيت", "حذف تطبيق"),
        ),
        SystemSetting(
            "default_apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, R.string.system_setting_default_apps,
            listOf("افتراضي", "browser", "متصفح"),
        ),
        SystemSetting("home_app", Settings.ACTION_HOME_SETTINGS, R.string.system_setting_home_app, listOf("launcher", "لانشر", "واجهة")),
        SystemSetting(
            "location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, R.string.system_setting_location,
            listOf("gps", "جي بي اس", "تحديد الموقع"),
        ),
        SystemSetting(
            "security", Settings.ACTION_SECURITY_SETTINGS, R.string.system_setting_security,
            listOf("password", "كلمة المرور", "كلمة السر", "pin", "screen lock", "قفل الشاشة", "fingerprint", "بصمة", "face unlock", "بصمة الوجه"),
        ),
        SystemSetting(
            "privacy", Settings.ACTION_PRIVACY_SETTINGS, R.string.system_setting_privacy,
            listOf("permissions", "صلاحيات", "اذونات", "permission manager"),
        ),
        SystemSetting(
            "accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, R.string.system_setting_accessibility,
            listOf("talkback", "screen reader", "قارئ الشاشة", "magnification", "تكبير", "captions", "accessibility", "إمكانية الوصول"),
        ),
        SystemSetting(
            "language", Settings.ACTION_LOCALE_SETTINGS, R.string.system_setting_language,
            listOf("language", "لغة", "عربي", "arabic", "english", "انجليزي"),
        ),
        SystemSetting(
            "keyboard", Settings.ACTION_INPUT_METHOD_SETTINGS, R.string.system_setting_keyboard,
            listOf("كيبورد", "gboard", "typing", "كتابة", "input"),
        ),
        SystemSetting(
            "date_time", Settings.ACTION_DATE_SETTINGS, R.string.system_setting_date_time,
            listOf("time", "clock", "ساعة", "time zone", "منطقة زمنية", "توقيت"),
        ),
        SystemSetting(
            "accounts", Settings.ACTION_SYNC_SETTINGS, R.string.system_setting_accounts,
            listOf("account", "google", "جوجل", "sync", "مزامنة"),
        ),
        SystemSetting(
            "about", Settings.ACTION_DEVICE_INFO_SETTINGS, R.string.system_setting_about,
            listOf("model", "موديل", "android version", "اصدار اندرويد", "imei", "phone info", "معلومات الهاتف"),
        ),
        SystemSetting(
            "update", Settings.ACTION_SYSTEM_UPDATE_SETTINGS, R.string.system_setting_update,
            listOf("software update", "تحديث", "update"),
        ),
    )
}
