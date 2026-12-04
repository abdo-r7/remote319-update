package com.noor.launcher.feature.ai

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.feature.ai.ReplyBlock.Item
import com.noor.launcher.feature.ai.ReplyBlock.Paragraph
import com.noor.launcher.feature.ai.ReplyBlock.Span
import org.junit.Test

class ReplyFormatTest {

    @Test
    fun `blank lines part paragraphs and single line breaks stay inside them`() {
        val blocks = ReplyFormat.parse("السطر الأول\nالسطر الثاني\n\n\nفقرة ثانية\r\n")
        assertThat(blocks).containsExactly(
            Paragraph(listOf(Span("السطر الأول\nالسطر الثاني", bold = false))),
            Paragraph(listOf(Span("فقرة ثانية", bold = false))),
        ).inOrder()
    }

    @Test
    fun `every kind of bullet becomes an item with one marker`() {
        val blocks = ReplyFormat.parse("مقدمة\n- أ\n• ب\n* ج")
        assertThat(blocks.first()).isEqualTo(Paragraph(listOf(Span("مقدمة", bold = false))))
        assertThat(blocks.drop(1)).containsExactly(
            Item("•", listOf(Span("أ", bold = false))),
            Item("•", listOf(Span("ب", bold = false))),
            Item("•", listOf(Span("ج", bold = false))),
        ).inOrder()
    }

    @Test
    fun `numbered items keep their numbers in either digits`() {
        val blocks = ReplyFormat.parse("1. الفجر\n2) الظهر\n٣. العصر")
        assertThat(blocks.map { (it as Item).marker }).containsExactly("1.", "2.", "٣.").inOrder()
        assertThat(blocks.map { it.spans.single().text }).containsExactly("الفجر", "الظهر", "العصر").inOrder()
    }

    @Test
    fun `a minus sign or a lone asterisk is text, not a list`() {
        assertThat(ReplyFormat.parse("-5 درجات")).containsExactly(Paragraph(listOf(Span("-5 درجات", bold = false))))
        assertThat(ReplyFormat.parse("2*3 = 6")).containsExactly(Paragraph(listOf(Span("2*3 = 6", bold = false))))
    }

    @Test
    fun `headings show bold without their marks`() {
        val blocks = ReplyFormat.parse("## **فضل** الذكر\nنص")
        assertThat(blocks).containsExactly(
            Paragraph(listOf(Span("فضل الذكر", bold = true))),
            Paragraph(listOf(Span("نص", bold = false))),
        ).inOrder()
    }

    @Test
    fun `double asterisks mark bold runs and code marks are dropped`() {
        assertThat(ReplyFormat.spans("قال **الله** تعالى `x`")).containsExactly(
            Span("قال ", bold = false),
            Span("الله", bold = true),
            Span(" تعالى x", bold = false),
        ).inOrder()
    }

    @Test
    fun `an unclosed bold mark makes the rest bold, as it streams in`() {
        assertThat(ReplyFormat.spans("أ **ب")).containsExactly(Span("أ ", bold = false), Span("ب", bold = true)).inOrder()
    }

    @Test
    fun `an empty reply has no blocks`() {
        assertThat(ReplyFormat.parse("")).isEmpty()
        assertThat(ReplyFormat.parse("\n \n")).isEmpty()
    }
}
