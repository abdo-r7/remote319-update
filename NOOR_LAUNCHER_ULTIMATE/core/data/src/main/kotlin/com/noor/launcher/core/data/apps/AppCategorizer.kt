package com.noor.launcher.core.data.apps

import android.content.pm.ApplicationInfo
import com.noor.launcher.core.model.AppCategory

/**
 * Automatic App Library categories.
 *
 * Order of evidence: (1) the developer-declared `ApplicationInfo.category`, (2) well-known
 * package names, (3) keywords in the package name or label. A per-app choice stored in
 * `app_overrides` wins over all three (applied by AppsRepository; the screen to change it comes
 * with Phase 3, App Library & Search).
 */
object AppCategorizer {

    fun categorize(packageName: String, declaredCategory: Int, label: String, isSystem: Boolean): AppCategory {
        knownPackages[packageName]?.let { return it }
        fromDeclared(declaredCategory)?.let { return it }
        val haystack = "$packageName ${label.lowercase()}"
        keywordRules.firstOrNull { (words, _) -> words.any { haystack.contains(it) } }?.let { return it.second }
        return if (isSystem) AppCategory.SYSTEM else AppCategory.OTHER
    }

    private fun fromDeclared(category: Int): AppCategory? = when (category) {
        ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> AppCategory.ENTERTAINMENT
        ApplicationInfo.CATEGORY_IMAGE -> AppCategory.PHOTOS_CREATIVITY
        ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
        ApplicationInfo.CATEGORY_NEWS -> AppCategory.NEWS_READING
        ApplicationInfo.CATEGORY_MAPS -> AppCategory.NAVIGATION_TRAVEL
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> AppCategory.SYSTEM
        else -> null
    }

    private val knownPackages: Map<String, AppCategory> = buildMap {
        listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.facebook.orca", "com.viber.voip", "com.skype.raider", "com.google.android.apps.messaging",
            "com.google.android.dialer", "com.android.dialer", "com.google.android.gm", "com.microsoft.teams",
            "us.zoom.videomeetings", "com.imo.android.imoim", "com.google.android.apps.tachyon",
            "com.transsion.message", "com.android.mms", "com.android.contacts", "com.google.android.contacts",
        ).forEach { put(it, AppCategory.COMMUNICATION) }
        listOf(
            "com.facebook.katana", "com.instagram.android", "com.twitter.android", "com.zhiliaoapp.musically",
            "com.snapchat.android", "com.linkedin.android", "com.reddit.frontpage", "com.pinterest",
            "com.facebook.lite", "com.instagram.barcelona",
        ).forEach { put(it, AppCategory.SOCIAL) }
        listOf(
            "com.google.android.youtube", "com.netflix.mediaclient", "com.spotify.music", "com.anghami",
            "com.shahid.mbc", "com.google.android.apps.youtube.music", "com.amazon.avod.thirdpartyclient",
            "tv.twitch.android.app", "com.watchit.vod",
        ).forEach { put(it, AppCategory.ENTERTAINMENT) }
        listOf(
            "com.google.android.apps.photos", "com.android.camera", "com.android.camera2",
            "com.google.android.GoogleCamera", "com.transsion.camera", "com.canva.editor", "com.adobe.lrmobile",
            "com.picsart.studio", "com.lemon.lvoverseas", "com.transsion.gallery",
        ).forEach { put(it, AppCategory.PHOTOS_CREATIVITY) }
        listOf(
            "com.google.android.apps.maps", "com.waze", "com.ubercab", "com.careem.acma", "com.booking",
            "com.airbnb.android", "com.didiglobal.passenger",
        ).forEach { put(it, AppCategory.NAVIGATION_TRAVEL) }
        listOf(
            "com.android.settings", "com.android.vending", "com.google.android.documentsui",
            "com.google.android.apps.nbu.files", "com.transsion.filemanagerx", "com.android.stk",
            "com.transsion.phonemaster", "com.google.android.packageinstaller",
        ).forEach { put(it, AppCategory.SYSTEM) }
        listOf(
            "com.google.android.calculator", "com.android.calculator2", "com.google.android.calendar",
            "com.google.android.deskclock", "com.android.deskclock", "com.google.android.keep",
            "com.google.android.apps.docs", "com.microsoft.office.outlook", "com.microsoft.office.officehubrow",
            "com.google.android.apps.translate", "com.transsion.calculator", "com.transsion.notebook",
        ).forEach { put(it, AppCategory.PRODUCTIVITY) }
    }

    private val keywordRules: List<Pair<List<String>, AppCategory>> = listOf(
        listOf("quran", "qibla", "azan", "athan", "adhan", "prayer", "muslim", "islam", "hadith", "salah", "zikr", "dhikr",
            "قرآن", "قران", "صلاة", "أذان", "اذان", "قبلة", "اذكار", "أذكار", "مصحف", "حديث") to AppCategory.ISLAMIC,
        listOf("whatsapp", "telegram", "messenger", "message", "sms", "mms", "dialer", "contacts", "mail", "chat", "call") to
            AppCategory.COMMUNICATION,
        listOf("game", "games", "play.games", "unity", "puzzle", "racing", "chess") to AppCategory.GAMES,
        listOf("camera", "gallery", "photo", "video.editor", "editor", "draw", "paint", "scanner") to AppCategory.PHOTOS_CREATIVITY,
        listOf("music", "video", "player", "tv", "movie", "radio", "podcast", "stream") to AppCategory.ENTERTAINMENT,
        listOf("bank", "wallet", "pay", "finance", "money", "shop", "store", "market", "amazon", "noon", "jumia", "talabat") to
            AppCategory.SHOPPING_FINANCE,
        listOf("map", "navigation", "taxi", "ride", "travel", "flight", "hotel", "transit") to AppCategory.NAVIGATION_TRAVEL,
        listOf("news", "reader", "book", "kindle", "dictionary", "wiki") to AppCategory.NEWS_READING,
        listOf("health", "fitness", "step", "doctor", "medical", "learn", "school", "course", "education", "duolingo") to
            AppCategory.HEALTH_EDUCATION,
        listOf("calculator", "calendar", "clock", "notes", "note", "docs", "office", "pdf", "translate", "todo", "task", "recorder") to
            AppCategory.PRODUCTIVITY,
        listOf("settings", "launcher", "filemanager", "files", "security", "cleaner", "backup", "update", "theme") to AppCategory.SYSTEM,
    )
}
