package com.noor.launcher.core.ai.cloud

import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.answer.LocalAnswer
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.ai.local.NoorIntent
import com.noor.launcher.core.ai.local.NoorPage
import com.noor.launcher.core.data.islamic.QuranRepository
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a tool call returned: [content] goes back to the model; [answer] is what NOOR shows under
 * the reply (cards, buttons, an app or page to open).
 */
data class ToolOutcome(val content: String, val isError: Boolean = false, val answer: LocalAnswer? = null) {
    fun result(toolUseId: String): JSONObject = JSONObject()
        .put("type", "tool_result")
        .put("tool_use_id", toolUseId)
        .put("content", content)
        .apply { if (isError) put("is_error", true) }
}

/**
 * The tools NOOR gives the online assistant. Each runs through [LocalAssistant], so what a tool
 * finds is shown with the same cards NOOR shows itself, quoted from the same bundled sources. No
 * tool reads the user's location, contacts, files or notifications.
 */
@Singleton
class NoorTools @Inject constructor(
    private val local: LocalAssistant,
    private val quran: QuranRepository,
) {
    /** The `tools` of every request, the same on each: a fresh copy to put in a request. */
    fun definitions(): JSONArray = JSONArray(DEFINITIONS)

    /**
     * Runs [call]. An input that isn't JSON or doesn't fit the tool's schema is not run: the model
     * gets it back as an `INVALID_JSON` error, so it can call again.
     */
    suspend fun run(call: ToolCall): ToolOutcome {
        val input = call.input ?: return invalid(call)
        val allowed = PROPERTIES[call.name] ?: return ToolOutcome("Unknown tool: ${call.name}", isError = true)
        if (input.keys().asSequence().any { it !in allowed }) return invalid(call)
        return when (call.name) {
            "open_app" -> input.text("name")?.let { answer(NoorIntent.OpenApp(it)) } ?: invalid(call)
            "open_noor_page" -> PAGES[input.text("page")]?.let { answer(NoorIntent.OpenPage(it)) } ?: invalid(call)
            "quran_ayahs" -> ayahs(call, input)
            "surah_info" -> input.int("surah")?.takeIf { it in 1..SURAHS }?.let { answer(NoorIntent.QuranSurah(it, open = false)) } ?: invalid(call)
            "quran_search" -> input.text("words")?.let { answer(NoorIntent.QuranSearch(it)) } ?: invalid(call)
            "adhkar_search" -> input.text("query")?.let { answer(NoorIntent.Adhkar(it)) } ?: invalid(call)
            "tasks_list" -> answer(NoorIntent.ListTasks)
            "tasks_add" -> input.text("title")?.let { answer(NoorIntent.AddTask(it)) } ?: invalid(call)
            "tasks_complete" -> input.text("title")?.let { answer(NoorIntent.CompleteTask(it)) } ?: invalid(call)
            "smart_tools_suggest" -> answer(NoorIntent.SuggestTools)
            else -> ToolOutcome("Unknown tool: ${call.name}", isError = true)
        }
    }

    private suspend fun ayahs(call: ToolCall, input: JSONObject): ToolOutcome {
        val surah = input.int("surah")?.takeIf { it in 1..SURAHS } ?: return invalid(call)
        val from = input.int("from_ayah")?.takeIf { it >= 1 } ?: return invalid(call)
        val to = if (input.has("to_ayah")) input.int("to_ayah") ?: return invalid(call) else from
        val count = quran.metadata().surah(surah).ayahCount
        if (from > count) return ToolOutcome("Surah $surah has $count ayahs.", isError = true)
        if (to < from) return ToolOutcome("to_ayah must not be before from_ayah.", isError = true)
        return answer(NoorIntent.QuranAyahs(surah, from, minOf(to, count)))
    }

    private suspend fun answer(intent: NoorIntent): ToolOutcome {
        val answer = local.answer(intent, handOff = false) ?: return ToolOutcome("Nothing found.")
        return ToolOutcome(describe(answer), answer = answer)
    }

    private fun invalid(call: ToolCall): ToolOutcome =
        ToolOutcome(JSONObject().put("INVALID_JSON", call.raw).toString(), isError = true)

    /** The answer as the model reads it: what NOOR found or did, with what its cards add. */
    private fun describe(answer: LocalAnswer): String = buildString {
        append(answer.context)
        answer.cards.forEach { card ->
            when (card) {
                is AnswerCard.Apps -> append("\nApps the user can choose from: ").append(card.apps.joinToString(", ") { it.label })
                is AnswerCard.Tasks -> if (card.tasks.any { it.title !in answer.context }) {
                    append("\nTasks:")
                    card.tasks.forEach { append("\n- ").append(if (it.done) "(done) " else "").append(it.title) }
                }
                is AnswerCard.Tools -> {
                    append("\nWidgets not in Smart Tools yet:")
                    card.tools.forEach { append("\n- ${it.title}: ${it.description}") }
                }
                is AnswerCard.Ayahs -> if (card.more > 0) {
                    append("\n(${card.more} more ayahs of the range were not included: ask again from ayah ${card.to + 1}.)")
                }
                is AnswerCard.SurahInfo -> append(
                    "\nOrder of revelation: ${card.revelationOrder}. Starts in juz ${card.juz}, page ${card.page} of the Madinah mushaf.",
                )
                is AnswerCard.QuranHits -> if (card.total > card.hits.size) {
                    append("\n(${card.total} ayahs in all; the first ${card.hits.size} are shown.)")
                }
                is AnswerCard.Adhkar -> append("\nSource: Hisn al-Muslim, chapter ${card.chapterId}, \"${card.title}\"")
                    .append(if (card.more > 0) "; ${card.more} more adhkar in this chapter, shown in NOOR." else ".")
                is AnswerCard.PrayerTimes -> Unit
            }
        }
        if (answer.cards.isNotEmpty()) append("\nNOOR shows this as cards under your reply.")
        if (answer.perform != null) append("\nNOOR opens it when your reply is shown.")
    }

    private fun JSONObject.text(name: String): String? =
        (opt(name) as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT }

    private fun JSONObject.int(name: String): Int? = when (val value = opt(name)) {
        is Int -> value
        is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
        is Double -> value.takeIf { it % 1.0 == 0.0 && it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() }?.toInt()
        else -> null
    }

    private companion object {
        const val SURAHS = 114
        const val MAX_TEXT = 300

        val PAGES = mapOf(
            "islamic_center" to NoorPage.ISLAMIC_CENTER,
            "quran" to NoorPage.QURAN,
            "adhkar" to NoorPage.ADHKAR,
            "tasbih" to NoorPage.TASBIH,
            "qibla" to NoorPage.QIBLA,
            "hijri_calendar" to NoorPage.HIJRI_CALENDAR,
            "prayer_times" to NoorPage.PRAYER_TIMES,
            "night_clock" to NoorPage.NIGHT_CLOCK,
            "smart_tools" to NoorPage.SMART_TOOLS,
            "app_library" to NoorPage.APP_LIBRARY,
            "noor_settings" to NoorPage.NOOR_SETTINGS,
            "ai_settings" to NoorPage.AI_SETTINGS,
            "driving_mode" to NoorPage.DRIVING_MODE,
            "spaces" to NoorPage.SPACES,
            "tasks" to NoorPage.TASKS,
        )

        val PROPERTIES = mapOf(
            "open_app" to setOf("name"),
            "open_noor_page" to setOf("page"),
            "quran_ayahs" to setOf("surah", "from_ayah", "to_ayah"),
            "surah_info" to setOf("surah"),
            "quran_search" to setOf("words"),
            "adhkar_search" to setOf("query"),
            "tasks_list" to emptySet(),
            "tasks_add" to setOf("title"),
            "tasks_complete" to setOf("title"),
            "smart_tools_suggest" to emptySet(),
        )

        /** Raise NoorPrompt.VERSION with any change here. */
        val DEFINITIONS = """
[
  {"name": "open_app", "eager_input_streaming": true,
   "description": "Opens an app installed on the user's phone, found by the name the user used, in Arabic or English. If several apps match, NOOR shows them for the user to choose; if none does, NOOR offers a search.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["name"],
     "properties": {"name": {"type": "string", "description": "The app's name as the user said it, e.g. \"واتساب\" or \"YouTube\"."}}}},
  {"name": "open_noor_page", "eager_input_streaming": true,
   "description": "Opens one of NOOR's own pages: the Islamic Center, the Quran, adhkar, tasbih, qibla, Hijri calendar, prayer times, night clock, Smart Tools, the App Library, NOOR's settings, NOOR AI's settings, driving mode, NOOR's spaces (driving, travel, entertainment, tasks) or the tasks page.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["page"],
     "properties": {"page": {"type": "string", "enum": ["islamic_center", "quran", "adhkar", "tasbih", "qibla", "hijri_calendar", "prayer_times", "night_clock", "smart_tools", "app_library", "noor_settings", "ai_settings", "driving_mode", "spaces", "tasks"]}}}},
  {"name": "quran_ayahs", "eager_input_streaming": true,
   "description": "Returns the exact text of ayahs from the Quran bundled in NOOR (Uthmani script, Tanzil), at most 10 per call, shown to the user as a card. Use it whenever you quote the Quran.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["surah", "from_ayah"],
     "properties": {
       "surah": {"type": "integer", "minimum": 1, "maximum": 114},
       "from_ayah": {"type": "integer", "minimum": 1},
       "to_ayah": {"type": "integer", "minimum": 1, "description": "The last ayah. Leave it out for one ayah."}}}},
  {"name": "surah_info", "eager_input_streaming": true,
   "description": "Facts about a surah from NOOR's Quran data: its names, number of ayahs, Meccan or Medinan, order of revelation, the juz and page where it starts, and its first ayahs.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["surah"],
     "properties": {"surah": {"type": "integer", "minimum": 1, "maximum": 114}}}},
  {"name": "quran_search", "eager_input_streaming": true,
   "description": "Finds the ayahs that contain the given Arabic words (letters compared without diacritics), with their references and how many there are in all.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["words"],
     "properties": {"words": {"type": "string", "description": "Arabic words as they are written in the Quran, e.g. \"الصابرين\"."}}}},
  {"name": "adhkar_search", "eager_input_streaming": true,
   "description": "Finds a chapter of Hisn al-Muslim (Fortress of the Muslim) by words of its title, in Arabic or English, e.g. \"أذكار الصباح\", \"دعاء السفر\" or \"travel\", and returns its first adhkar with how many times each is said.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["query"],
     "properties": {"query": {"type": "string"}}}},
  {"name": "tasks_list", "eager_input_streaming": true,
   "description": "Lists the user's open tasks in NOOR.",
   "input_schema": {"type": "object", "additionalProperties": false, "properties": {}}},
  {"name": "tasks_add", "eager_input_streaming": true,
   "description": "Adds a task to the user's list in NOOR. Only when the user asks for it.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["title"],
     "properties": {"title": {"type": "string", "description": "The task, in the user's words."}}}},
  {"name": "tasks_complete", "eager_input_streaming": true,
   "description": "Marks one of the user's open tasks as done, found by its title. Only when the user asks for it.",
   "input_schema": {"type": "object", "additionalProperties": false, "required": ["title"],
     "properties": {"title": {"type": "string"}}}},
  {"name": "smart_tools_suggest", "eager_input_streaming": true,
   "description": "Lists the NOOR widgets (prayer times, clock, Quran, calendar, battery, tasbih, NOOR AI, tasks, music) that the user hasn't added to Smart Tools, with a button to add each.",
   "input_schema": {"type": "object", "additionalProperties": false, "properties": {}}}
]
"""
    }
}
