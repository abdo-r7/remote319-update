package com.noor.launcher.feature.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.ai.AssistantDestinations
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat

/** What the cards under a reply can do. */
internal class CardActions(
    val open: (Target) -> Unit,
    val launchApp: (key: String) -> Unit,
    val setTaskDone: (id: Long, done: Boolean) -> Unit,
    val addTool: (kind: String) -> Unit,
)

/**
 * What this card already offers with its own buttons and links, so the reply's action chips do
 * not offer it a second time ("Add" on each tool, and "Add the clock" below).
 */
internal fun AnswerCard.offers(): Set<Target> = when (this) {
    is AnswerCard.Ayahs -> setOf(Target.Islamic(AssistantDestinations.quranReader(surah, from)))
    is AnswerCard.SurahInfo -> setOf(Target.Islamic(AssistantDestinations.quranReader(surah, 1)))
    is AnswerCard.QuranHits -> hits.mapTo(HashSet<Target>()) { Target.Islamic(AssistantDestinations.quranReader(it.surah, it.ayah)) } + Target.Search(query)
    is AnswerCard.Adhkar -> setOf(Target.Islamic(AssistantDestinations.adhkarChapter(chapterId)))
    is AnswerCard.PrayerTimes -> setOf(Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS))
    is AnswerCard.Apps -> apps.mapTo(HashSet()) { Target.LaunchApp(it.key) }
    is AnswerCard.Tasks -> emptySet()
    is AnswerCard.Tools -> tools.mapTo(HashSet()) { Target.AddTool(it.kind) }
}

/** [actions] less what [cards] already offer. */
internal fun actionsBeside(cards: List<AnswerCard>, actions: List<AnswerAction>): List<AnswerAction> {
    if (cards.isEmpty()) return actions
    val offered = cards.flatMapTo(HashSet()) { it.offers() }
    return actions.filterNot { it.target in offered }
}

/** A card under a reply, quoting its source exactly: NOOR never rewrites an ayah or a dhikr. */
@Composable
internal fun AnswerCardView(
    card: AnswerCard,
    tasks: Map<Long, NoorTask>,
    addedTools: Set<String>,
    actions: CardActions,
    modifier: Modifier = Modifier,
) {
    when (card) {
        is AnswerCard.Ayahs -> AyahsCard(card, actions, modifier)
        is AnswerCard.SurahInfo -> SurahInfoCard(card, actions, modifier)
        is AnswerCard.QuranHits -> QuranHitsCard(card, actions, modifier)
        is AnswerCard.Adhkar -> AdhkarCard(card, actions, modifier)
        is AnswerCard.PrayerTimes -> PrayerTimesCard(card, actions, modifier)
        is AnswerCard.Apps -> AppsCard(card, actions, modifier)
        is AnswerCard.Tasks -> TasksCard(card, tasks, actions, modifier)
        is AnswerCard.Tools -> ToolsCard(card, addedTools, actions, modifier)
    }
}

@Composable
private fun Card(modifier: Modifier, islamic: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large, islamicTint = islamic)
            .padding(NoorSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        content = content,
    )
}

@Composable
private fun CardTitle(title: String, subtitle: String? = null, islamic: Boolean = false) {
    Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
        Text(title, style = Noor.type.titleSmall, color = if (islamic) Noor.colors.islamic else Noor.colors.textPrimary)
        if (subtitle != null) Text(subtitle, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
    }
}

/** A quiet link at the end of a card: "Read in the mushaf". */
@Composable
private fun CardLink(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = NoorSizes.touchTarget)
            .clip(NoorShapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
    ) {
        Text(label, style = Noor.type.label, color = Noor.colors.accentGlow)
        Icon(NoorIcons.Forward, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall))
    }
}

@Composable
private fun numerals(): NumeralStyle = LocalAppearance.current.numerals

@Composable
private fun number(value: Int): String = NoorFormat.number(value.toLong(), numerals())

/** An ayah's number as the mushaf writes it, after its text. */
private fun ayahMark(n: Int): String = " ۝" + NoorFormat.number(n.toLong(), NumeralStyle.EASTERN_ARABIC)

