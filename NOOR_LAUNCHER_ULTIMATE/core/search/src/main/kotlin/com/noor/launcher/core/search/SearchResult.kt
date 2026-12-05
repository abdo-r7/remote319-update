package com.noor.launcher.core.search

import android.content.Intent
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut

/**
 * Where a result comes from. The order is the order of the sections under the app matches, and
 * [limit] is how many rows a section shows.
 */
enum class SearchSource(val limit: Int) {
    CALCULATOR(1),
    SHORTCUTS(6),
    SETTINGS(6),
    ISLAMIC(6),
    CONTACTS(5),
    FILES(6),

    /** NOOR AI: a command it understands, or "Ask NOOR AI" for a question. */
    ASSISTANT(1),
}

/** What a result's icon shows. The UI layer maps each to one of NOOR's icons. */
enum class SearchGlyph {
    SETTINGS, APPEARANCE, HOME, GESTURE, PRAYER, LOCATION, PRIVACY, PERFORMANCE, ABOUT, SEARCH, CALCULATOR, SHORTCUT, CONTACT,
    DOCUMENT, IMAGE, MEDIA, FOLDER, QURAN, ADHKAR, TASBIH, QIBLA, CALENDAR, NIGHT, ASSISTANT, ALARM, CONTROL_CENTER, SPACES, DRIVING, TRAVEL, TASKS,
}

/** What opening a result does. */
sealed interface SearchTarget {
    /** An activity of the system or another app: a Settings page, a contact, a file. */
    data class Activity(val intent: Intent) : SearchTarget

    /** One of NOOR's own settings pages, by its stable destination id. */
    data class NoorSettings(val destination: String) : SearchTarget

    /** A page of NOOR's Islamic Center, by its destination id (an ayah, an adhkar chapter, a tool). */
    data class NoorIslamic(val destination: String) : SearchTarget

    /** An app shortcut, started by the launcher. */
    data class Shortcut(val shortcut: AppShortcut) : SearchTarget

    /** Text put on the clipboard: a calculation's result. */
    data class Copy(val text: String) : SearchTarget

    /** [query] asked of NOOR AI, in a new conversation. */
    data class NoorAi(val query: String) : SearchTarget
}

/** A second button at the end of a row, such as calling a contact. */
data class SearchAction(val kind: Kind, val target: SearchTarget) {
    enum class Kind { CALL, MESSAGE }
}

data class SearchResult(
    /** Unique among all results and the same for the same item on every search: a list key. */
    val id: String,
    val source: SearchSource,
    val title: String,
    val subtitle: String?,
    val rank: MatchRank,
    val target: SearchTarget,
    val glyph: SearchGlyph,
    /** The app a shortcut belongs to; its icon stands in until the shortcut's own icon loads. */
    val app: AppKey? = null,
    /** A picture for the row (a contact's photo), as a content URI. */
    val image: String? = null,
    val actions: List<SearchAction> = emptyList(),
)

/** One source's rows, best first. */
data class SearchSection(val source: SearchSource, val results: List<SearchResult>)

/** What the user typed, trimmed, and its [ArabicText.normalize]d form for matching. */
class SearchQuery(raw: String) {
    val text: String = raw.trim()
    val normalized: String = ArabicText.normalize(raw)
    val isBlank: Boolean get() = normalized.isEmpty()
}
