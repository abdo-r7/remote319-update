package com.noor.launcher.core.ai.local

import com.noor.launcher.core.ai.local.NoorIntent.Greeting.Kind
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.search.calculator.Calculator

/**
 * Reads what NOOR can do on the phone from what the user typed or said, in Arabic (formal, Egyptian
 * or Gulf) or English. Anything else returns null: a question, a request NOOR can't do itself, or
 * a command wrapped in more words than it can be sure of ("ما فضل آية الكرسي" asks about the ayah
 * and goes to the online assistant; "آية الكرسي" shows it).
 *
 * Matching runs on [ArabicText.normalize]d words, so hamza forms, ta marbuta, tashkeel and Eastern
 * digits don't matter. The order of the checks is the precedence: a Quran reference before a time
 * ("10:30" is a reference only next to a word about the Quran), adhkar before a prayer ("أذكار
 * المغرب"), a prayer before a surah of the same name ("متى العصر" asks about Asr).
 */
class IntentParser(private val surahs: SurahIndex) {

    fun parse(input: String): NoorIntent? {
        val text = Text(input)
        if (text.size == 0) return null
        // "السلام عليكم، افتح المصحف": the command after the greeting.
        SALAM.firstOrNull { text.startsWith(it) && text.size > it.size }?.let { salam ->
            parse(text.original(salam.size))?.let { return it }
        }
        famousAyahs(text)?.let { return it }
        numericReference(text)?.let { return it }
        surahReference(text)?.let { return it }
        quranSearch(text)?.let { return it }
        greeting(text)?.let { return it }
        if (text.matches(HELP)) return NoorIntent.Help
        calculation(text)?.let { return it }
        adhkar(text)?.let { return it }
        prayer(text)?.let { return it }
        device(text)?.let { return it }
        task(text)?.let { return it }
        if (suggestsTools(text)) return NoorIntent.SuggestTools
        search(text)?.let { return it }
        open(text)?.let { return it }
        pageNamed(text.normalized)?.let { return NoorIntent.OpenPage(it) }
        return null
    }

    /** [input] begins with "السلام عليكم": the answer returns the greeting first, as Muslims do. */
    fun startsWithSalam(input: String): Boolean {
        val text = Text(input)
        return SALAM.any { text.startsWith(it) }
    }

    /** The surah [input] names on its own ("الكهف", "Yasin"), for a suggestion; null if none. */
    fun surahNamed(input: String): Int? {
        val text = Text(input)
        if (text.size == 0 || text.size > 4 || text.words.any { it.toIntOrNull() != null }) return null
        return surahs.find(text.normalized)
    }

    /** NOOR's page that [text] names on its own ("القبلة", "المسبحة"), or null. */
    fun pageNamed(text: String): NoorPage? {
        val t = words(text).joinToString(" ")
        return PAGES.entries.firstOrNull { (_, names) -> t in names }?.key
    }

    // ---- Quran ----

    private fun famousAyahs(text: Text): NoorIntent? {
        for ((names, intent) in FAMOUS) {
            for (name in names) {
                val at = text.find(name) ?: continue
                val around = text.words.subList(0, at) + text.words.subList(at + name.size, text.size)
                if (around.all { it in AROUND_QURAN }) return intent
            }
        }
        return null
    }

    /** "2:255", "2:1-5", "اقرأ البقرة 2:255": a reference only on its own or next to Quran words. */
    private fun numericReference(text: Text): NoorIntent? {
        val raw = withAsciiDigits(text.original(0))
        val match = REFERENCE.find(raw) ?: return null
        val surah = match.groupValues[1].toInt()
        val rest = words(raw.removeRange(match.range)).filterNot { it in AROUND_QURAN }
        if (rest.isNotEmpty() && surahs.find(rest.joinToString(" ")) != surah) return null
        return ayahs(surah, match.groupValues[2].toInt(), match.groupValues[3].toIntOrNull())
    }