@Composable
private fun AyahsCard(card: AnswerCard.Ayahs, actions: CardActions, modifier: Modifier) {
    val colors = Noor.colors
    Card(modifier, islamic = true) {
        val which = if (card.from == card.to) {
            stringResource(R.string.ai_card_ayah_single, number(card.from))
        } else {
            stringResource(R.string.ai_card_ayahs, number(card.from), number(card.to))
        }
        CardTitle(stringResource(R.string.ai_card_surah, card.surahName), which, islamic = true)
        val text = buildAnnotatedString {
            card.texts.forEachIndexed { i, ayah ->
                if (i > 0) append(' ')
                append(ayah)
                withStyle(SpanStyle(color = colors.islamic)) { append(ayahMark(card.from + i)) }
            }
        }
        SelectionContainer {
            Text(
                text,
                style = Noor.type.quran.copy(textDirection = TextDirection.Rtl, textAlign = TextAlign.Justify),
                color = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (card.more > 0) {
            Text(stringResource(R.string.ai_card_more_ayahs, number(card.more)), style = Noor.type.bodySmall, color = colors.textSecondary)
        }
        CardLink(stringResource(R.string.ai_card_read_mushaf)) {
            actions.open(Target.Islamic(AssistantDestinations.quranReader(card.surah, card.from)))
        }
    }
}

@Composable
private fun SurahInfoCard(card: AnswerCard.SurahInfo, actions: CardActions, modifier: Modifier) {
    Card(modifier, islamic = true) {
        Text(
            stringResource(R.string.ai_card_surah, card.arabicName),
            style = Noor.type.quranHeading.copy(textDirection = TextDirection.Rtl),
            color = Noor.colors.islamic,
            modifier = Modifier.semantics { heading() },
        )
        Text("${card.latinName} · ${card.englishName}", style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        val facts = listOf(
            stringResource(R.string.ai_card_fact_ayahs) to number(card.ayahCount),
            stringResource(R.string.ai_card_fact_revealed) to stringResource(if (card.meccan) R.string.ai_card_meccan else R.string.ai_card_medinan),
            stringResource(R.string.ai_card_fact_order) to number(card.revelationOrder),
            stringResource(R.string.ai_card_fact_juz) to number(card.juz),
            stringResource(R.string.ai_card_fact_page) to number(card.page),
        )
        Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
            facts.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                    Text(label, style = Noor.type.body, color = Noor.colors.textSecondary, modifier = Modifier.weight(1f))
                    Text(value, style = Noor.type.body, color = Noor.colors.textPrimary)
                }
            }
        }
        CardLink(stringResource(R.string.ai_card_open_surah)) {
            actions.open(Target.Islamic(AssistantDestinations.quranReader(card.surah, 1)))
        }
    }
}

@Composable
private fun QuranHitsCard(card: AnswerCard.QuranHits, actions: CardActions, modifier: Modifier) {
    Card(modifier, islamic = true) {
        CardTitle(
            stringResource(R.string.ai_card_quran_search, card.query),
            stringResource(R.string.ai_card_found, number(card.total)),
            islamic = true,
        )
        card.hits.forEach { hit ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(NoorShapes.medium)
                    .clickable(role = Role.Button) { actions.open(Target.Islamic(AssistantDestinations.quranReader(hit.surah, hit.ayah))) }
                    .padding(vertical = NoorSpacing.xs),
            ) {
                Text(
                    stringResource(R.string.ai_card_ayah_ref, hit.surahName, number(hit.ayah)),
                    style = Noor.type.label,
                    color = Noor.colors.islamic,
                )
                Text(
                    hit.text,
                    style = Noor.type.dhikr.copy(textDirection = TextDirection.Rtl),
                    color = Noor.colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (card.total > card.hits.size) {
            CardLink(stringResource(R.string.ai_card_all_results)) { actions.open(Target.Search(card.query)) }
        }
    }
}

@Composable
private fun AdhkarCard(card: AnswerCard.Adhkar, actions: CardActions, modifier: Modifier) {
    val colors = Noor.colors
    Card(modifier, islamic = true) {
        CardTitle(card.title, stringResource(R.string.ai_card_hisn_source), islamic = true)
        card.items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
                SelectionContainer {
                    Text(item.text, style = Noor.type.dhikr.copy(textDirection = TextDirection.Rtl), color = colors.textPrimary)
                }
                if (item.repeat > 1) {
                    Text(
                        stringResource(R.string.ai_card_repeat, number(item.repeat)),
                        style = Noor.type.label,
                        color = colors.islamic,
                        modifier = Modifier
                            .clip(NoorShapes.pill)
                            .background(colors.islamic.copy(alpha = BADGE_ALPHA))
                            .padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.xxs),
                    )
                }
            }
        }
        if (card.more > 0) {
            Text(stringResource(R.string.ai_card_more_adhkar, number(card.more)), style = Noor.type.bodySmall, color = colors.textSecondary)
        }
        CardLink(stringResource(R.string.ai_card_open_chapter)) {
            actions.open(Target.Islamic(AssistantDestinations.adhkarChapter(card.chapterId)))
        }
    }
}

