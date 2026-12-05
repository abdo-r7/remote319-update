package com.noor.launcher.core.ai

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.ai.local.IntentParser
import com.noor.launcher.core.ai.local.NoorIntent
import com.noor.launcher.core.ai.local.NoorIntent.Greeting.Kind
import com.noor.launcher.core.ai.local.NoorPage
import com.noor.launcher.core.ai.local.SurahIndex
import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.islamic.quran.QuranMetadata
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.testing.DiskIslamicAssets
import org.junit.Test

/** What NOOR understands on the phone, and what it leaves to the online assistant. */
class IntentParserTest {

    private val surahs = SurahIndex(QuranMetadata.parse(DiskIslamicAssets.read(IslamicAssets.QURAN_METADATA)))
    private val parser = IntentParser(surahs)

    private fun assertParses(cases: Map<String, NoorIntent?>) {
        cases.forEach { (input, expected) -> assertWithMessage(input).that(parser.parse(input)).isEqualTo(expected) }
    }

    @Test
    fun `surahs are found by their Arabic, Latin and other names`() {
        mapOf(
            "البقرة" to 2, "بقرة" to 2, "Al-Baqarah" to 2, "baqara" to 2, "albaqara" to 2,
            "آل عمران" to 3, "ال عمران" to 3, "Al Imran" to 3,
            "الفاتحة" to 1, "Al-Faatiha" to 1, "fatihah" to 1, "أم الكتاب" to 1,
            "يس" to 36, "ياسين" to 36, "Yaseen" to 36, "yasin" to 36,
            "تبارك" to 67, "الملك" to 67, "عم" to 78, "الإسراء" to 17, "بني إسرائيل" to 17, "114" to 114,
        ).forEach { (name, surah) -> assertWithMessage(name).that(surahs.find(name)).isEqualTo(surah) }
        listOf("115", "0", "xyz", "", "واتساب").forEach { assertWithMessage(it).that(surahs.find(it)).isNull() }
    }

    @Test
    fun `famous ayahs by name, but a question about them is not a command`() {
        assertParses(
            mapOf(
                "آية الكرسي" to NoorIntent.QuranAyahs(2, 255),
                "اقرأ آية الكرسي من فضلك" to NoorIntent.QuranAyahs(2, 255),
                "Ayat al-Kursi" to NoorIntent.QuranAyahs(2, 255),
                "خواتيم سورة البقرة" to NoorIntent.QuranAyahs(2, 285, 286),
                "آية النور" to NoorIntent.QuranAyahs(24, 35),
                "ما فضل آية الكرسي" to null,
            ),
        )
    }

    @Test
    fun `references in numbers, only next to words about the Quran`() {
        assertParses(
            mapOf(
                "2:255" to NoorIntent.QuranAyahs(2, 255),
                "٢:٢٥٥" to NoorIntent.QuranAyahs(2, 255),
                "البقرة 2:255" to NoorIntent.QuranAyahs(2, 255),
                "آية 18:10" to NoorIntent.QuranAyahs(18, 10),
                "1:1-7" to NoorIntent.QuranAyahs(1, 1, 7),
                "2:280-500" to NoorIntent.QuranAyahs(2, 280, 286),
                "2:300" to null,
                "ذكرني الساعة 10:30" to null,
            ),
        )
        assertThat(parser.parse("الفجر 5:30")).isNotInstanceOf(NoorIntent.QuranAyahs::class.java)
    }

    @Test
    fun `surahs and ayahs by name`() {
        assertParses(
            mapOf(
                "سورة الكهف" to NoorIntent.QuranSurah(18, open = false),
                "سوره الكهف" to NoorIntent.QuranSurah(18, open = false),
                "اعرض سورة الملك" to NoorIntent.QuranSurah(67, open = false),
                "افتح سورة يس" to NoorIntent.QuranSurah(36, open = true),
                "Surah Al-Kahf" to NoorIntent.QuranSurah(18, open = false),
                "سورة 18" to NoorIntent.QuranSurah(18, open = false),
                "البقرة 255" to NoorIntent.QuranAyahs(2, 255),
                "albaqarah 255" to NoorIntent.QuranAyahs(2, 255),
                "سورة البقرة آية 255" to NoorIntent.QuranAyahs(2, 255),
                "الآية 255 من سورة البقرة" to NoorIntent.QuranAyahs(2, 255),
                "الكهف من 1 إلى 10" to NoorIntent.QuranAyahs(18, 1, 10),
                "surah yasin 1-5" to NoorIntent.QuranAyahs(36, 1, 5),
                "تفسير سورة الفاتحة" to null,
                "ما فضل سورة الكهف" to null,
            ),
        )
    }

