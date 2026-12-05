package com.noor.launcher.core.ai.answer

import org.json.JSONArray
import org.json.JSONObject

/**
 * What NOOR AI shows under a reply: what it found, quoted exactly from its source. Stored with the
 * message ([AnswerCodec]) so a conversation reads the same when it is opened again.
 */
sealed interface AnswerCard {
    /** Ayahs [from]..[to] of [surah], each verbatim from the bundled Tanzil text. */
    data class Ayahs(
        val surah: Int,
        val surahName: String,
        val from: Int,
        val to: Int,
        val texts: List<String>,
        /** Ayahs of the request after [to], left for the mushaf. */
        val more: Int = 0,
    ) : AnswerCard

    data class SurahInfo(
        val surah: Int,
        val arabicName: String,
        val latinName: String,
        val englishName: String,
        val ayahCount: Int,
        val meccan: Boolean,
        val revelationOrder: Int,
        val juz: Int,
        val page: Int,
    ) : AnswerCard

    /** Ayahs containing [query]; [total] found, the first of them in [hits]. */
    data class QuranHits(val query: String, val hits: List<Hit>, val total: Int) : AnswerCard {
        data class Hit(val surah: Int, val ayah: Int, val surahName: String, val text: String)
    }

    /** A chapter of Hisn al-Muslim: its first adhkar, verbatim, and how many more it has. */
    data class Adhkar(val chapterId: Int, val title: String, val items: List<Item>, val more: Int) : AnswerCard {
        data class Item(val number: Int, val repeat: Int, val text: String)
    }

    /** A day's prayer times, formatted when the answer was given. */
    data class PrayerTimes(val place: String, val day: String, val rows: List<Row>) : AnswerCard {
        data class Row(val name: String, val time: String, val next: Boolean, val passed: Boolean)
    }

    /** Apps to choose from; [App.key] is an AppKey in its flattened form. */
    data class Apps(val apps: List<App>) : AnswerCard {
        data class App(val key: String, val label: String)
    }

    /** Tasks as they were; the screen shows them live and lets the user tick them. */
    data class Tasks(val tasks: List<Task>) : AnswerCard {
        data class Task(val id: Long, val title: String, val done: Boolean)
    }

    /** Smart Tools the user hasn't added, each with an Add button ([AnswerAction.Target.AddTool]). */
    data class Tools(val tools: List<Tool>) : AnswerCard {
        data class Tool(val kind: String, val title: String, val description: String)
    }
}

/** A button under a reply: [label], in the language of the reply, and where it goes. */
data class AnswerAction(val label: String, val target: Target) {
    sealed interface Target {
        /** The Islamic Center at a page ([destination] from AssistantDestinations; null: its hub). */
        data class Islamic(val destination: String?) : Target

        /** NOOR's settings at [page] (a SettingsDestinations id; null: the main page). */
        data class Settings(val page: String?) : Target

        /** NOOR's spaces at [space] (a NoorSpace id, such as driving mode; null: their hub). */
        data class Space(val space: String?) : Target

        data object SmartTools : Target
        data object AppLibrary : Target

        /** NOOR's search with [query] typed in. */
        data class Search(val query: String) : Target

        data object AiSettings : Target

        /** [key]: an AppKey in its flattened form. */
        data class LaunchApp(val key: String) : Target

        /** Adds the NOOR widget [kind] (a NoorWidgetKind id) to Smart Tools. */
        data class AddTool(val kind: String) : Target

        /** Sends [text] as the user's next message: a suggestion. */
        data class Ask(val text: String) : Target
    }
}

/**
 * NOOR's own reply, made on the phone.
 *
 * @property perform done as the reply appears: the app or page that was asked for.
 * @property context what the online assistant reads for this turn, if the conversation goes on
 *   there: what was shown or done, in a few words, so it can follow on from it.
 */
