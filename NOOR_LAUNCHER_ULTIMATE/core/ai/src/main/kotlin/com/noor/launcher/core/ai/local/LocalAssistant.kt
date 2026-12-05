package com.noor.launcher.core.ai.local

import android.content.Context
import android.text.format.DateFormat
import com.noor.launcher.core.ai.AssistantDestinations
import com.noor.launcher.core.ai.R
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.answer.LocalAnswer
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.islamic.AdhkarRepository
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.data.widgets.BatteryStatus
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.HijriNames
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.Revelation
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.search.calculator.Calculator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NOOR AI on the phone: understands a command ([IntentParser]) and answers it from NOOR's own data,
 * without the internet. Ayahs and adhkar are quoted from the bundled texts as they are; nothing
 * here is generated.
 */
@Singleton
class LocalAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val quran: QuranRepository,
    private val adhkar: AdhkarRepository,
    private val prayer: PrayerRepository,
    private val hijri: HijriConverter,
    private val apps: AppsRepository,
    private val hiddenApps: HiddenAppsRepository,
    private val tasks: TasksRepository,
    private val tools: SmartToolsRepository,
    private val battery: BatteryStatus,
    private val settings: SettingsRepository,
    private val time: TimeSource,
) {
    private val parserLock = Mutex()

    @Volatile
    private var parser: IntentParser? = null

    private suspend fun parser(): IntentParser = parser ?: parserLock.withLock {
        parser ?: IntentParser(SurahIndex(quran.metadata())).also { parser = it }
    }

    suspend fun understand(input: String): NoorIntent? = parser().parse(input)

    /** Reads the surah names ahead, so the first command typed in search is understood at once. */
    suspend fun prepare() {
        parser()
    }

    suspend fun startsWithSalam(input: String): Boolean = parser().startsWithSalam(input)

    /**
     * NOOR's answer to [intent]. When it finds nothing for a question the online assistant could
     * answer better ([handOff]: it is on), null: an adhkar chapter Hisn al-Muslim doesn't have.
     */
    suspend fun answer(intent: NoorIntent, handOff: Boolean = false): LocalAnswer? {
        val style = Style(settings.settings.first())
        return when (intent) {
            is NoorIntent.OpenApp -> openApp(intent.name)
            is NoorIntent.OpenPage -> openPage(intent.page)
            is NoorIntent.QuranAyahs -> ayahs(intent.surah, intent.from, intent.to, style)
            is NoorIntent.QuranSurah -> surah(intent.surah, intent.open, style)
            is NoorIntent.QuranSearch -> quranSearch(intent.words, style)
            is NoorIntent.Adhkar -> adhkar(intent.query, handOff)
            NoorIntent.PrayerTimes -> prayerTimes(style)
            is NoorIntent.PrayerTime -> prayerTime(intent.prayer, style)
            NoorIntent.HijriDate -> date(hijriFirst = true, style)
            NoorIntent.Today -> date(hijriFirst = false, style)
            NoorIntent.Time -> LocalAnswer(text(R.string.ai_time_now, style.time(time.now())))
            NoorIntent.Battery -> battery(style)
            is NoorIntent.Calculate -> calculate(intent.expression, style)
            is NoorIntent.AddTask -> addTask(intent.title)
            NoorIntent.ListTasks -> listTasks(style)
            is NoorIntent.CompleteTask -> completeTask(intent.title)
            NoorIntent.SuggestTools -> suggestTools()
            is NoorIntent.Search -> LocalAnswer(text(R.string.ai_searching, intent.query), perform = Target.Search(intent.query))
            is NoorIntent.Greeting -> greeting(intent.kind)
            NoorIntent.Help -> help(cloudOn = style.settings.ai.cloudAllowed)
        }
    }

    /**
     * When NOOR doesn't understand [input] and the online assistant can't take it: what it can do,
     * as suggestions to tap, and the way to turn the online assistant on.
     */
    suspend fun notUnderstood(input: String, cloudOff: Boolean): LocalAnswer {
        val suggestions = buildList {
            parser().surahNamed(input)?.let { add(ask(it)) }
            addAll(defaultSuggestions())
        }.take(SUGGESTIONS)
        val actions = suggestions + listOfNotNull(
            AnswerAction(text(R.string.ai_action_enable_cloud), Target.AiSettings).takeIf { cloudOff },
        )
        return LocalAnswer(text(if (cloudOff) R.string.ai_not_understood_cloud_off else R.string.ai_not_understood), actions = actions)
    }

    /** "سورة الكهف" for a bare surah name. */
    private suspend fun ask(surah: Int): AnswerAction {
        val name = surahName(surah)
        val label = text(R.string.ai_suggest_surah, name)
        return AnswerAction(label, Target.Ask(label))
    }

    private fun defaultSuggestions(): List<AnswerAction> = listOf(
        R.string.ai_suggest_kursi, R.string.ai_suggest_prayer_times, R.string.ai_suggest_morning_adhkar,
        R.string.ai_suggest_qibla, R.string.ai_suggest_tasks, R.string.ai_suggest_calculation,
    ).map { id -> text(id).let { AnswerAction(it, Target.Ask(it)) } }

    // ---- Apps and pages ----

    private suspend fun openApp(name: String): LocalAnswer {
        val catalog = apps.catalog.value.takeIf { it.isLoaded }
            ?: withTimeoutOrNull(APPS_WAIT_MS) { apps.catalog.first { it.isLoaded } }
            ?: apps.catalog.value
        val hidden = hiddenApps.hidden.first()
        val matches = AppMatcher.match(name, catalog.apps.filterNot { it.key in hidden })
        return when {
            matches.size == 1 -> {
                val app = matches.single()
                LocalAnswer(text(R.string.ai_opening_app, app.label), perform = Target.LaunchApp(app.key.flatten()))
            }
            matches.isNotEmpty() -> LocalAnswer(
                text(R.string.ai_which_app, name),
                cards = listOf(AnswerCard.Apps(matches.take(MAX_APPS).map { AnswerCard.Apps.App(it.key.flatten(), it.label) })),
            )
            else -> {
                val surah = parser().surahNamed(name)
                LocalAnswer(
                    text(R.string.ai_app_not_found, name),
                    actions = listOfNotNull(
                        surah?.let { ask(it) },
                        AnswerAction(text(R.string.ai_action_search_for, name), Target.Search(name)),
                    ),
                )
            }
        }
    }

    private fun openPage(page: NoorPage): LocalAnswer {
        val (name, target) = when (page) {
            NoorPage.ISLAMIC_CENTER -> R.string.ai_page_islamic_center to Target.Islamic(null)
            NoorPage.QURAN -> R.string.ai_page_quran to Target.Islamic(AssistantDestinations.ISLAMIC_QURAN)
            NoorPage.ADHKAR -> R.string.ai_page_adhkar to Target.Islamic(AssistantDestinations.ISLAMIC_ADHKAR)
            NoorPage.TASBIH -> R.string.ai_page_tasbih to Target.Islamic(AssistantDestinations.ISLAMIC_TASBIH)
            NoorPage.QIBLA -> R.string.ai_page_qibla to Target.Islamic(AssistantDestinations.ISLAMIC_QIBLA)
            NoorPage.HIJRI_CALENDAR -> R.string.ai_page_hijri_calendar to Target.Islamic(AssistantDestinations.ISLAMIC_CALENDAR)
            NoorPage.PRAYER_TIMES -> R.string.ai_page_prayer_times to Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS)
            NoorPage.NIGHT_CLOCK -> R.string.ai_page_night_clock to Target.Islamic(AssistantDestinations.ISLAMIC_NIGHT)
            NoorPage.SMART_TOOLS -> R.string.ai_page_smart_tools to Target.SmartTools
            NoorPage.APP_LIBRARY -> R.string.ai_page_app_library to Target.AppLibrary
            NoorPage.NOOR_SETTINGS -> R.string.ai_page_noor_settings to Target.Settings(null)
            NoorPage.AI_SETTINGS -> R.string.ai_page_ai_settings to Target.AiSettings
            NoorPage.DRIVING_MODE -> R.string.ai_page_driving_mode to Target.Space(NoorSpace.DRIVING.id)
            NoorPage.SPACES -> R.string.ai_page_spaces to Target.Space(null)
            NoorPage.TASKS -> R.string.ai_page_tasks to Target.Space(NoorSpace.TASKS.id)
        }
        return LocalAnswer(text(R.string.ai_opening_page, text(name)), perform = target)
    }

    // ---- Quran ----

    private suspend fun ayahs(surah: Int, from: Int, to: Int, style: Style): LocalAnswer {
        val all = quran.surah(surah)
        val last = minOf(to, from + MAX_AYAHS - 1, all.size)
        val texts = all.subList(from - 1, last).map { it.text }
        val name = surahName(surah)
        val title = if (last == from) {
            text(R.string.ai_ayah_one, name, style.n(from))
        } else {
            text(R.string.ai_ayah_range, name, style.n(from), style.n(last))
        }
        return LocalAnswer(
            text = title,
            cards = listOf(AnswerCard.Ayahs(surah, name, from, last, texts, more = to - last)),
            actions = listOf(AnswerAction(text(R.string.ai_action_open_mushaf), Target.Islamic(AssistantDestinations.quranReader(surah, from)))),
            context = "$title\n" + texts.mapIndexed { i, ayah -> "$ayah (${surah}:${from + i})" }.joinToString("\n"),
        )
    }

    private suspend fun surah(number: Int, open: Boolean, style: Style): LocalAnswer {
        val metadata = quran.metadata()
        val surah = metadata.surah(number)
        val name = surahName(number)
        val reader = Target.Islamic(AssistantDestinations.quranReader(number, 1))
        if (open) return LocalAnswer(text(R.string.ai_opening_surah, name), perform = reader)
        val first = AyahRef(number, 1)
        val info = AnswerCard.SurahInfo(
            surah = number,
            arabicName = surah.arabicName,
            latinName = surah.transliteratedName,
            englishName = surah.englishName,
            ayahCount = surah.ayahCount,
            meccan = surah.revelation == Revelation.MECCAN,
            revelationOrder = surah.revelationOrder,
            juz = metadata.juzOf(first),
            page = metadata.pageOf(first),
        )
        val kind = text(if (info.meccan) R.string.ai_meccan else R.string.ai_medinan)
        val opening = ayahs(number, 1, minOf(OPENING_AYAHS, surah.ayahCount), style)
        return LocalAnswer(
            text = text(R.string.ai_surah_info, name, style.n(number), kind, style.n(surah.ayahCount)),
            cards = listOf(info) + opening.cards,
            actions = listOf(AnswerAction(text(R.string.ai_action_open_mushaf), reader)),
            context = text(R.string.ai_surah_info, name, number.toString(), kind, surah.ayahCount.toString()) + "\n" + opening.context,
        )
    }

    private suspend fun quranSearch(words: String, style: Style): LocalAnswer {
        val hits = quran.search(words, limit = MAX_SEARCH)
        if (hits.isEmpty()) return LocalAnswer(text(R.string.ai_quran_no_hits, words))
        val shown = hits.take(MAX_HITS).map { AnswerCard.QuranHits.Hit(it.ref.surah, it.ref.ayah, surahName(it.ref.surah), it.text) }
        val count = context.resources.getQuantityString(R.plurals.ai_ayah_count, hits.size, style.n(hits.size))
        return LocalAnswer(
            text = text(R.string.ai_quran_hits, count, words),
            cards = listOf(AnswerCard.QuranHits(words, shown, hits.size)),
            context = text(R.string.ai_quran_hits, count, words) + "\n" +
                shown.joinToString("\n") { "${it.text} (${it.surah}:${it.ayah})" },
        )
    }

    private suspend fun surahName(number: Int): String {
        val surah = quran.metadata().surah(number)
        return if (isArabic()) surah.arabicName else surah.transliteratedName
    }

    // ---- Adhkar ----

    private suspend fun adhkar(query: String, handOff: Boolean): LocalAnswer? {
        val chapters = adhkarChapters(query)
        val chapter = chapters.firstOrNull()
            ?: return if (handOff) null else LocalAnswer(
                text(R.string.ai_adhkar_not_found, query),
                actions = listOf(AnswerAction(text(R.string.ai_action_open_adhkar), Target.Islamic(AssistantDestinations.ISLAMIC_ADHKAR))),
            )
        val title = if (isArabic()) chapter.arabicTitle else chapter.englishTitle
        val items = chapter.adhkar.take(MAX_ADHKAR).map { AnswerCard.Adhkar.Item(it.number, it.repeat, it.arabic) }
        val others = chapters.drop(1).take(MAX_OTHER_CHAPTERS).map {
            AnswerAction(if (isArabic()) it.arabicTitle else it.englishTitle, Target.Islamic(AssistantDestinations.adhkarChapter(it.id)))
        }
        return LocalAnswer(
            text = text(R.string.ai_adhkar_intro, title),
            cards = listOf(AnswerCard.Adhkar(chapter.id, title, items, more = chapter.adhkar.size - items.size)),
            actions = listOf(AnswerAction(text(R.string.ai_action_open_chapter), Target.Islamic(AssistantDestinations.adhkarChapter(chapter.id)))) + others,
            context = text(R.string.ai_adhkar_intro, title) + "\n" + items.joinToString("\n") { "${it.number}. ${it.text}" },
        )
    }

    /**
     * Chapters whose titles have every word of [query]; failing that, every word but "أذكار" and
     * "دعاء" ("morning adhkar" finds "Remembrance said in the morning and evening"), then the
     * prayer a time of day is named after ("أذكار المغرب" finds the evening adhkar).
     */
    private suspend fun adhkarChapters(query: String) = sequenceOf(
        query,
        query.words().filterNot { it in ADHKAR_WORDS }.joinToString(" "),
        query.words().filterNot { it in ADHKAR_WORDS }.map { TIME_OF_DAY[it] ?: it }.joinToString(" "),
    ).filter { it.isNotBlank() }.distinct().firstNotNullOfOrNull { q ->
        // "أذكار النوم" is the chapter of that name before "أذكار الاستيقاظ من النوم".
        adhkar.searchChapters(q).sortedWith(
            compareBy({ ArabicText.normalize(it.arabicTitle) != ArabicText.normalize(q) }, { it.arabicTitle.length }),
        ).takeIf { it.isNotEmpty() }
    }.orEmpty()

    // ---- Prayer, date, time, battery and sums ----

    private suspend fun prayerTimes(style: Style): LocalAnswer {
        val state = prayer.state.first()
        if (state !is PrayerState.Ready) return prayerUnavailable(state)
        val next = state.next
        val rows = Prayer.entries.mapNotNull { p ->
            val at = state.today[p] ?: return@mapNotNull null
            AnswerCard.PrayerTimes.Row(
                name = style.prayerName(p, isFriday = state.now.dayOfWeek == java.time.DayOfWeek.FRIDAY),
                time = style.time(at),
                next = next.prayer == p && next.time == at,
                passed = !at.isAfter(state.now),
            )
        }
        val place = state.today.location.name
        val day = style.weekday(state.now.toLocalDate()) + " " + style.hijri(state.hijri)
        val intro = text(
            R.string.ai_prayer_times_intro, place, style.prayerName(next.prayer, next.isFriday),
            style.time(next.time), style.remaining(next.minutesRemaining),
        )
        return LocalAnswer(
            text = intro,
            cards = listOf(AnswerCard.PrayerTimes(place, day, rows)),
            actions = listOf(AnswerAction(text(R.string.ai_action_open_prayers), Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS))),
            context = intro + "\n" + rows.joinToString("، ") { "${it.name} ${it.time}" },
        )
    }

    private suspend fun prayerTime(asked: Prayer?, style: Style): LocalAnswer {
        val state = prayer.state.first()
        if (state !is PrayerState.Ready) return prayerUnavailable(state)
        val open = listOf(AnswerAction(text(R.string.ai_action_open_prayers), Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS)))
        if (asked == null) {
            val next = state.next
            return LocalAnswer(
                text(R.string.ai_next_prayer, style.prayerName(next.prayer, next.isFriday), style.time(next.time), style.remaining(next.minutesRemaining)),
                actions = open,
            )
        }
        val friday = state.now.dayOfWeek == java.time.DayOfWeek.FRIDAY
        val today = state.today[asked]
        val name = style.prayerName(asked, friday)
        val text = when {
            today == null -> text(R.string.ai_prayer_unavailable)
            today.isAfter(state.now) -> {
                val minutes = java.time.Duration.between(state.now, today).toMinutes() + 1
                text(R.string.ai_prayer_today, name, style.time(today), style.remaining(minutes))
            }
            else -> state.tomorrow?.get(asked)?.let { tomorrow ->
                text(R.string.ai_prayer_passed, name, style.time(today), style.time(tomorrow))
            } ?: text(R.string.ai_prayer_passed_only, name, style.time(today))
        }
        return LocalAnswer(text, actions = open)
    }

    private fun prayerUnavailable(state: PrayerState): LocalAnswer = when (state) {
        PrayerState.NeedsLocation -> LocalAnswer(
            text(R.string.ai_prayer_needs_location),
            actions = listOf(AnswerAction(text(R.string.ai_action_set_location), Target.Settings(AssistantDestinations.SETTINGS_PRAYER_LOCATION))),
        )
        else -> LocalAnswer(text(R.string.ai_prayer_unavailable))
    }

    private suspend fun date(hijriFirst: Boolean, style: Style): LocalAnswer {
        val now = time.now()
        val today = now.toLocalDate()
        val ready = prayer.state.first() as? PrayerState.Ready
        // The prayer timetable's Hijri date follows the user's adjustment and their location's day.
        val hijriDate = ready?.takeIf { it.today.date == today }?.hijri
            ?: hijri.toHijri(today, style.settings.prayer.hijriAdjustmentDays)
        val weekday = style.weekday(today)
        val text = if (hijriFirst) {
            text(R.string.ai_hijri_today, weekday, style.hijri(hijriDate), style.gregorian(today))
        } else {
            text(R.string.ai_today, weekday, style.gregorian(today), style.hijri(hijriDate))
        }
        return LocalAnswer(
            text,
            actions = listOf(AnswerAction(text(R.string.ai_action_open_calendar), Target.Islamic(AssistantDestinations.ISLAMIC_CALENDAR))),
        )
    }

    private suspend fun battery(style: Style): LocalAnswer {
        val state = battery.state.first()
        val percent = style.n(state.percent)
        val toFull = state.minutesToFull
        val text = when {
            state.full -> text(R.string.ai_battery_full)
            state.charging && toFull != null -> text(R.string.ai_battery_charging_eta, percent, style.remaining(toFull.toLong()))
            state.charging -> text(R.string.ai_battery_charging, percent)
            else -> text(R.string.ai_battery, percent)
        }
        return LocalAnswer(text)
    }

    private fun calculate(expression: String, style: Style): LocalAnswer {
        val value = Calculator.evaluate(expression) ?: return LocalAnswer(expression)
        val shown = Numerals.format(expression, style.numerals)
        return LocalAnswer(
            text(R.string.ai_calculation, shown, Calculator.display(value, style.numerals)),
            context = "$expression = ${Calculator.plain(value)}",
        )
    }

    // ---- Tasks and tools ----

    private suspend fun addTask(title: String): LocalAnswer {
        val id = tasks.add(title) ?: return LocalAnswer(text(R.string.ai_tasks_none))
        val all = tasks.current()
        val open = all.filter { !it.done }
        return LocalAnswer(
            text(R.string.ai_task_added, title),
            cards = listOf(tasksCard(open.ifEmpty { all.filter { it.id == id } })),
            actions = listOf(openTasks()),
        )
    }

    /** The tasks' own page, where they are added, ticked off and deleted by hand. */
    private fun openTasks() = AnswerAction(text(R.string.ai_action_open_tasks), Target.Space(NoorSpace.TASKS.id))

    private suspend fun listTasks(style: Style): LocalAnswer {
        val all = tasks.current()
        if (all.isEmpty()) return LocalAnswer(text(R.string.ai_tasks_none), actions = listOf(openTasks()))
        val open = all.filter { !it.done }
        if (open.isEmpty()) return LocalAnswer(text(R.string.ai_tasks_all_done), actions = listOf(openTasks()))
        return LocalAnswer(
            context.resources.getQuantityString(R.plurals.ai_tasks_open, open.size, style.n(open.size)),
            cards = listOf(tasksCard(open)),
            actions = listOf(openTasks()),
            context = context.resources.getQuantityString(R.plurals.ai_tasks_open, open.size, open.size.toString()) + "\n" +
                open.joinToString("\n") { "- ${it.title}" },
        )
    }

    private suspend fun completeTask(title: String): LocalAnswer {
        val open = tasks.current().filter { !it.done }
        val wanted = ArabicText.normalize(title)
        val matches = open.filter { ArabicText.normalize(it.title) == wanted }
            .ifEmpty { open.filter { ArabicText.normalize(it.title).contains(wanted) || wanted.contains(ArabicText.normalize(it.title)) } }
        return when (matches.size) {
            1 -> {
                tasks.setDone(matches.single().id, true)
                LocalAnswer(text(R.string.ai_task_done, matches.single().title))
            }
            0 -> LocalAnswer(text(R.string.ai_task_not_found, title), cards = listOfNotNull(open.takeIf { it.isNotEmpty() }?.let(::tasksCard)))
            else -> LocalAnswer(text(R.string.ai_task_which), cards = listOf(tasksCard(matches)))
        }
    }

    private fun tasksCard(list: List<NoorTask>) =
        AnswerCard.Tasks(list.take(MAX_TASKS).map { AnswerCard.Tasks.Task(it.id, it.title, it.done) })

    private suspend fun suggestTools(): LocalAnswer {
        val added = tools.widgets.first().mapNotNull { (it as? SmartWidget.Noor)?.kind }.toSet()
        val missing = NoorWidgetKind.entries.filterNot { it in added }
        val open = AnswerAction(text(R.string.ai_action_open_tools), Target.SmartTools)
        if (missing.isEmpty()) return LocalAnswer(text(R.string.ai_tools_all_added), actions = listOf(open))
        val cards = missing.mapNotNull { kind ->
            val (title, about) = TOOL_TEXT[kind] ?: return@mapNotNull null
            AnswerCard.Tools.Tool(kind.id, text(title), text(about))
        }
        if (cards.isEmpty()) return LocalAnswer(text(R.string.ai_tools_all_added), actions = listOf(open))
        return LocalAnswer(
            text(R.string.ai_tools_suggest),
            cards = listOf(AnswerCard.Tools(cards)),
            actions = cards.map { AnswerAction(text(R.string.ai_action_add_tool, it.title), Target.AddTool(it.kind)) } + open,
        )
    }

    // ---- Conversation ----

    private fun greeting(kind: NoorIntent.Greeting.Kind): LocalAnswer {
        val reply = when (kind) {
            NoorIntent.Greeting.Kind.SALAM -> text(R.string.ai_salam_reply) + " " + text(R.string.ai_how_can_i_help)
            NoorIntent.Greeting.Kind.HELLO -> text(R.string.ai_hello_reply) + " " + text(R.string.ai_how_can_i_help)
            NoorIntent.Greeting.Kind.THANKS -> text(R.string.ai_thanks_reply)
        }
        return LocalAnswer(reply, actions = if (kind == NoorIntent.Greeting.Kind.THANKS) emptyList() else defaultSuggestions().take(4))
    }

    private fun help(cloudOn: Boolean): LocalAnswer = LocalAnswer(
        text(R.string.ai_help) + " " + text(if (cloudOn) R.string.ai_help_cloud_on else R.string.ai_help_cloud_off),
        actions = defaultSuggestions() + listOfNotNull(
            AnswerAction(text(R.string.ai_action_enable_cloud), Target.AiSettings).takeIf { !cloudOn },
        ),
    )

    // ---- Formatting ----

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun isArabic(): Boolean = locale().language == "ar"

    private fun locale(): Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()

    /** How the user wants numbers, times and names: their digits, 12 or 24 hours, their language. */
    private inner class Style(val settings: NoorSettings) {
        val numerals = settings.appearance.numerals
        private val locale = locale()
        private val arabic = locale.language == "ar"
        private val use24h = settings.appearance.use24HourClock ?: DateFormat.is24HourFormat(context)

        fun n(value: Number): String = Numerals.format(value.toString(), numerals)

        fun time(at: ZonedDateTime): String {
            val clock = Numerals.format(at.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm", Locale.ROOT)), numerals)
            return if (use24h) clock else "$clock ${at.format(DateTimeFormatter.ofPattern("a", locale))}"
        }

        fun weekday(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEEE", locale))

        fun gregorian(date: LocalDate): String = Numerals.format(date.format(DateTimeFormatter.ofPattern("d MMMM y", locale)), numerals)

        fun hijri(date: HijriDate): String {
            val month = if (arabic) HijriNames.monthArabic(date.month) else HijriNames.monthEnglish(date.month)
            return Numerals.format("${date.day} $month ${date.year}", numerals)
        }

        fun prayerName(prayer: Prayer, isFriday: Boolean): String =
            if (arabic) prayer.arabicNameOn(isFriday) else prayer.englishNameOn(isFriday)

        /** "بعد ساعتين و١٢ دقيقة". */
        fun remaining(totalMinutes: Long): String {
            if (totalMinutes <= 0) return text(R.string.ai_now)
            val hours = (totalMinutes / 60).toInt()
            val minutes = (totalMinutes % 60).toInt()
            val h = context.resources.getQuantityString(R.plurals.ai_hours, hours, n(hours))
            val m = context.resources.getQuantityString(R.plurals.ai_minutes, minutes, n(minutes))
            return when {
                hours == 0 -> text(R.string.ai_in_one, m)
                minutes == 0 -> text(R.string.ai_in_one, h)
                else -> text(R.string.ai_in_two, h, m)
            }
        }
    }

    private fun String.words(): List<String> = ArabicText.normalize(this).split(' ').filter { it.isNotEmpty() }

    private companion object {
        const val APPS_WAIT_MS = 3_000L
        const val MAX_APPS = 6
        const val MAX_AYAHS = 10
        const val OPENING_AYAHS = 3
        /** Every ayah, so the count is exact: only [MAX_HITS] are kept with the reply. */
        const val MAX_SEARCH = 6_236
        const val MAX_HITS = 8
        const val MAX_ADHKAR = 4
        const val MAX_OTHER_CHAPTERS = 2
        const val MAX_TASKS = 20
        const val SUGGESTIONS = 6

        val ADHKAR_WORDS = setOf("اذكار", "الاذكار", "دعاء", "الدعاء", "ادعيه", "الادعيه", "adhkar", "azkar", "athkar", "dua", "duaa", "duas", "supplication", "supplications")

        /** The adhkar of a prayer's time are the adhkar of that time of day. */
        val TIME_OF_DAY = mapOf("المغرب" to "المساء", "العصر" to "المساء", "الفجر" to "الصباح", "الصبح" to "الصباح")

        val TOOL_TEXT: Map<NoorWidgetKind, Pair<Int, Int>> = mapOf(
            NoorWidgetKind.PRAYER to (R.string.ai_tool_prayer to R.string.ai_tool_prayer_about),
            NoorWidgetKind.CLOCK to (R.string.ai_tool_clock to R.string.ai_tool_clock_about),
            NoorWidgetKind.QURAN to (R.string.ai_tool_quran to R.string.ai_tool_quran_about),
            NoorWidgetKind.CALENDAR to (R.string.ai_tool_calendar to R.string.ai_tool_calendar_about),
            NoorWidgetKind.BATTERY to (R.string.ai_tool_battery to R.string.ai_tool_battery_about),
            NoorWidgetKind.TASBIH to (R.string.ai_tool_tasbih to R.string.ai_tool_tasbih_about),
            NoorWidgetKind.AI to (R.string.ai_tool_ai to R.string.ai_tool_ai_about),
            NoorWidgetKind.TASKS to (R.string.ai_tool_tasks to R.string.ai_tool_tasks_about),
            NoorWidgetKind.MUSIC to (R.string.ai_tool_music to R.string.ai_tool_music_about),
        )
    }
}