@Composable
private fun PrayerTimesCard(card: AnswerCard.PrayerTimes, actions: CardActions, modifier: Modifier) {
    val colors = Noor.colors
    Card(modifier, islamic = true) {
        CardTitle(card.day, card.place, islamic = true)
        Column {
            card.rows.forEach { row ->
                val tint = when {
                    row.next -> colors.accentGlow
                    row.passed -> colors.textTertiary
                    else -> colors.textPrimary
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(NoorShapes.medium)
                        .then(if (row.next) Modifier.background(colors.accentGlow.copy(alpha = BADGE_ALPHA)) else Modifier)
                        .padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.sm)
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.name, style = Noor.type.body, color = tint, modifier = Modifier.weight(1f))
                    if (row.next) {
                        Text(stringResource(R.string.ai_card_next), style = Noor.type.label, color = tint)
                        Spacer(Modifier.width(NoorSpacing.sm))
                    }
                    Text(row.time, style = Noor.type.body, color = tint)
                }
            }
        }
        CardLink(stringResource(R.string.ai_card_open_prayers)) { actions.open(Target.Islamic(AssistantDestinations.ISLAMIC_PRAYERS)) }
    }
}

@Composable
private fun AppsCard(card: AnswerCard.Apps, actions: CardActions, modifier: Modifier) {
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        items(card.apps, key = { it.key }) { app ->
            val key = AppKey.unflatten(app.key)
            Column(
                Modifier
                    .width(APP_CELL.dp)
                    .clip(NoorShapes.large)
                    .clickable(role = Role.Button, onClickLabel = app.label) { actions.launchApp(app.key) }
                    .padding(vertical = NoorSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
            ) {
                if (key != null) AppIcon(key, NoorSizes.appIcon)
                Text(app.label, style = Noor.type.caption, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TasksCard(card: AnswerCard.Tasks, live: Map<Long, NoorTask>, actions: CardActions, modifier: Modifier) {
    // The tasks as they are now: ticked since, or gone (as they were, until the list is read).
    val shown = if (live.isEmpty()) {
        card.tasks.map { NoorTask(it.id, it.title, it.done, createdAt = 0) }
    } else {
        card.tasks.mapNotNull { task -> live[task.id] }
    }
    Card(modifier, islamic = false) {
        CardTitle(stringResource(R.string.ai_card_tasks))
        if (shown.isEmpty()) {
            Text(stringResource(R.string.ai_card_tasks_none), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        shown.forEach { task ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = NoorSizes.touchTarget)
                    .clip(NoorShapes.medium)
                    .toggleable(task.done, role = Role.Checkbox) { actions.setTaskDone(task.id, it) }
                    .padding(horizontal = NoorSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
            ) {
                CheckMark(task.done)
                Text(
                    task.title,
                    style = Noor.type.body.copy(textDecoration = if (task.done) TextDecoration.LineThrough else null),
                    color = if (task.done) Noor.colors.textTertiary else Noor.colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CheckMark(done: Boolean) {
    val colors = Noor.colors
    Box(
        Modifier
            .size(CHECK_SIZE.dp)
            .clip(NoorShapes.pill)
            .then(if (done) Modifier.background(colors.accent) else Modifier.glass(colors, NoorShapes.pill, strong = true)),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(NoorIcons.Check, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(NoorSizes.iconSmall))
    }
}

@Composable
private fun ToolsCard(card: AnswerCard.Tools, added: Set<String>, actions: CardActions, modifier: Modifier) {
    Card(modifier, islamic = false) {
        CardTitle(stringResource(R.string.ai_card_tools))
        card.tools.forEach { tool ->
            val isAdded = tool.kind in added
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tool.title, style = Noor.type.body, color = Noor.colors.textPrimary)
                    Text(tool.description, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
                }
                if (isAdded) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
                        Icon(NoorIcons.Check, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall))
                        Text(stringResource(R.string.ai_card_tool_added), style = Noor.type.label, color = Noor.colors.accentGlow)
                    }
                } else {
                    Text(
                        stringResource(R.string.ai_card_tool_add),
                        style = Noor.type.label,
                        color = Noor.colors.onAccent,
                        modifier = Modifier
                            .widthIn(min = TOOL_BUTTON.dp)
                            .heightIn(min = NoorSizes.touchTarget)
                            .clip(NoorShapes.pill)
                            .background(Noor.colors.accent)
                            .clickable(role = Role.Button) { actions.addTool(tool.kind) }
                            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private const val BADGE_ALPHA = 0.14f
private const val APP_CELL = 76
private const val CHECK_SIZE = 26
private const val TOOL_BUTTON = 72
