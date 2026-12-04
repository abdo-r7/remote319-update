package com.noor.launcher.feature.ai

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.AssistantDestinations
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.answer.AnswerCard
import org.junit.Test

/** A reply's chips never repeat what its cards already offer. */
class CardOffersTest {
    private val tools = AnswerCard.Tools(
        listOf(AnswerCard.Tools.Tool("clock", "الساعة", ""), AnswerCard.Tools.Tool("ai", "NOOR AI", "")),
    )
    private val prayers = AnswerCard.PrayerTimes("القاهرة", "الخميس", emptyList())

    @Test
    fun `chips that repeat a card's own buttons are left out`() {
        val actions = listOf(
            AnswerAction("أضف الساعة", Target.AddTool("clock")),
            AnswerAction("أضف NOOR AI", Target.AddTool("ai")),
            AnswerAction("افتح الأدوات الذكية", Target.SmartTools),
        )
        assertThat(actionsBeside(listOf(tools), actions).map { it.target }).containsExactly(Target.SmartTools)
    }

    @Test
    fun `a card's link is not offered again, other pages are`() {
        val actions = listOf(
            AnswerAction("افتح المواقيت", Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS)),
            AnswerAction("القبلة", Target.Islamic(AssistantDestinations.ISLAMIC_QIBLA)),
        )
        assertThat(actionsBeside(listOf(prayers), actions).map { it.target })
            .containsExactly(Target.Islamic(AssistantDestinations.ISLAMIC_QIBLA))
    }

    @Test
    fun `an ayah's own place in the Quran is its card's link`() {
        val ayah = AnswerCard.Ayahs(surah = 2, surahName = "البقرة", from = 255, to = 255, texts = listOf("…"))
        val actions = listOf(
            AnswerAction("افتح في المصحف", Target.Islamic(AssistantDestinations.quranReader(2, 255))),
            AnswerAction("سورة البقرة", Target.Islamic(AssistantDestinations.quranReader(2, 1))),
        )
        assertThat(actionsBeside(listOf(ayah), actions).map { it.label }).containsExactly("سورة البقرة")
    }

    @Test
    fun `without cards every chip stays`() {
        val actions = listOf(AnswerAction("الإعدادات", Target.AiSettings))
        assertThat(actionsBeside(emptyList(), actions)).isEqualTo(actions)
    }
}