    /** "سورة الكهف", "افتح سورة يس", "البقرة 255", "الكهف من 1 إلى 10", "surah 18", "yasin 1-5". */
    private fun surahReference(text: Text): NoorIntent? {
        // "الفجر 5:30" is a time: "name number:number" is read by numericReference or not at all.
        if (REFERENCE.containsMatchIn(withAsciiDigits(text.original(0)))) return null
        val verb = VERBS.firstOrNull { text.startsWith(it) }
        val open = verb != null && verb in OPEN_VERBS
        val words = text.words.drop(verb?.size ?: 0)
        val marked = words.any { it in SURAH_WORDS }
        val rest = words.filterNot { it in SURAH_WORDS || it in AYAH_WORDS }
        var numbers = rest.takeLastWhile { it.toIntOrNull() != null }.map { it.toInt() }
        var name = rest.dropLast(numbers.size)
        if (numbers.isEmpty()) {
            // "الآية 255 من سورة البقرة".
            numbers = rest.takeWhile { it.toIntOrNull() != null }.map { it.toInt() }
            name = rest.drop(numbers.size)
        }
        if (name.any { it.toIntOrNull() != null } || numbers.size > 2) return null
        if (name.isEmpty()) {
            // "سورة 18", "surah 18 10".
            if (!marked || numbers.isEmpty()) return null
            val surah = numbers[0].takeIf { it in 1..surahs.count } ?: return null
            return if (numbers.size == 1) NoorIntent.QuranSurah(surah, open) else ayahs(surah, numbers[1], null)
        }
        // A name needs "surah" or an ayah number: "العصر" on its own is a prayer, "الفيل" may be an app.
        if (name.size > 4 || (!marked && numbers.isEmpty())) return null
        val surah = surahs.find(name.joinToString(" ")) ?: return null
        return when (numbers.size) {
            0 -> NoorIntent.QuranSurah(surah, open)
            1 -> ayahs(surah, numbers[0], null)
            else -> ayahs(surah, numbers[0], numbers[1])
        }
    }

    private fun ayahs(surah: Int, from: Int, to: Int?): NoorIntent? {
        if (!surahs.isValid(surah, from)) return null
        val last = (to ?: from).coerceIn(from, surahs.ayahCount(surah))
        return NoorIntent.QuranAyahs(surah, from, last)
    }

    private fun quranSearch(text: Text): NoorIntent? {
        for (pattern in QURAN_SEARCH) {
            val group = pattern.find(text.normalized)?.groups?.get(1) ?: continue
            val words = text.original(group.range)
            if (words.count(Char::isLetter) >= MIN_SEARCH_LETTERS) return NoorIntent.QuranSearch(words)
        }
        return null
    }

    // ---- Conversation ----

    private fun greeting(text: Text): NoorIntent? {
        if (text.size > 6) return null
        return when {
            SALAM.any { text.startsWith(it) } -> NoorIntent.Greeting(Kind.SALAM)
            THANKS.any { text.find(it) != null } -> NoorIntent.Greeting(Kind.THANKS)
            text.matches(HELLO) -> NoorIntent.Greeting(Kind.HELLO)
            else -> null
        }
    }

    /** "كم 15 × 4", "احسب 120 على 8", "15% من 300", "what is 2^10": the search field's calculator. */
    private fun calculation(text: Text): NoorIntent? {
        val typed = withAsciiDigits(text.original(0)).replace(CALC_PREFIX, "").replace(CALC_SUFFIX, "")
        if (typed.none(Char::isDigit)) return null
        val expression = spokenOperators(typed)
        return Calculator.evaluate(expression)?.let { NoorIntent.Calculate(expression) }
    }

