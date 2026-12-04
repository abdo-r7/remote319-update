package com.noor.launcher.core.model

/**
 * App Library categories. The Arabic label is the primary UI label (Arabic-first);
 * English labels come from resources in the UI layer.
 */
enum class AppCategory(val arabicLabel: String, val englishLabel: String) {
    COMMUNICATION("التواصل", "Communication"),
    SOCIAL("الشبكات الاجتماعية", "Social"),
    ENTERTAINMENT("الترفيه", "Entertainment"),
    GAMES("الألعاب", "Games"),
    ISLAMIC("إسلامي", "Islamic"),
    PRODUCTIVITY("الأدوات والإنتاجية", "Tools & Productivity"),
    PHOTOS_CREATIVITY("الصور والإبداع", "Photos & Creativity"),
    NAVIGATION_TRAVEL("الخرائط والسفر", "Maps & Travel"),
    SHOPPING_FINANCE("التسوق والمال", "Shopping & Finance"),
    NEWS_READING("الأخبار والقراءة", "News & Reading"),
    HEALTH_EDUCATION("الصحة والتعليم", "Health & Learning"),
    SYSTEM("النظام", "System"),
    OTHER("أخرى", "Other"),
}
