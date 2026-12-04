package com.noor.launcher.core.ai.local

import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.model.LauncherApp

/**
 * Finds the installed app a name means: its label ("WhatsApp", "الكاميرا"), the name Arabic
 * speakers use for a well-known app whose label is in Latin letters ("واتساب", "يوتيوب"), or its
 * package name. The best matches come back, more than one only when they are equally good; none
 * when nothing installed fits.
 */
object AppMatcher {

    fun match(name: String, apps: List<LauncherApp>): List<LauncherApp> {
        val query = ArabicText.normalize(name).trim()
        if (query.isEmpty()) return emptyList()
        val names = buildList {
            add(query)
            addAll(ALIASES[query].orEmpty())
            ALIASES[withoutArticle(query)]?.let(::addAll)
        }.distinct()
        val scored = apps.map { app -> app to names.maxOf { score(app, it) } }.filter { it.second > 0 }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == best }.map { it.first }.sortedWith(compareBy({ it.isWorkProfile }, { it.label }))
    }

    private fun score(app: LauncherApp, name: String): Int {
        if ('.' in name) return if (app.packageName == name) EXACT else 0
        val label = app.searchKey
        val compact = name.replace(" ", "")
        return when {
            label == name -> EXACT
            label.replace(" ", "") == compact -> EXACT - 1
            withoutArticle(label) == withoutArticle(name) -> EXACT - 2
            label.startsWith("$name ") || label.startsWith(name) && name.length >= 3 -> 70
            label.split(' ').any { it.startsWith(name) } && name.length >= 3 -> 60
            name.length >= 4 && label.contains(name) -> 40
            name.length >= 4 && name.all { it in 'a'..'z' || it == ' ' } && app.packageName.lowercase().contains(compact) -> 30
            else -> 0
        }
    }

    private fun withoutArticle(name: String): String =
        if (name.length > 3 && name.startsWith("ال")) name.substring(2) else name

    private const val EXACT = 100

    private fun aliases(vararg pairs: Pair<List<String>, List<String>>): Map<String, List<String>> = buildMap {
        for ((names, targets) in pairs) {
            for (name in names) {
                val key = ArabicText.normalize(name)
                put(key, (get(key).orEmpty() + targets).distinct())
            }
        }
    }

    /** Arabic names of apps whose labels are usually in Latin letters, with their package names. */
    private val ALIASES: Map<String, List<String>> = aliases(
        listOf("واتساب", "واتس اب", "واتس آب", "واتس", "الواتس", "الواتساب") to listOf("whatsapp", "com.whatsapp"),
        listOf("واتساب بزنس", "واتساب الأعمال") to listOf("whatsapp business", "com.whatsapp.w4b"),
        listOf("يوتيوب", "اليوتيوب") to listOf("youtube", "com.google.android.youtube"),
        listOf("يوتيوب ميوزك", "يوتيوب موسيقى") to listOf("youtube music", "com.google.android.apps.youtube.music"),
        listOf("فيسبوك", "فيس بوك", "فيس", "الفيس") to listOf("facebook", "com.facebook.katana"),
        listOf("ماسنجر", "مسنجر") to listOf("messenger", "com.facebook.orca"),
        listOf("انستقرام", "انستجرام", "انستغرام", "انستا") to listOf("instagram", "com.instagram.android"),
        listOf("تويتر", "اكس", "إكس") to listOf("twitter", "x", "com.twitter.android"),
        listOf("تيك توك", "تيكتوك", "التيك توك") to listOf("tiktok", "com.zhiliaoapp.musically"),
        listOf("سناب", "سناب شات", "سنابشات") to listOf("snapchat", "com.snapchat.android"),
        listOf("تيليجرام", "تلجرام", "تلغرام", "تليجرام", "تيليغرام") to listOf("telegram", "org.telegram.messenger"),
        listOf("جيميل", "جي ميل", "البريد", "الإيميل", "الايميل") to listOf("gmail", "email", "mail", "com.google.android.gm"),
        listOf("خرائط", "الخرائط", "خرائط جوجل", "جوجل ماب", "جوجل مابس") to listOf("maps", "com.google.android.apps.maps"),
        listOf("كروم", "جوجل كروم", "المتصفح") to listOf("chrome", "browser", "com.android.chrome"),
        listOf("جوجل") to listOf("google", "com.google.android.googlequicksearchbox"),
        listOf("المتجر", "متجر بلاي", "بلاي ستور", "جوجل بلاي", "متجر جوجل") to listOf("play store", "com.android.vending"),
        listOf("الكاميرا", "كاميرا") to listOf("camera"),
        listOf("الهاتف", "التليفون", "التلفون", "الاتصال", "الاتصالات", "المكالمات") to listOf("phone", "dialer", "com.google.android.dialer"),
        listOf("الرسائل", "رسائل", "الرسايل") to listOf("messages", "messaging", "com.google.android.apps.messaging"),
        listOf("جهات الاتصال", "الأسماء", "الاسماء") to listOf("contacts", "com.google.android.contacts"),
        listOf("الإعدادات", "الاعدادات", "إعدادات الهاتف", "اعدادات الجهاز", "الضبط") to listOf("settings", "com.android.settings"),
        listOf("المعرض", "الصور", "الاستوديو", "الاستديو", "صور جوجل") to listOf("gallery", "photos", "com.google.android.apps.photos"),
        listOf("الساعة", "المنبه", "المنبّه", "المنبهات") to listOf("clock", "com.google.android.deskclock"),
        listOf("الحاسبة", "الآلة الحاسبة", "الحاسبه") to listOf("calculator", "com.google.android.calculator"),
        listOf("التقويم", "الأجندة", "الاجنده", "الرزنامة") to listOf("calendar", "com.google.android.calendar"),
        listOf("الملفات", "مدير الملفات", "ملفاتي") to listOf("files", "file manager", "com.google.android.apps.nbu.files"),
        listOf("درايف", "جوجل درايف") to listOf("drive", "com.google.android.apps.docs"),
        listOf("الملاحظات", "ملاحظات", "كيب") to listOf("notes", "keep", "com.google.android.keep"),
        listOf("المسجل", "مسجل الصوت", "التسجيل") to listOf("recorder", "sound recorder"),
        listOf("الموسيقى", "الأغاني", "الاغاني", "مشغل الموسيقى") to listOf("music"),
        listOf("الراديو", "الإذاعة") to listOf("radio"),
        listOf("الطقس") to listOf("weather"),
        listOf("نتفليكس", "نتفلكس") to listOf("netflix", "com.netflix.mediaclient"),
        listOf("سبوتيفاي", "سبوتفاي", "سبوتيفي") to listOf("spotify", "com.spotify.music"),
        listOf("أنغامي", "انغامي") to listOf("anghami"),
        listOf("شاهد") to listOf("shahid"),
        listOf("زووم", "زوم") to listOf("zoom", "us.zoom.videomeetings"),
        listOf("تيمز", "مايكروسوفت تيمز") to listOf("teams", "com.microsoft.teams"),
        listOf("لينكدإن", "لينكد إن", "لينكدان") to listOf("linkedin", "com.linkedin.android"),
        listOf("تروكولر", "ترو كولر") to listOf("truecaller", "com.truecaller"),
        listOf("أوبر", "اوبر") to listOf("uber", "com.ubercab"),
        listOf("كريم") to listOf("careem"),
        listOf("طلبات") to listOf("talabat"),
        listOf("أمازون", "امازون") to listOf("amazon"),
        listOf("نون") to listOf("noon"),
        listOf("انستاباي", "إنستاباي") to listOf("instapay"),
    )
}