    /** "15 في 4" is 15 × 4, "15% من 300" is 15% × 300: operators said in words, as people say them. */
    private fun spokenOperators(typed: String): String {
        val out = mutableListOf<String>()
        for (token in typed.split(WHITESPACE)) {
            if (token.isEmpty()) continue
            val word = ArabicText.normalize(token)
            val symbol = when {
                word in PLUS_WORDS -> "+"
                word in MINUS_WORDS -> "-"
                word in TIMES_WORDS -> "*"
                word in DIVIDE_WORDS -> "/"
                word in POWER_WORDS -> "^"
                word in OF_WORDS && out.lastOrNull()?.endsWith('%') == true -> "*"
                word in JOINING_WORDS -> ""
                else -> token
            }
            // "مضروب في", "multiplied by": one operator said in two words.
            if (symbol.isEmpty() || (symbol.length == 1 && symbol in "+-*/^" && out.lastOrNull() == symbol)) continue
            out += symbol
        }
        return out.joinToString(" ")
    }

    // ---- Adhkar, prayer, date, time and battery ----

    /** "أذكار الصباح", "دعاء السفر", "اعرض أذكار النوم", "morning adhkar"; "الأذكار" alone opens the page. */
    private fun adhkar(text: Text): NoorIntent? {
        val words = text.words.filterNot { it in VERB_WORDS || it in FILLERS }
        if (words.none { it in ADHKAR_WORDS }) return null
        if (words.first() !in ADHKAR_WORDS && words.size > 3) return null
        if (words.all { it in ADHKAR_WORDS }) return NoorIntent.OpenPage(NoorPage.ADHKAR)
        return NoorIntent.Adhkar(words.joinToString(" "))
    }

    private fun prayer(text: Text): NoorIntent? {
        if (text.size <= 7 && PRAYER_TIMES.any { text.find(it) != null }) return NoorIntent.PrayerTimes
        if (text.size <= 7 && NEXT_PRAYER.any { text.find(it) != null }) return NoorIntent.PrayerTime(null)
        val named = PRAYER_NAMES.entries.firstOrNull { (_, names) -> names.any { text.find(it) != null } }?.key ?: return null
        // "متى العصر", "صلاة الفجر", "كم باقي على المغرب"; not "كم ركعة صلاة الفجر".
        val asking = text.size <= 2 || text.words.any { it in TIME_WORDS }
        return if (asking && text.size <= 6) NoorIntent.PrayerTime(named) else null
    }

    private fun device(text: Text): NoorIntent? = when {
        text.matches(HIJRI) -> NoorIntent.HijriDate
        text.matches(TODAY) -> NoorIntent.Today
        text.matches(TIME) -> NoorIntent.Time
        text.matches(BATTERY) -> NoorIntent.Battery
        else -> null
    }

    // ---- Tasks, tools, search and opening ----

    private fun task(text: Text): NoorIntent? {
        if (text.matches(LIST_TASKS)) return NoorIntent.ListTasks
        for (pattern in ADD_TASK) {
            val group = pattern.find(text.normalized)?.groups?.get(1) ?: continue
            val title = text.original(group.range)
            if (title.isNotBlank()) return NoorIntent.AddTask(title)
        }
        for (pattern in COMPLETE_TASK) {
            val group = pattern.find(text.normalized)?.groups?.get(1) ?: continue
            val title = text.original(group.range)
            if (title.isNotBlank()) return NoorIntent.CompleteTask(title)
        }
        return null
    }

    private fun suggestsTools(text: Text): Boolean =
        text.matches(SUGGEST_TOOLS) ||
            (text.size <= 6 && text.words.any { it in SUGGEST_VERBS } && text.words.any { it in TOOL_WORDS })

    private fun search(text: Text): NoorIntent? {
        val verb = SEARCH_VERBS.firstOrNull { text.startsWith(it) } ?: return null
        val query = text.original(verb.size)
        return if (query.isNotBlank()) NoorIntent.Search(query) else null
    }