    @Test
    fun `searching the Quran`() {
        assertParses(
            mapOf(
                "ابحث في القرآن عن الصبر" to NoorIntent.QuranSearch("الصبر"),
                "ابحث بالمصحف عن الرحمة" to NoorIntent.QuranSearch("الرحمة"),
                "آيات عن الصبر" to NoorIntent.QuranSearch("الصبر"),
                "search the quran for mercy" to NoorIntent.QuranSearch("mercy"),
            ),
        )
    }

    @Test
    fun `a prayer name asks for its time, unless it names a surah or adhkar`() {
        assertParses(
            mapOf(
                "متى العصر" to NoorIntent.PrayerTime(Prayer.ASR),
                "العصر" to NoorIntent.PrayerTime(Prayer.ASR),
                "صلاة الفجر" to NoorIntent.PrayerTime(Prayer.FAJR),
                "كم باقي على المغرب" to NoorIntent.PrayerTime(Prayer.MAGHRIB),
                "when is maghrib" to NoorIntent.PrayerTime(Prayer.MAGHRIB),
                "مواقيت الصلاة" to NoorIntent.PrayerTimes,
                "prayer times" to NoorIntent.PrayerTimes,
                "متى الأذان" to NoorIntent.PrayerTime(null),
                "الصلاة الجاية امتى" to NoorIntent.PrayerTime(null),
                "سورة العصر" to NoorIntent.QuranSurah(103, open = false),
                "أذكار المغرب" to NoorIntent.Adhkar("اذكار المغرب"),
                "كم ركعة صلاة الفجر" to null,
            ),
        )
    }

    @Test
    fun `adhkar by chapter, and the page on its own`() {
        assertParses(
            mapOf(
                "أذكار الصباح" to NoorIntent.Adhkar("اذكار الصباح"),
                "اعرض أذكار النوم" to NoorIntent.Adhkar("اذكار النوم"),
                "دعاء السفر" to NoorIntent.Adhkar("دعاء السفر"),
                "morning adhkar" to NoorIntent.Adhkar("morning adhkar"),
                "الأذكار" to NoorIntent.OpenPage(NoorPage.ADHKAR),
                // A chapter NOOR may not have: if Hisn al-Muslim has none, the online assistant answers.
                "ما هو الدعاء المستجاب" to NoorIntent.Adhkar("الدعاء المستجاب"),
            ),
        )
    }

    @Test
    fun `date, time and battery, but not questions about them`() {
        assertParses(
            mapOf(
                "كم الساعة" to NoorIntent.Time,
                "الساعة كام" to NoorIntent.Time,
                "what time is it" to NoorIntent.Time,
                "ما التاريخ الهجري اليوم" to NoorIntent.HijriDate,
                "hijri date" to NoorIntent.HijriDate,
                "تاريخ اليوم" to NoorIntent.Today,
                "what's the date today" to NoorIntent.Today,
                "البطارية كام" to NoorIntent.Battery,
                "battery level" to NoorIntent.Battery,
                "متى بدأ التاريخ الهجري" to null,
                "كيف أحافظ على البطارية" to null,
            ),
        )
    }

    @Test
    fun `sums typed or said in words`() {
        assertParses(
            mapOf(
                "كم 15 × 4" to NoorIntent.Calculate("15 × 4"),
                "احسب 120 على 8" to NoorIntent.Calculate("120 / 8"),
                "15% من 300" to NoorIntent.Calculate("15% * 300"),
                "5 زائد 7؟" to NoorIntent.Calculate("5 + 7"),
                "what is 2^10" to NoorIntent.Calculate("2^10"),
                "١٢ ÷ ٤" to NoorIntent.Calculate("12 ÷ 4"),
                "18" to null,
                "010-1234-5678" to null,
            ),
        )
    }