data class LocalAnswer(
    val text: String,
    val cards: List<AnswerCard> = emptyList(),
    val actions: List<AnswerAction> = emptyList(),
    val perform: AnswerAction.Target? = null,
    val context: String = text,
)

/** Cards and actions as JSON, for the conversation store. Unknown entries are skipped on reading. */
object AnswerCodec {

    fun encode(cards: List<AnswerCard>, actions: List<AnswerAction>): String? {
        if (cards.isEmpty() && actions.isEmpty()) return null
        return JSONObject()
            .put("cards", JSONArray().apply { cards.forEach { put(card(it)) } })
            .put("actions", JSONArray().apply { actions.forEach { put(action(it)) } })
            .toString()
    }

    fun decode(json: String?): Pair<List<AnswerCard>, List<AnswerAction>> {
        if (json.isNullOrBlank()) return emptyList<AnswerCard>() to emptyList()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList<AnswerCard>() to emptyList()
        val cards = root.optJSONArray("cards").objects().mapNotNull { runCatching { card(it) }.getOrNull() }
        val actions = root.optJSONArray("actions").objects().mapNotNull { runCatching { action(it) }.getOrNull() }
        return cards to actions
    }

    private fun card(card: AnswerCard): JSONObject = when (card) {
        is AnswerCard.Ayahs -> JSONObject().put("type", "ayahs").put("surah", card.surah).put("name", card.surahName)
            .put("from", card.from).put("to", card.to).put("texts", JSONArray(card.texts)).put("more", card.more)
        is AnswerCard.SurahInfo -> JSONObject().put("type", "surah").put("surah", card.surah).put("arabic", card.arabicName)
            .put("latin", card.latinName).put("english", card.englishName).put("ayahs", card.ayahCount)
            .put("meccan", card.meccan).put("order", card.revelationOrder).put("juz", card.juz).put("page", card.page)
        is AnswerCard.QuranHits -> JSONObject().put("type", "quran_hits").put("query", card.query).put("total", card.total)
            .put("hits", JSONArray().apply {
                card.hits.forEach { put(JSONObject().put("surah", it.surah).put("ayah", it.ayah).put("name", it.surahName).put("text", it.text)) }
            })
        is AnswerCard.Adhkar -> JSONObject().put("type", "adhkar").put("chapter", card.chapterId).put("title", card.title).put("more", card.more)
            .put("items", JSONArray().apply {
                card.items.forEach { put(JSONObject().put("number", it.number).put("repeat", it.repeat).put("text", it.text)) }
            })
        is AnswerCard.PrayerTimes -> JSONObject().put("type", "prayer_times").put("place", card.place).put("day", card.day)
            .put("rows", JSONArray().apply {
                card.rows.forEach { put(JSONObject().put("name", it.name).put("time", it.time).put("next", it.next).put("passed", it.passed)) }
            })
        is AnswerCard.Apps -> JSONObject().put("type", "apps")
            .put("apps", JSONArray().apply { card.apps.forEach { put(JSONObject().put("key", it.key).put("label", it.label)) } })
        is AnswerCard.Tasks -> JSONObject().put("type", "tasks")
            .put("tasks", JSONArray().apply { card.tasks.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done)) } })
        is AnswerCard.Tools -> JSONObject().put("type", "tools")
            .put("tools", JSONArray().apply {
                card.tools.forEach { put(JSONObject().put("kind", it.kind).put("title", it.title).put("description", it.description)) }
            })
    }

    private fun card(o: JSONObject): AnswerCard? = when (o.getString("type")) {
        "ayahs" -> AnswerCard.Ayahs(
            o.getInt("surah"), o.getString("name"), o.getInt("from"), o.getInt("to"),
            o.getJSONArray("texts").strings(), o.optInt("more"),
        )
        "surah" -> AnswerCard.SurahInfo(
            o.getInt("surah"), o.getString("arabic"), o.getString("latin"), o.getString("english"), o.getInt("ayahs"),
            o.getBoolean("meccan"), o.getInt("order"), o.getInt("juz"), o.getInt("page"),
        )
        "quran_hits" -> AnswerCard.QuranHits(
            o.getString("query"),
            o.getJSONArray("hits").objects().map { AnswerCard.QuranHits.Hit(it.getInt("surah"), it.getInt("ayah"), it.getString("name"), it.getString("text")) },
            o.getInt("total"),
        )
        "adhkar" -> AnswerCard.Adhkar(
            o.getInt("chapter"), o.getString("title"),
            o.getJSONArray("items").objects().map { AnswerCard.Adhkar.Item(it.getInt("number"), it.getInt("repeat"), it.getString("text")) },
            o.optInt("more"),
        )
        "prayer_times" -> AnswerCard.PrayerTimes(
            o.getString("place"), o.getString("day"),
            o.getJSONArray("rows").objects().map {
                AnswerCard.PrayerTimes.Row(it.getString("name"), it.getString("time"), it.getBoolean("next"), it.getBoolean("passed"))
            },
        )
        "apps" -> AnswerCard.Apps(o.getJSONArray("apps").objects().map { AnswerCard.Apps.App(it.getString("key"), it.getString("label")) })
        "tasks" -> AnswerCard.Tasks(
            o.getJSONArray("tasks").objects().map { AnswerCard.Tasks.Task(it.getLong("id"), it.getString("title"), it.getBoolean("done")) },
        )
        "tools" -> AnswerCard.Tools(
            o.getJSONArray("tools").objects().map { AnswerCard.Tools.Tool(it.getString("kind"), it.getString("title"), it.getString("description")) },
        )
        else -> null
    }

    private fun action(action: AnswerAction): JSONObject {
        val o = JSONObject().put("label", action.label)
        when (val t = action.target) {
            is AnswerAction.Target.Islamic -> o.put("to", "islamic").put("destination", t.destination ?: JSONObject.NULL)
            is AnswerAction.Target.Settings -> o.put("to", "settings").put("page", t.page ?: JSONObject.NULL)
            is AnswerAction.Target.Space -> o.put("to", "space").put("space", t.space ?: JSONObject.NULL)
            AnswerAction.Target.SmartTools -> o.put("to", "smart_tools")
            AnswerAction.Target.AppLibrary -> o.put("to", "app_library")
            is AnswerAction.Target.Search -> o.put("to", "search").put("query", t.query)
            AnswerAction.Target.AiSettings -> o.put("to", "ai_settings")
            is AnswerAction.Target.LaunchApp -> o.put("to", "app").put("key", t.key)
            is AnswerAction.Target.AddTool -> o.put("to", "add_tool").put("kind", t.kind)
            is AnswerAction.Target.Ask -> o.put("to", "ask").put("text", t.text)
        }
        return o
    }

    private fun action(o: JSONObject): AnswerAction? {
        val target = when (o.getString("to")) {
            "islamic" -> AnswerAction.Target.Islamic(o.nullableString("destination"))
            "settings" -> AnswerAction.Target.Settings(o.nullableString("page"))
            "space" -> AnswerAction.Target.Space(o.nullableString("space"))
            "smart_tools" -> AnswerAction.Target.SmartTools
            "app_library" -> AnswerAction.Target.AppLibrary
            "search" -> AnswerAction.Target.Search(o.getString("query"))
            "ai_settings" -> AnswerAction.Target.AiSettings
            "app" -> AnswerAction.Target.LaunchApp(o.getString("key"))
            "add_tool" -> AnswerAction.Target.AddTool(o.getString("kind"))
            "ask" -> AnswerAction.Target.Ask(o.getString("text"))
            else -> return null
        }
        return AnswerAction(o.getString("label"), target)
    }

    private fun JSONObject.nullableString(name: String): String? = if (isNull(name)) null else optString(name)

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