    private fun open(text: Text): NoorIntent? {
        val verb = OPEN_VERBS.firstOrNull { text.startsWith(it) } ?: return null
        if (text.size == verb.size) return null
        pageNamed(text.words.drop(verb.size).joinToString(" "))?.let { return NoorIntent.OpenPage(it) }
        val name = text.original(verb.size)
        return if (name.isNotBlank()) NoorIntent.OpenApp(name) else null
    }

    /**
     * What the user typed, word by word: normalised [words] to match (without "يا نور", "من فضلك"
     * and the like), and the user's own words to quote, so an app name or a task keeps its spelling,
     * capitals and digits ("WhatsApp", "اشتري ٣ كيلو").
     */
    private class Text(input: String) {
        private val tokens: List<String> = input.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        private val all: List<String>
        private val owner: List<Int>
        private val start: Int
        private val end: Int

        init {
            val all = mutableListOf<String>()
            val owner = mutableListOf<Int>()
            tokens.forEachIndexed { index, token ->
                for (word in words(token)) {
                    all += word
                    owner += index
                }
            }
            var start = 0
            var end = all.size
            var changed = true
            while (changed) {
                changed = false
                for (opener in OPENERS) {
                    if (end - start > opener.size && all.subList(start, start + opener.size) == opener) {
                        start += opener.size
                        changed = true
                    }
                }
                for (closer in CLOSERS) {
                    if (end - start > closer.size && all.subList(end - closer.size, end) == closer) {
                        end -= closer.size
                        changed = true
                    }
                }
            }
            this.all = all
            this.owner = owner
            this.start = start
            this.end = end
        }

        val words: List<String> = all.subList(start, end)
        val size: Int get() = words.size
        val normalized: String = words.joinToString(" ")

        /** [words] without question and filler words: "ما التاريخ الهجري اليوم" reads "التاريخ الهجري". */
        private val core: String = words.filterNot { it in FILLERS || it in SHOW_WORDS }.joinToString(" ")

        /** The whole text is one of [phrases], with or without filler words. */
        fun matches(phrases: Set<String>): Boolean = normalized in phrases || core in phrases

        fun startsWith(phrase: List<String>): Boolean = size >= phrase.size && words.subList(0, phrase.size) == phrase

        /** Where [phrase] starts in [words], or null. */
        fun find(phrase: List<String>): Int? {
            if (phrase.isEmpty() || phrase.size > size) return null
            return (0..size - phrase.size).firstOrNull { words.subList(it, it + phrase.size) == phrase }
        }

        /** The user's own words for [words] from [from] until [to]. */
        fun original(from: Int, to: Int = size): String {
            if (from >= to) return ""
            val a = start + from
            val b = start + to
            val first = owner[a]
            val last = owner[b - 1]
            // A word that is part of a longer token ("e-book", "2:255") can't be quoted on its own.
            val whole = (a == 0 || owner[a - 1] != first) && (b == all.size || owner[b] != last)
            val text = if (whole) tokens.subList(first, last + 1).joinToString(" ") else words.subList(from, to).joinToString(" ")
            return text.trim { it.isWhitespace() || it in EDGE_PUNCTUATION }
        }

        /** The user's own words for the characters [range] of [normalized], which start and end on words. */
        fun original(range: IntRange): String {
            val from = normalized.substring(0, range.first).count { it == ' ' }
            val to = normalized.substring(0, range.last + 1).trimEnd().count { it == ' ' } + 1
            return original(from, to)
        }
    }