    @Test
    fun `tasks keep the words as the user wrote them`() {
        assertParses(
            mapOf(
                "أضف مهمة شراء الخبز" to NoorIntent.AddTask("شراء الخبز"),
                "مهمة جديدة: الاتصال بأمي" to NoorIntent.AddTask("الاتصال بأمي"),
                "أضف مراجعة الدرس إلى المهام" to NoorIntent.AddTask("مراجعة الدرس"),
                "add task Buy Milk please" to NoorIntent.AddTask("Buy Milk"),
                "add task اشتري ٣ كيلو" to NoorIntent.AddTask("اشتري ٣ كيلو"),
                "مهامي" to NoorIntent.ListTasks,
                "اعرض مهامي" to NoorIntent.ListTasks,
                "show my tasks" to NoorIntent.ListTasks,
                "أنجزت شراء الخبز" to NoorIntent.CompleteTask("شراء الخبز"),
                "خلصت من المذاكرة" to NoorIntent.CompleteTask("المذاكرة"),
                "mark Buy Milk as done" to NoorIntent.CompleteTask("Buy Milk"),
            ),
        )
    }

    @Test
    fun `opening apps and NOOR's pages`() {
        assertParses(
            mapOf(
                "افتح واتساب" to NoorIntent.OpenApp("واتساب"),
                "open WhatsApp" to NoorIntent.OpenApp("WhatsApp"),
                "يا نور ممكن تفتح يوتيوب" to NoorIntent.OpenApp("يوتيوب"),
                "عاوز افتح الكاميرا" to NoorIntent.OpenApp("الكاميرا"),
                "افتح الإعدادات" to NoorIntent.OpenApp("الإعدادات"),
                "افتح القبلة" to NoorIntent.OpenPage(NoorPage.QIBLA),
                "القبلة" to NoorIntent.OpenPage(NoorPage.QIBLA),
                "افتح المصحف" to NoorIntent.OpenPage(NoorPage.QURAN),
                "المسبحة" to NoorIntent.OpenPage(NoorPage.TASBIH),
                "التقويم الهجري" to NoorIntent.OpenPage(NoorPage.HIJRI_CALENDAR),
                "إعدادات نور" to NoorIntent.OpenPage(NoorPage.NOOR_SETTINGS),
                "open smart tools" to NoorIntent.OpenPage(NoorPage.SMART_TOOLS),
                "افتح وضع القيادة" to NoorIntent.OpenPage(NoorPage.DRIVING_MODE),
                "driving mode" to NoorIntent.OpenPage(NoorPage.DRIVING_MODE),
                "مساحات نور" to NoorIntent.OpenPage(NoorPage.SPACES),
                "افتح المهام" to NoorIntent.OpenPage(NoorPage.TASKS),
                "open my tasks" to NoorIntent.OpenPage(NoorPage.TASKS),
                // On its own, the word lists the tasks in the answer instead.
                "المهام" to NoorIntent.ListTasks,
                "افتح" to null,
            ),
        )
    }

    @Test
    fun `search, greetings, help and tool suggestions`() {
        assertParses(
            mapOf(
                "ابحث عن أحمد" to NoorIntent.Search("أحمد"),
                "search for Ahmed" to NoorIntent.Search("Ahmed"),
                "السلام عليكم" to NoorIntent.Greeting(Kind.SALAM),
                "السلام عليكم ورحمة الله وبركاته" to NoorIntent.Greeting(Kind.SALAM),
                "مرحبا" to NoorIntent.Greeting(Kind.HELLO),
                "شكرا يا نور" to NoorIntent.Greeting(Kind.THANKS),
                "جزاك الله خيرا" to NoorIntent.Greeting(Kind.THANKS),
                "ماذا تستطيع أن تفعل" to NoorIntent.Help,
                "help" to NoorIntent.Help,
                "اقترح أدوات" to NoorIntent.SuggestTools,
                "suggest some widgets" to NoorIntent.SuggestTools,
            ),
        )
    }

    @Test
    fun `a greeting before a command answers the command`() {
        assertThat(parser.parse("السلام عليكم، افتح المصحف")).isEqualTo(NoorIntent.OpenPage(NoorPage.QURAN))
        assertThat(parser.startsWithSalam("السلام عليكم، افتح المصحف")).isTrue()
        assertThat(parser.startsWithSalam("افتح المصحف")).isFalse()
    }

    @Test
    fun `questions and requests NOOR can't do itself go on`() {
        listOf(
            "ما حكم صيام يوم الجمعة منفردا",
            "اكتب لي رسالة لمديري",
            "what is the capital of Egypt",
            "help me write an email",
            "لماذا السماء زرقاء",
            "كيف أصلي صلاة الاستخارة",
            "الكهف",
            "",
            "؟",
        ).forEach { assertWithMessage(it).that(parser.parse(it)).isNull() }
        assertThat(parser.surahNamed("الكهف")).isEqualTo(18)
        assertThat(parser.surahNamed("18")).isNull()
    }
}
