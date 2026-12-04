package com.noor.launcher.feature.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing

/** A reply in the few forms NOOR AI writes: paragraphs and list items, with **bold** words. */
internal sealed interface ReplyBlock {
    val spans: List<Span>

    data class Paragraph(override val spans: List<Span>) : ReplyBlock

    /** [marker]: "•", or the item's number as written ("1."). */
    data class Item(val marker: String, override val spans: List<Span>) : ReplyBlock

    data class Span(val text: String, val bold: Boolean)
}

/**
 * Reads the light formatting the online assistant is asked to use (NoorPrompt): `**bold**`, "-"
 * and "1." lists. Anything else is shown as plain text, without its marks: a heading's #, a code
 * span's backticks. A `**` not yet closed, as while a reply streams in, makes the rest bold
 * instead of showing the stars.
 */
internal object ReplyFormat {
    private val bullet = Regex("""^\s*[-•*]\s+(.*)$""")
    // Western or Arabic-Indic digits: replies in Arabic may number either way.
    private val numbered = Regex("""^\s*([0-9\u0660-\u0669]{1,3})[.)]\s+(.*)$""")
    private val heading = Regex("""^\s*#{1,6}\s+(.*)$""")

    fun parse(text: String): List<ReplyBlock> {
        val blocks = mutableListOf<ReplyBlock>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += ReplyBlock.Paragraph(spans(paragraph.toString().trim()))
            paragraph.setLength(0)
        }
        for (raw in text.replace("\r\n", "\n").lines()) {
            val line = raw.trimEnd()
            val item = bullet.matchEntire(line)
            val number = numbered.matchEntire(line)
            val title = heading.matchEntire(line)
            when {
                line.isBlank() -> flush()
                item != null -> {
                    flush()
                    blocks += ReplyBlock.Item("•", spans(item.groupValues[1]))
                }
                number != null -> {
                    flush()
                    blocks += ReplyBlock.Item(number.groupValues[1] + ".", spans(number.groupValues[2]))
                }
                title != null -> {
                    flush()
                    blocks += ReplyBlock.Paragraph(listOf(ReplyBlock.Span(plain(title.groupValues[1]).replace("**", ""), bold = true)))
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line.trim())
                }
            }
        }
        flush()
        return blocks
    }

    /** [text] cut at each `**` into plain and bold runs. */
    fun spans(text: String): List<ReplyBlock.Span> {
        val parts = plain(text).split("**")
        return parts.mapIndexedNotNull { i, part -> if (part.isEmpty()) null else ReplyBlock.Span(part, bold = i % 2 == 1) }
    }

    private fun plain(text: String): String = text.replace("`", "")
}

/** A reply as NOOR shows it: paragraphs, then list items with hanging markers. */
@Composable
internal fun ReplyText(text: String, modifier: Modifier = Modifier, style: TextStyle = Noor.type.body) {
    val colors = Noor.colors
    val blocks = remember(text) { ReplyFormat.parse(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        blocks.forEach { block ->
            val annotated = remember(block) { annotate(block.spans) }
            when (block) {
                is ReplyBlock.Paragraph -> Text(annotated, style = style, color = colors.textPrimary)
                is ReplyBlock.Item -> Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                    Text(
                        block.marker, style = style, color = colors.accentGlow, textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = MARKER_WIDTH.dp),
                    )
                    Text(annotated, style = style, color = colors.textPrimary, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun annotate(spans: List<ReplyBlock.Span>): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) } else append(span.text)
    }
}

private const val MARKER_WIDTH = 18