    private companion object {
        const val MIN_SEARCH_LETTERS = 3

        val WHITESPACE = Regex("""\s+""")
        val PUNCTUATION = Regex("""[؟?!،,؛;:"'’“”«»()\[\]{}…*]""")
        const val EDGE_PUNCTUATION = "؟?!.،,؛;:\"'’“”«»…"
        val REFERENCE = Regex("""(?<!\d)(\d{1,3})\s*:\s*(\d{1,3})(?:\s*[-–—]\s*(\d{1,3}))?(?!\d)""")

        fun words(text: String): List<String> =
            ArabicText.normalize(text.replace(PUNCTUATION, " ")).split(' ').filter { it.isNotEmpty() }

        fun phrase(text: String): List<String> = words(text)
        fun phrases(vararg items: String): List<List<String>> = items.map(::phrase).sortedByDescending { it.size }
        fun set(vararg items: String): Set<String> = items.map { words(it).joinToString(" ") }.toSet()

        fun withAsciiDigits(text: String): String = buildString(text.length) {
            for (c in text) {
                append(
                    when (c) {
                        in '٠'..'٩' -> '0' + (c - '٠')
                        in '۰'..'۹' -> '0' + (c - '۰')
                        else -> c
                    },
                )
            }
        }

        val OPENERS = phrases(
            "يا نور", "نور", "من فضلك", "لو سمحت", "لو سمحتي", "رجاء", "رجاءً", "ممكن", "أريد أن", "أريد", "أبغى", "ابي",
            "عايز", "عاوز", "عايزة", "عاوزة", "حابب", "please", "hey noor", "hi noor", "noor", "can you", "could you",
            "would you", "i want to", "i want", "i'd like to", "id like to",
        )
        val CLOSERS = phrases("يا نور", "من فضلك", "لو سمحت", "لو سمحتي", "please", "for me", "now", "الآن", "دلوقتي", "بسرعة")

        /** Question and filler words, dropped when a whole text is compared with a phrase. */
        val FILLERS: Set<String> = set(
            "ما", "ماذا", "كم", "كام", "قديش", "هو", "هي", "هل", "ايش", "وش", "اليوم", "النهارده", "النهاردة", "الآن",
            "الان", "دلوقتي", "حاليا", "حالياً", "قل", "قولي", "لي", "أعرف", "عرفني", "بكم",
            "what", "whats", "s", "is", "are", "the", "a", "today", "todays", "now", "current", "currently",
            "tell", "me", "it", "my", "please", "how", "much", "many",
        )
        val SHOW_WORDS = set("اعرض", "عرض", "ورني", "وريني", "أرني", "هات", "show", "display", "give")

        val OPEN_VERBS = phrases(
            "افتح لي", "افتحلي", "افتح", "فتح", "تفتح لي", "تفتحلي", "تفتح", "شغل لي", "شغللي", "شغل", "تشغل", "اذهب إلى",
            "روح على", "روح ل", "روح", "انتقل إلى", "خذني إلى", "وديني على", "وديني", "open up", "open", "launch", "start",
            "run", "go to", "take me to",
        )
        val READ_VERBS = phrases(
            "اقرأ لي", "اقرالي", "اقرأ", "رتل", "اتل", "اعرض لي", "اعرض", "ورني", "وريني", "أرني", "هات", "read", "recite",
            "show me", "show", "display",
        )
        val VERBS = (OPEN_VERBS + READ_VERBS).sortedByDescending { it.size }
        val VERB_WORDS: Set<String> = VERBS.flatten().toSet()

        val QURAN_WORDS = set("سورة", "سورت", "آية", "الآية", "آيه", "قرآن", "القرآن", "مصحف", "المصحف", "الكريم", "surah", "sura", "surat", "ayah", "aya", "verse", "quran", "koran")
        val SURAH_WORDS = set("سورة", "سورت", "surah", "sura", "surat")
        val AYAH_WORDS = set("آية", "الآية", "آيات", "الآيات", "رقم", "من", "إلى", "حتى", "ayah", "aya", "ayat", "verse", "verses", "number", "from", "to")
        val AROUND_QURAN: Set<String> = VERB_WORDS + FILLERS + QURAN_WORDS + AYAH_WORDS

        val FAMOUS: List<Pair<List<List<String>>, NoorIntent>> = listOf(
            phrases("آية الكرسي", "ayat al kursi", "ayatul kursi", "ayat ul kursi", "ayat alkursi", "ayat kursi") to NoorIntent.QuranAyahs(2, 255),
            phrases(
                "خواتيم البقرة", "خواتيم سورة البقرة", "آخر البقرة", "آخر آيتين من البقرة", "آخر آيتين من سورة البقرة",
                "last two verses of al baqarah", "last two ayahs of al baqarah",
            ) to NoorIntent.QuranAyahs(2, 285, 286),
            phrases("آية النور", "ayat an nur") to NoorIntent.QuranAyahs(24, 35),
            phrases("آية الدين", "ayat ad dayn") to NoorIntent.QuranAyahs(2, 282),
        )

        val QURAN_SEARCH = listOf(
            Regex("""^(?:ابحث|بحث|دور|فتش)(?: لي)? (?:في )?(?:ب|ف)?(?:ال)?(?:قران|مصحف)(?: الكريم)? (?:عن |علي )?(.+)$"""),
            Regex("""^(?:ايات|الايات) (?:عن|فيها|تتحدث عن|تذكر|بها|فيها كلمه) (.+)$"""),
            Regex("""^(?:search|find|look up) (?:in )?(?:the )?quran (?:for )?(.+)$"""),
            Regex("""^(?:verses?|ayat|ayahs?) (?:about|on|with|mentioning|containing) (.+)$"""),
        )

        val SALAM = phrases("السلام عليكم", "سلام عليكم", "السلام", "assalamu alaikum", "as salamu alaykum", "assalamualaikum", "salam alaikum", "salam", "salaam")
        val HELLO = set(
            "مرحبا", "مرحباً", "أهلا", "أهلاً", "اهلين", "هلا", "هاي", "صباح الخير", "مساء الخير", "صباح النور", "مساء النور",
            "كيف حالك", "كيفك", "ازيك", "عامل ايه", "hi", "hello", "hey", "good morning", "good evening", "how are you",
        )
        val THANKS = phrases("شكرا", "شكراً", "شكرا لك", "جزاك الله خيرا", "جزاك الله خير", "بارك الله فيك", "مشكور", "تسلم", "thanks", "thank you", "jazakallah", "jazak allah")
        val HELP = set(
            "مساعدة", "ساعدني", "ماذا تستطيع", "ماذا تستطيع أن تفعل", "ماذا تفعل", "ماذا يمكنك", "ماذا يمكنك أن تفعل",
            "ايش تقدر تسوي", "وش تقدر تسوي", "تقدر تعمل ايه", "بتعمل ايه", "من أنت", "مين انت", "انت مين", "عرفني بنفسك",
            "الأوامر", "help", "what can you do", "who are you", "how can you help", "how can you help me", "commands",
        )

        val PLUS_WORDS = set("زائد", "زايد", "plus", "and")
        val MINUS_WORDS = set("ناقص", "minus")
        val TIMES_WORDS = set("في", "ضرب", "مضروب", "times", "multiplied")
        val DIVIDE_WORDS = set("على", "مقسوم", "قسمة", "divided", "over")
        val POWER_WORDS = set("أس", "power")
        val OF_WORDS = set("من", "of")
        val JOINING_WORDS = set("by", "to", "the")
        val CALC_PREFIX = Regex(
            """^\s*(?:كم يساوي|كم تساوي|كم|كام|احسب لي|احسبلي|احسب|إحسب|ما ناتج|ناتج|ما هو ناتج|ما قيمة|قيمة|calculate|compute|what is|what's|whats|how much is)\s+""",
            RegexOption.IGNORE_CASE,
        )
        val CALC_SUFFIX = Regex("""(?:\s*(?:=|يساوي|تساوي|بكم|كم|كام|equals|؟|\?))+\s*$""", RegexOption.IGNORE_CASE)

        val ADHKAR_WORDS = set(
            "أذكار", "الأذكار", "دعاء", "الدعاء", "أدعية", "الأدعية", "adhkar", "azkar", "athkar", "dua", "duaa", "duas",
            "supplication", "supplications",
        )

        val PRAYER_TIMES = phrases(
            "مواقيت الصلاة", "أوقات الصلاة", "مواعيد الصلاة", "جدول الصلاة", "مواقيت الصلوات", "أوقات الصلوات", "مواعيد الصلوات",
            "مواقيت اليوم", "prayer times", "salah times", "salat times", "prayer schedule", "prayer timetable",
        )
        val NEXT_PRAYER = phrases(
            "الصلاة القادمة", "الصلاة الجاية", "الصلاة التالية", "الأذان القادم", "الأذان الجاي", "الأذان التالي", "متى الأذان",
            "امتى الأذان", "متى الصلاة", "امتى الصلاة", "باقي على الصلاة", "باقي على الأذان", "بقي على الصلاة", "بقي على الأذان",
            "فاضل على الصلاة", "فاضل على الأذان", "next prayer", "next salah", "next adhan", "next azan",
        )
        val PRAYER_NAMES: Map<Prayer, List<List<String>>> = mapOf(
            Prayer.FAJR to phrases("الفجر", "فجر", "صلاة الصبح", "fajr", "fajer"),
            Prayer.SUNRISE to phrases("الشروق", "شروق", "sunrise", "shuruq"),
            Prayer.DHUHR to phrases("الظهر", "ظهر", "dhuhr", "zuhr", "duhr", "zohr", "dhuhur"),
            Prayer.ASR to phrases("العصر", "عصر", "asr"),
            Prayer.MAGHRIB to phrases("المغرب", "مغرب", "maghrib", "magrib"),
            Prayer.ISHA to phrases("العشاء", "عشاء", "isha", "ishaa"),
        )
        val TIME_WORDS = set("متى", "امتى", "موعد", "ميعاد", "وقت", "باقي", "بقي", "فاضل", "متبقي", "يؤذن", "أذان", "when", "time", "left", "until")

        val HIJRI = set(
            "التاريخ الهجري", "تاريخ الهجري", "تاريخ هجري", "الهجري", "هجري", "بالهجري", "التاريخ بالهجري", "اليوم بالهجري",
            "hijri", "hijri date", "islamic date", "date in hijri",
        )
        val TODAY = set(
            "التاريخ", "تاريخ", "يوم ايه", "التاريخ ايه", "أي يوم", "التاريخ الميلادي", "تاريخ ميلادي",
            "date", "day", "date and day", "gregorian date", "what day is it", "what is the date", "what's the date",
        )
        val TIME = set("الساعة", "ساعة", "الوقت", "time", "what time is it", "the time")
        val BATTERY = set(
            "البطارية", "بطارية", "نسبة البطارية", "نسبة الشحن", "الشحن", "شحن البطارية", "حالة البطارية", "باقي في البطارية",
            "فاضل في البطارية", "battery", "battery level", "battery percentage", "battery status", "charge", "charge level",
        )

        val LIST_TASKS = set("مهامي", "المهام", "قائمة المهام", "قائمة مهامي", "مهام", "tasks", "my tasks", "todo", "todo list", "to do list", "to do", "to dos", "todos")
        val ADD_TASK = listOf(
            Regex("""^(?:اضف|ضيف|سجل|اكتب|حط)? ?مهمه(?: جديده)?(?: باسم| اسمها)? (.+)$"""),
            Regex("""^(?:اضف|ضيف|سجل|حط) (.+) (?:الي|ل|في|علي) (?:المهام|قائمه المهام|مهامي)$"""),
            Regex("""^(?:add|new|create) (?:a )?(?:task|todo|to do)(?: called| named)? (.+)$"""),
            Regex("""^add (.+) to (?:my )?(?:tasks|todo|to do|todo list|to do list|list)$"""),
            Regex("""^todo (.+)$"""),
        )
        val COMPLETE_TASK = listOf(
            Regex("""^(?:انتهيت من|خلصت من|انجزت|انهيت|خلصت|اكملت) (?:مهمه )?(.+)$"""),
            Regex("""^(?:complete|finished|completed) (?:task )?(.+)$"""),
            Regex("""^mark (?:task )?(.+?) (?:as )?(?:done|complete|completed)$"""),
            Regex("""^done (?:with )?(.+)$"""),
        )

        val SUGGEST_TOOLS = set("اقترح أدوات", "اقترح لي أدوات", "أدوات مقترحة", "ماذا أضيف", "ايش أضيف", "أضيف ايه", "suggest tools", "suggest widgets", "recommend widgets", "what widgets", "what should i add")
        val SUGGEST_VERBS = set("اقترح", "اقترحلي", "رشح", "suggest", "recommend")
        val TOOL_WORDS = set("أداة", "أدوات", "الأدوات", "ويدجت", "الويدجت", "tool", "tools", "widget", "widgets")

        val SEARCH_VERBS = phrases(
            "ابحث في الجهاز عن", "ابحث لي عن", "ابحث عن", "ابحث على", "ابحث", "دور لي على", "دورلي على", "دور على", "دور",
            "فتش عن", "search for", "search", "find", "look up", "lookup",
        )

        val PAGES: Map<NoorPage, Set<String>> = mapOf(
            NoorPage.QIBLA to set("قبلة", "القبلة", "اتجاه القبلة", "البوصلة", "بوصلة القبلة", "qibla", "qibla direction", "kaaba direction"),
            NoorPage.QURAN to set("المصحف", "مصحف", "القرآن", "القرآن الكريم", "قرآن", "quran", "the quran", "mushaf"),
            NoorPage.ADHKAR to set("الأذكار", "أذكار", "حصن المسلم", "adhkar", "azkar", "hisn al muslim"),
            NoorPage.TASBIH to set("المسبحة", "مسبحة", "السبحة", "التسبيح", "عداد التسبيح", "tasbih", "tasbeeh", "misbaha"),
            NoorPage.HIJRI_CALENDAR to set("التقويم الهجري", "تقويم هجري", "التقويم الإسلامي", "hijri calendar", "islamic calendar"),
            NoorPage.PRAYER_TIMES to set("صفحة مواقيت الصلاة", "جدول المواقيت", "صفحة الصلاة"),
            NoorPage.NIGHT_CLOCK to set("الساعة الليلية", "ساعة الليل", "شاشة الليل", "night clock", "bedside clock"),
            NoorPage.ISLAMIC_CENTER to set("المركز الإسلامي", "إسلاميات", "islamic center", "islamic centre"),
            NoorPage.SMART_TOOLS to set("الأدوات الذكية", "الأدوات", "الويدجت", "smart tools", "widgets"),
            NoorPage.APP_LIBRARY to set("مكتبة التطبيقات", "كل التطبيقات", "جميع التطبيقات", "app library", "all apps"),
            NoorPage.NOOR_SETTINGS to set("إعدادات نور", "اعدادات المشغل", "إعدادات الواجهة", "noor settings", "launcher settings"),
            NoorPage.DRIVING_MODE to set("وضع القيادة", "وضع السيارة", "شاشة القيادة", "driving mode", "car mode", "drive mode"),
            NoorPage.SPACES to set("مساحات نور", "المساحات", "noor spaces", "spaces"),
            // On their own these list the tasks in the answer; "افتح المهام" opens their page.
            NoorPage.TASKS to set("المهام", "مهامي", "قائمة المهام", "صفحة المهام", "tasks", "my tasks", "tasks page", "todo list", "to do list"),
            NoorPage.AI_SETTINGS to set("إعدادات المساعد", "إعدادات نور الذكي", "إعدادات noor ai", "ai settings", "assistant settings", "noor ai settings"),
        )
    }
}
