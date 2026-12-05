package com.noor.launcher.core.ai

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.answer.AnswerCodec
import com.noor.launcher.core.ai.answer.LocalAnswer
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.DiskIslamicAssets
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** NOOR AI's answers on the phone: quoted from NOOR's own data, in Arabic by default. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ar")
class LocalAssistantTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
    private val time = FakeTimeSource()
    private val hijri = JavaTimeHijriConverter()
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val settings = FakeSettingsRepository(NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)))
    private val quran = AssetQuranRepository(DiskIslamicAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
    private val adhkar = AssetAdhkarRepository(DiskIslamicAssets, Dispatchers.Unconfined)
    private val whatsapp = testApp("com.whatsapp", "WhatsApp")
    private val apps = FakeAppsRepository(
        listOf(whatsapp, testApp("com.google.android.youtube", "YouTube"), testApp("com.transsion.camera", "الكاميرا"), testApp("com.other.camera", "الكاميرا")),
    )
    private val hidden = FakeHiddenAppsRepository()
    private val tasks = FakeTasksRepository()
    private val tools = FakeSmartToolsRepository(listOf(SmartWidget.Noor(1, NoorWidgetKind.PRAYER, WidgetSize.MEDIUM)))
    private val assistant = LocalAssistant(
        context, quran, adhkar, PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), hijri,
        apps, hidden, tasks, tools, FakeBatteryStatus(), settings, time,
    )

    @After
    fun close() = db.close()

    private fun ask(text: String, handOff: Boolean = false): LocalAnswer? = runBlocking {
        assistant.understand(text)?.let { assistant.answer(it, handOff) }
    }

    private fun answer(text: String): LocalAnswer = checkNotNull(ask(text)) { "no answer to $text" }

    @Test
    fun `an ayah is quoted exactly as the mushaf has it, with its reference`() = runBlocking {
        val reply = answer("آية الكرسي")
        val card = reply.cards.single() as AnswerCard.Ayahs
        assertThat(card.surah).isEqualTo(2)
        assertThat(card.from).isEqualTo(255)
        assertThat(card.texts).containsExactly(quran.surah(2)[254].text)
        assertThat(reply.text).isEqualTo("سورة البقرة، الآية 255")
        assertThat(reply.actions.single().target).isEqualTo(Target.Islamic("quran/2:255"))
        assertThat(reply.context).contains(quran.surah(2)[254].text)
    }

    @Test
    fun `a long passage shows ten ayahs and leaves the rest to the mushaf`() {
        val card = answer("الكهف من 1 إلى 30").cards.single() as AnswerCard.Ayahs
        assertThat(card.from).isEqualTo(1)
        assertThat(card.to).isEqualTo(10)
        assertThat(card.texts).hasSize(10)
        assertThat(card.more).isEqualTo(20)
    }

    @Test
    fun `a surah is described from the mushaf's own data, or opened`() {
        val about = answer("سورة الكهف")
        val info = about.cards.first() as AnswerCard.SurahInfo
        assertThat(info.ayahCount).isEqualTo(110)
        assertThat(info.meccan).isTrue()
        assertThat(info.juz).isEqualTo(15)
        assertThat(about.text).isEqualTo("سورة الكهف هي السورة 18 في المصحف، مكية، وعدد آياتها 110.")
        assertThat((about.cards[1] as AnswerCard.Ayahs).texts).hasSize(3)

        val open = answer("افتح سورة يس")
        assertThat(open.perform).isEqualTo(Target.Islamic("quran/36:1"))
        assertThat(open.cards).isEmpty()
    }

    @Test
    fun `the Quran search finds ayahs by a word`() {
        val reply = answer("ابحث في القرآن عن الصابرين")
        val hits = reply.cards.single() as AnswerCard.QuranHits
        assertThat(hits.total).isEqualTo(14)
        assertThat(hits.hits).hasSize(8)
        assertThat(reply.text).startsWith("وجدت ")
    }

    @Test
    fun `adhkar come from Hisn al-Muslim, the chapter closest to what was asked`() = runBlocking {
        val sleep = answer("أذكار النوم").cards.single() as AnswerCard.Adhkar
        assertThat(sleep.title).isEqualTo("أذكار النوم")
        val chapter = adhkar.chapter(sleep.chapterId)!!
        assertThat(sleep.items.map { it.text }).isEqualTo(chapter.adhkar.take(4).map { it.arabic })
        assertThat(sleep.more).isEqualTo(chapter.adhkar.size - 4)

        val evening = answer("أذكار المغرب").cards.single() as AnswerCard.Adhkar
        assertThat(evening.title).isEqualTo("أذكار الصباح والمساء")
        val morning = answer("morning adhkar").cards.single() as AnswerCard.Adhkar
        assertThat(morning.chapterId).isEqualTo(evening.chapterId)
    }

    @Test
    fun `an adhkar chapter Hisn al-Muslim lacks goes to the online assistant when it is on`() {
        assertThat(ask("ما هو الدعاء المستجاب", handOff = true)).isNull()
        val offline = answer("ما هو الدعاء المستجاب")
        assertThat(offline.text).contains("لم أجد في حصن المسلم")
        assertThat(offline.actions.single().target).isEqualTo(Target.Islamic("adhkar"))
    }

    @Test
    fun `prayer times for the user's place, the next prayer and how long until it`() {
        // FakeTimeSource: Thursday 3 December 2026, 10:22 in Cairo.
        val reply = answer("مواقيت الصلاة")
        val card = reply.cards.single() as AnswerCard.PrayerTimes
        assertThat(card.place).isEqualTo("القاهرة")
        assertThat(card.rows.map { it.name }).containsExactly("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء").inOrder()
        assertThat(card.rows.single { it.next }.name).isEqualTo("الظهر")
        assertThat(card.rows.filter { it.passed }.map { it.name }).containsExactly("الفجر", "الشروق")
        assertThat(reply.text).startsWith("مواقيت الصلاة اليوم في القاهرة. الصلاة القادمة الظهر الساعة ")

        assertThat(answer("متى الفجر").text).contains("وغدًا الساعة")
        assertThat(answer("متى العصر").text).startsWith("العصر اليوم الساعة ")
        assertThat(answer("الصلاة القادمة").text).startsWith("الصلاة القادمة الظهر الساعة ")
    }

    @Test
    fun `without a location it asks for one`() = runBlocking {
        settings.update { it.copy(prayer = PrayerSettings()) }
        val reply = answer("مواقيت الصلاة")
        assertThat(reply.cards).isEmpty()
        assertThat(reply.actions.single().target).isEqualTo(Target.Settings("prayer_location"))
    }

    @Test
    fun `dates, time, battery and sums`() {
        assertThat(answer("التاريخ الهجري").text).isEqualTo("اليوم الخميس 23 جمادى الآخرة 1448 هـ، الموافق 3 ديسمبر 2026 م.")
        assertThat(answer("تاريخ اليوم").text).isEqualTo("اليوم الخميس 3 ديسمبر 2026 م، الموافق 23 جمادى الآخرة 1448 هـ.")
        assertThat(answer("كم الساعة").text).startsWith("الساعة الآن ")
        assertThat(answer("البطارية").text).isEqualTo("البطارية 76٪.")
        assertThat(answer("كم 15 × 4").text).isEqualTo("15 × 4 = 60")
        assertThat(answer("15% من 300").context).isEqualTo("15% * 300 = 45")
    }

    @Test
    fun `apps open by name, a shared name asks which, a missing one offers a search`() = runBlocking {
        assertThat(answer("افتح واتساب").perform).isEqualTo(Target.LaunchApp(whatsapp.key.flatten()))
        assertThat(answer("open youtube").text).isEqualTo("أفتح YouTube.")
        val both = answer("افتح الكاميرا")
        assertThat((both.cards.single() as AnswerCard.Apps).apps).hasSize(2)
        val missing = answer("افتح سناب")
        assertThat(missing.perform).isNull()
        assertThat(missing.actions.map { it.target }).containsExactly(Target.Search("سناب"))

        hidden.hide(whatsapp.key)
        assertThat(answer("افتح واتساب").perform).isNull()
    }

    @Test
    fun `tasks are added, listed and ticked off`() {
        assertThat(answer("أضف مهمة شراء الخبز").text).isEqualTo("أضفت «شراء الخبز» إلى مهامك.")
        answer("add task Call Mum")
        val list = answer("مهامي")
        assertThat(list.text).isEqualTo("عندك مهمتان:")
        assertThat((list.cards.single() as AnswerCard.Tasks).tasks.map { it.title }).containsExactly("شراء الخبز", "Call Mum")
        // The tasks' page is one tap away, where they are ticked off and deleted by hand.
        assertThat(list.actions.map { it.target }).containsExactly(Target.Space(NoorSpace.TASKS.id))
        assertThat(answer("افتح المهام").perform).isEqualTo(Target.Space(NoorSpace.TASKS.id))

        assertThat(answer("أنجزت شراء الخبز").text).isEqualTo("أحسنت! علّمتُ «شراء الخبز» منجزة.")
        assertThat(tasks.current.single { it.title == "شراء الخبز" }.done).isTrue()
        assertThat(answer("أنجزت السفر").text).isEqualTo("لم أجد بين مهامك مهمة باسم «السفر».")
    }

    @Test
    fun `only the tools not added yet are suggested, each with its Add button`() {
        val reply = answer("اقترح أدوات")
        val kinds = (reply.cards.single() as AnswerCard.Tools).tools.map { it.kind }
        assertThat(kinds).doesNotContain(NoorWidgetKind.PRAYER.id)
        assertThat(kinds).containsExactly("clock", "quran", "calendar", "battery", "tasbih", "ai", "tasks", "music")
        assertThat(reply.actions.map { it.target }).contains(Target.AddTool("tasbih"))
    }

    @Test
    fun `greetings are returned, and what NOOR cannot do comes with what it can`() = runBlocking {
        assertThat(answer("السلام عليكم").text).isEqualTo("وعليكم السلام ورحمة الله وبركاته. كيف أساعدك؟")
        val lost = assistant.notUnderstood("الكهف", cloudOff = true)
        assertThat(lost.actions.first().target).isEqualTo(Target.Ask("سورة الكهف"))
        assertThat(lost.actions.last().target).isEqualTo(Target.AiSettings)
        assertThat(assistant.notUnderstood("كيف حال الطقس", cloudOff = false).actions.map { it.target }).doesNotContain(Target.AiSettings)
    }

    @Test
    fun `pages open where they are`() {
        assertThat(answer("افتح القبلة").perform).isEqualTo(Target.Islamic("qibla"))
        assertThat(answer("الأدوات الذكية").perform).isEqualTo(Target.SmartTools)
        assertThat(answer("ابحث عن أحمد").perform).isEqualTo(Target.Search("أحمد"))
    }

    @Test
    fun `cards and actions read back as they were stored`() {
        val cards = listOf(
            AnswerCard.Ayahs(2, "البقرة", 255, 255, listOf("text"), more = 0),
            AnswerCard.SurahInfo(18, "الكهف", "Al-Kahf", "The Cave", 110, true, 69, 15, 293),
            AnswerCard.QuranHits("الصبر", listOf(AnswerCard.QuranHits.Hit(2, 45, "البقرة", "t")), 90),
            AnswerCard.Adhkar(27, "أذكار", listOf(AnswerCard.Adhkar.Item(1, 3, "x")), 20),
            AnswerCard.PrayerTimes("القاهرة", "الخميس", listOf(AnswerCard.PrayerTimes.Row("الفجر", "4:58 ص", next = false, passed = true))),
            AnswerCard.Apps(listOf(AnswerCard.Apps.App("a/b#0", "A"))),
            AnswerCard.Tasks(listOf(AnswerCard.Tasks.Task(3, "t", done = true))),
            AnswerCard.Tools(listOf(AnswerCard.Tools.Tool("clock", "الساعة", "الوقت"))),
        )
        val actions = listOf(
            Target.Islamic(null), Target.Islamic("qibla"), Target.Settings(null), Target.Settings("prayer"), Target.Space(null), Target.Space("driving"), Target.SmartTools,
            Target.AppLibrary, Target.Search("q"), Target.AiSettings, Target.LaunchApp("a/b#0"), Target.AddTool("clock"), Target.Ask("مهامي"),
        ).mapIndexed { i, target -> AnswerAction("label $i", target) }
        val json = AnswerCodec.encode(cards, actions)
        assertThat(AnswerCodec.decode(json)).isEqualTo(cards to actions)
        assertThat(AnswerCodec.encode(emptyList(), emptyList())).isNull()
        assertThat(AnswerCodec.decode("""{"cards":[{"type":"from_a_newer_version"}],"actions":[]}""")).isEqualTo(emptyList<AnswerCard>() to emptyList<AnswerAction>())
    }
}
