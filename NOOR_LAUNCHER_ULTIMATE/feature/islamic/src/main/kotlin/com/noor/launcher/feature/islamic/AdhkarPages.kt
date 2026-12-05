package com.noor.launcher.feature.islamic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.component.pressScale
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.adhkar.AdhkarChapter
import com.noor.launcher.core.islamic.adhkar.Dhikr
import com.noor.launcher.core.ui.isArabicUi

@Composable
fun AdhkarIndexPage(
    navigate: (IslamicScreen) -> Unit,
    onBack: () -> Unit,
    viewModel: AdhkarViewModel = hiltViewModel(),
) {
    val index by viewModel.index.collectAsStateWithLifecycle()
    val query by viewModel.queryText.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val open: (AdhkarChapter) -> Unit = { navigate(IslamicScreen.AdhkarChapter(it.id)) }
    IslamicPageScaffold(stringResource(R.string.adhkar_title), onBack) {
        IslamicSearchField(query, viewModel::onQuery, stringResource(R.string.adhkar_search_hint), Modifier.padding(bottom = NoorSpacing.sm))
        val found = results
        when {
            !index.loaded -> LoadingBlock()
            query.isNotBlank() && found != null && found.isEmpty() -> EmptyState(
                title = stringResource(R.string.adhkar_none_title),
                message = stringResource(R.string.adhkar_none_message),
                icon = NoorIcons.Hand,
                modifier = Modifier.fillMaxWidth(),
            )
            query.isNotBlank() && found != null -> IslamicList {
                item { ChapterGroup(found, open) }
            }
            else -> IslamicList {
                item { SectionHeader(stringResource(R.string.adhkar_daily)) }
                item { ChapterGroup(index.daily, open) }
                item { SectionHeader(stringResource(R.string.adhkar_all)) }
                // One group of all 132 chapters: rows are light, and one glass card reads as one list.
                item { ChapterGroup(index.all, open) }
                item { SourceNote(stringResource(R.string.adhkar_source)) }
            }
        }
    }
}

@Composable
private fun ChapterGroup(chapters: List<AdhkarChapter>, open: (AdhkarChapter) -> Unit) {
    val arabic = isArabicUi()
    GlassGroup {
        chapters.forEachIndexed { i, chapter ->
            if (i > 0) GroupDivider()
            NavigationRow(
                title = if (arabic) chapter.arabicTitle else chapter.englishTitle,
                icon = chapterIcon(chapter.id),
                iconTint = Noor.colors.islamic,
                onClick = { open(chapter) },
            )
        }
    }
}

/** Morning and evening, sleep and waking get their own glyph; the other chapters share one. */
private fun chapterIcon(id: Int): ImageVector = when (id) {
    MORNING_EVENING, WAKING -> NoorIcons.Sun
    SLEEP -> NoorIcons.Crescent
    else -> NoorIcons.Hand
}

private const val WAKING = 1
private const val MORNING_EVENING = 27
private const val SLEEP = 28

/**
 * One chapter of the book, counted dhikr by dhikr. A number the book does not have (from an old
 * shortcut, or another app) says so and offers every chapter, instead of loading without end.
 */
@Composable
fun AdhkarChapterPage(
    id: Int,
    onBack: () -> Unit,
    onShowAll: () -> Unit,
    viewModel: AdhkarViewModel = hiltViewModel(),
) {
    LaunchedEffect(id) { viewModel.open(id) }
    val opened by viewModel.chapter.collectAsStateWithLifecycle()
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    val read = opened?.takeIf { it.id == id }
    val current = read?.chapter
    val arabic = isArabicUi()
    val view = LocalView.current
    val haptics = hapticsOn()
    IslamicPageScaffold(
        title = when {
            current != null -> if (arabic) current.arabicTitle else current.englishTitle
            read != null -> stringResource(R.string.adhkar_title)
            else -> ""
        },
        onBack = onBack,
        actions = {
            if (current != null && current.adhkar.any { (counts[it.number] ?: 0) > 0 }) {
                NoorIconButton(NoorIcons.Refresh, stringResource(R.string.adhkar_reset)) { viewModel.reset(current) }
            }
        },
    ) {
        if (read == null) {
            LoadingBlock()
            return@IslamicPageScaffold
        }
        if (current == null) {
            EmptyState(
                title = stringResource(R.string.adhkar_missing_title),
                message = stringResource(R.string.adhkar_missing_message),
                icon = NoorIcons.Hand,
                modifier = Modifier.fillMaxWidth(),
                action = { NoorSecondaryButton(stringResource(R.string.adhkar_all), onClick = onShowAll) },
            )
            return@IslamicPageScaffold
        }
        IslamicList {
            item {
                Text(
                    stringResource(R.string.adhkar_tap_hint),
                    style = Noor.type.label,
                    color = Noor.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = NoorSpacing.sm),
                )
            }
            items(current.adhkar, key = { it.number }) { dhikr ->
                DhikrCard(
                    dhikr = dhikr,
                    done = counts[dhikr.number] ?: 0,
                    showTranslation = !arabic,
                    onCount = { if (viewModel.count(dhikr)) view.confirm(haptics) else view.tick(haptics) },
                )
            }
            item { SourceNote(stringResource(R.string.adhkar_source)) }
        }
    }
}

@Composable
private fun DhikrCard(dhikr: Dhikr, done: Int, showTranslation: Boolean, onCount: () -> Unit) {
    val target = dhikr.repeat.coerceAtLeast(1)
    val complete = done >= target
    val contentAlpha by animateFloatAsState(if (complete) 0.55f else 1f, Noor.motion.standard(), label = "dhikr-done")
    val interaction = remember { MutableInteractionSource() }
    val remaining = target - done
    val state = if (complete) stringResource(R.string.adhkar_done) else stringResource(R.string.adhkar_remaining, num(remaining))
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm / 2)
            .fillMaxWidth()
            .pressScale(interaction)
            .glass(Noor.colors, NoorShapes.large, islamicTint = complete)
            .clip(NoorShapes.large)
            .clickable(interactionSource = interaction, indication = null, enabled = !complete, role = Role.Button, onClick = onCount)
            .semantics(mergeDescendants = true) { stateDescription = state }
            .padding(NoorSpacing.lg),
    ) {
        Column(Modifier.alpha(contentAlpha), verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            Text(dhikr.arabic, style = Noor.type.dhikr, color = Noor.colors.textPrimary)
            if (showTranslation) {
                if (dhikr.transliteration.isNotBlank()) {
                    Text(dhikr.transliteration, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
                }
                if (dhikr.translation.isNotBlank()) {
                    Text(dhikr.translation, style = Noor.type.body, color = Noor.colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.size(NoorSpacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.adhkar_reference, num(dhikr.number)),
                style = Noor.type.label,
                color = Noor.colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            // How many times in all, beside the ring that counts down what is left.
            if (target > 1) {
                Text(
                    stringResource(R.string.tasbih_of_target, num(target)),
                    style = Noor.type.label,
                    color = Noor.colors.textSecondary,
                    modifier = Modifier.padding(end = NoorSpacing.sm),
                )
            }
            CountRing(done, target, complete)
        }
    }
}

/** How much of a dhikr's repetitions is done, with the number still to go (or a check). */
@Composable
private fun CountRing(done: Int, target: Int, complete: Boolean) {
    val progress by animateFloatAsState(done.toFloat() / target, Noor.motion.gentleSpring(), label = "dhikr-ring")
    val track = Noor.colors.glassStrong
    val tint = Noor.colors.islamic
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(tint, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        if (complete) {
            Icon(NoorIcons.Check, null, tint = tint, modifier = Modifier.size(20.dp))
        } else {
            Text(num(target - done), style = Noor.type.label, color = Noor.colors.textPrimary)
        }
    }
    Spacer(Modifier.width(NoorSpacing.xxs))
}
