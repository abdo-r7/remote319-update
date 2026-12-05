package com.noor.launcher.feature.islamic

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorSegmentedControl
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.Revelation
import com.noor.launcher.core.islamic.quran.Surah
import com.noor.launcher.core.model.IslamicSettings
import com.noor.launcher.core.ui.isArabicUi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

// Index -----------------------------------------------------------------------------------------

@Composable
fun QuranIndexPage(
    navigate: (IslamicScreen) -> Unit,
    onBack: () -> Unit,
    viewModel: QuranViewModel = hiltViewModel(),
) {
    val index by viewModel.index.collectAsStateWithLifecycle()
    val query by viewModel.queryText.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val open: (AyahRef) -> Unit = { navigate(IslamicScreen.Reader(it.surah, it.ayah)) }
    IslamicPageScaffold(stringResource(R.string.quran_title), onBack) {
        IslamicSearchField(query, viewModel::onQuery, stringResource(R.string.quran_search_hint), Modifier.padding(bottom = NoorSpacing.md))
        if (query.isNotBlank()) {
            QuranSearchResults(search, open)
            return@IslamicPageScaffold
        }
        NoorSegmentedControl(
            options = listOf(stringResource(R.string.quran_tab_surahs), stringResource(R.string.quran_tab_juz), stringResource(R.string.quran_tab_bookmarks)),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(start = NoorSpacing.lg, end = NoorSpacing.lg, bottom = NoorSpacing.sm),
        )
        if (!index.loaded) {
            LoadingBlock()
            return@IslamicPageScaffold
        }
        when (tab) {
            0 -> IslamicList {
                index.reading?.let { at -> item(key = "continue") { ContinueRow(at) { open(at.ref) } } }
                items(index.surahs, key = { it.number }) { surah -> SurahRow(surah) { open(AyahRef(surah.number, 1)) } }
            }
            1 -> IslamicList {
                items(index.juz, key = { it.number }) { juz -> JuzRow(juz) { open(juz.ref) } }
            }
            else -> if (index.bookmarks.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.quran_no_bookmarks_title),
                    message = stringResource(R.string.quran_no_bookmarks_message),
                    icon = NoorIcons.Bookmark,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                IslamicList {
                    items(index.bookmarks, key = { "${it.ref.surah}:${it.ref.ayah}" }) { mark ->
                        BookmarkRow(mark, onOpen = { open(mark.ref) }, onRemove = { viewModel.setBookmarked(mark.ref, false) })
                    }
                }
            }
        }
    }
}

@Composable
private fun surahTitle(surah: Surah): String =
    if (isArabicUi()) stringResource(R.string.quran_surah_name, surah.arabicName) else surah.transliteratedName

@Composable
private fun revelationLabel(surah: Surah): String =
    stringResource(if (surah.revelation == Revelation.MECCAN) R.string.quran_meccan else R.string.quran_medinan)

@Composable
private fun ayahCount(count: Int): String = pluralStringResource(R.plurals.quran_ayah_count, count, num(count))

@Composable
private fun ListRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
        Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(1.dp).background(Noor.colors.divider))
    }
}

@Composable
private fun SurahRow(surah: Surah, onClick: () -> Unit) {
    val arabic = isArabicUi()
    ListRow(onClick) {
        StarBadge(num(surah.number))
        Spacer(Modifier.width(NoorSpacing.lg))
        Column(Modifier.weight(1f)) {
            Text(surahTitle(surah), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            val details = listOfNotNull(if (arabic) null else surah.englishName, revelationLabel(surah), ayahCount(surah.ayahCount))
            Text(details.joinToString(" · "), style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!arabic) {
            Text(surah.arabicName, style = Noor.type.dhikr, color = Noor.colors.islamic, maxLines = 1)
        }
    }
}

@Composable
private fun JuzRow(juz: JuzStart, onClick: () -> Unit) {
    val name = if (isArabicUi()) juz.surah.arabicName else juz.surah.transliteratedName
    ListRow(onClick) {
        StarBadge(num(juz.number))
        Spacer(Modifier.width(NoorSpacing.lg))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.quran_juz, num(juz.number)), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            Text(stringResource(R.string.quran_juz_starts, name, num(juz.ref.ayah)), style = Noor.type.caption, color = Noor.colors.textSecondary)
        }
    }
}

@Composable
private fun ContinueRow(at: ReadingPosition, onClick: () -> Unit) {
    val name = if (isArabicUi()) at.surah.arabicName else at.surah.transliteratedName
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large, islamicTint = true)
            .clip(NoorShapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphCircle(NoorIcons.Bookmark, size = 36.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.hub_continue_reading), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            Text(stringResource(R.string.hub_reading_position, name, num(at.ref.ayah)), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        Icon(NoorIcons.Forward, null, tint = Noor.colors.textTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BookmarkRow(mark: ReadingPosition, onOpen: () -> Unit, onRemove: () -> Unit) {
    val name = if (isArabicUi()) mark.surah.arabicName else mark.surah.transliteratedName
    ListRow(onOpen) {
        GlyphCircle(NoorIcons.BookmarkFilled, size = 40.dp)
        Spacer(Modifier.width(NoorSpacing.lg))
        Text(
            stringResource(R.string.hub_reading_position, name, num(mark.ref.ayah)),
            style = Noor.type.body,
            color = Noor.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        NoorIconButton(NoorIcons.Close, stringResource(R.string.quran_remove_bookmark), tint = Noor.colors.textTertiary, onClick = onRemove)
    }
}

@Composable
private fun QuranSearchResults(search: QuranSearchState, open: (AyahRef) -> Unit) {
    when (search) {
        QuranSearchState.Idle -> LoadingBlock()
        QuranSearchState.TooShort -> Text(
            stringResource(R.string.quran_search_short),
            style = Noor.type.bodySmall,
            color = Noor.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(NoorSpacing.xl),
        )
        is QuranSearchState.Results -> if (search.hits.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.quran_search_none_title),
                message = stringResource(R.string.quran_search_none_message),
                icon = NoorIcons.Quran,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            IslamicList {
                item {
                    Text(
                        if (search.capped) stringResource(R.string.quran_results_capped, num(search.hits.size)) else "${stringResource(R.string.quran_results)} · ${num(search.hits.size)}",
                        style = Noor.type.label,
                        color = Noor.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
                    )
                }
                items(search.hits, key = { "${it.ref.surah}:${it.ref.ayah}" }) { hit -> SearchHitCard(hit) { open(hit.ref) } }
            }
        }
    }
}

@Composable
private fun SearchHitCard(hit: QuranHit, onClick: () -> Unit) {
    val name = if (isArabicUi()) hit.surah.arabicName else hit.surah.transliteratedName
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .clip(NoorShapes.large)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
    ) {
        Text(hit.text, style = Noor.type.dhikr, color = Noor.colors.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(stringResource(R.string.hub_reading_position, name, num(hit.ref.ayah)), style = Noor.type.caption, color = Noor.colors.islamic)
    }
}

// Reader ----------------------------------------------------------------------------------------

@Composable
fun ReaderPage(
    surah: Int,
    startAyah: Int,
    onBack: () -> Unit,
    onOpenSurah: (Int) -> Unit,
    viewModel: QuranViewModel = hiltViewModel(),
    islamic: IslamicViewModel = hiltViewModel(),
) {
    LaunchedEffect(surah) { viewModel.open(surah) }
    val reader by viewModel.reader.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val settings by islamic.settings.collectAsStateWithLifecycle()
    val state = reader?.takeIf { it.surah.number == surah }
    var showSize by rememberSaveable { mutableStateOf(false) }
    val scale = settings?.islamic?.quranTextScale ?: 100
    val title = state?.surah?.let { surahTitle(it) }.orEmpty()
    val motion = Noor.motion
    // The surah's own frame heads the page, so its name stays small in the bar.
    IslamicPageScaffold(
        title = title,
        onBack = onBack,
        largeTitle = false,
        actions = { NoorIconButton(NoorIcons.TextSize, stringResource(R.string.quran_text_size)) { showSize = !showSize } },
    ) {
        AnimatedVisibility(
            visible = showSize,
            enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
            exit = shrinkVertically(motion.standard()) + fadeOut(motion.quick()),
        ) {
            TextSizeBar(scale) { next -> islamic.update { it.copy(islamic = it.islamic.copy(quranTextScale = next)) } }
        }
        if (state == null) {
            LoadingBlock()
        } else {
            ReaderList(state, startAyah, scale, bookmarks, viewModel, onOpenSurah)
        }
    }
}

@Composable
private fun TextSizeBar(scale: Int, onChange: (Int) -> Unit) {
    val steps = IslamicSettings.textScales
    val index = steps.indexOf(scale).takeIf { it >= 0 } ?: steps.indexOf(100)
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.pill)
            .padding(horizontal = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoorIconButton(NoorIcons.Minus, stringResource(R.string.quran_text_smaller), tint = if (index > 0) Noor.colors.textPrimary else Noor.colors.textTertiary) {
            if (index > 0) onChange(steps[index - 1])
        }
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) { stateDescription = "${steps[index]}%" },
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { i, _ ->
                val size = if (i == index) 10.dp else 6.dp
                Box(
                    Modifier.size(size).clip(NoorShapes.pill)
                        .background(if (i <= index) Noor.colors.islamic else Noor.colors.textTertiary.copy(alpha = 0.4f)),
                )
            }
        }
        NoorIconButton(NoorIcons.Plus, stringResource(R.string.quran_text_larger), tint = if (index < steps.lastIndex) Noor.colors.textPrimary else Noor.colors.textTertiary) {
            if (index < steps.lastIndex) onChange(steps[index + 1])
        }
    }
}

@Composable
private fun ReaderList(
    state: ReaderState,
    startAyah: Int,
    scale: Int,
    bookmarks: Set<AyahRef>,
    viewModel: QuranViewModel,
    onOpenSurah: (Int) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = hapticsOn()
    val surah = state.surah
    val listState = rememberLazyListState()
    // Items before the first ayah: the surah's frame, then the Bismillah when it has one.
    val leading = if (state.bismillah != null) 2 else 1
    var positioned by rememberSaveable(surah.number) { mutableStateOf(false) }
    var selected by rememberSaveable(surah.number) { mutableStateOf<Int?>(null) }
    LaunchedEffect(state) {
        if (!positioned) {
            val ayah = startAyah.coerceIn(1, surah.ayahCount)
            if (ayah > 1) listState.scrollToItem(leading + ayah - 1)
            positioned = true
            viewModel.saveProgress(AyahRef(surah.number, ayah))
        }
    }
    // The first ayah in view, once scrolling stops, is where reading continues next time.
    LaunchedEffect(state, listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .filter { (_, scrolling) -> !scrolling && positioned }
            .map { (first, _) -> (first - leading + 1).coerceIn(1, surah.ayahCount) }
            .distinctUntilChanged()
            .collect { ayah -> viewModel.saveProgress(AyahRef(surah.number, ayah)) }
    }
    val base = Noor.type.quran
    val style = remember(base, scale) { base.copy(fontSize = base.fontSize * (scale / 100f), lineHeight = base.lineHeight * (scale / 100f)) }
    val copiedText = stringResource(R.string.quran_copied)
    val shareTitle = stringResource(R.string.quran_share)
    val surahName = surah.arabicName
    IslamicList(state = listState) {
        item(key = "frame") { SurahFrame(state) }
        state.bismillah?.let { text ->
            item(key = "bismillah") {
                Text(
                    text,
                    style = Noor.type.quranHeading,
                    color = Noor.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
                )
            }
        }
        itemsIndexed(state.ayahs, key = { _, ayah -> ayah.ref.ayah }) { _, ayah ->
            val number = ayah.ref.ayah
            val reference = stringResource(R.string.quran_reference, surahName, mushafNumber(number))
            AyahItem(
                ayah = ayah,
                style = style,
                bookmarked = ayah.ref in bookmarks,
                selected = selected == number,
                juzMark = state.juzMarks[number],
                onTap = { selected = if (selected == number) null else number },
                onLongPress = {
                    val on = ayah.ref !in bookmarks
                    viewModel.setBookmarked(ayah.ref, on)
                    view.confirm(haptics)
                },
                onBookmark = { viewModel.setBookmarked(ayah.ref, ayah.ref !in bookmarks) },
                onCopy = {
                    context.copyText(reference, "${ayah.text} $reference")
                    Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                    selected = null
                },
                onShare = {
                    context.shareText("${ayah.text} $reference", shareTitle)
                    selected = null
                },
            )
        }
        item(key = "footer") { ReaderFooter(state, onOpenSurah) }
    }
}

/**
 * The surah's heading: its name, then where it was revealed, its length and where it sits in the
 * mushaf, with a short gold rule under it. No card: the reading page stays the calmest in NOOR,
 * nothing but the text on the night sky.
 */
@Composable
private fun SurahFrame(state: ReaderState) {
    val surah = state.surah
    val arabic = isArabicUi()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = NoorSpacing.xl)
            .padding(top = NoorSpacing.lg, bottom = NoorSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "سورة ${surah.arabicName}",
            style = Noor.type.quranHeading,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (!arabic) {
            Text("${surah.transliteratedName} · ${surah.englishName}", style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        Text(
            stringResource(R.string.quran_info, revelationLabel(surah), ayahCount(surah.ayahCount), num(state.juz), num(state.page)),
            style = Noor.type.label,
            color = Noor.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = NoorSpacing.xs),
        )
        Box(
            Modifier
                .padding(top = NoorSpacing.lg)
                .size(width = SurahRuleWidth, height = SurahRuleHeight)
                .clip(NoorShapes.pill)
                .background(Noor.colors.islamic),
        )
    }
}

private val SurahRuleWidth = 40.dp
private val SurahRuleHeight = 2.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AyahItem(
    ayah: Ayah,
    style: TextStyle,
    bookmarked: Boolean,
    selected: Boolean,
    juzMark: Int?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val islamicColor = Noor.colors.islamic
    val motion = Noor.motion
    val text = remember(ayah, islamicColor) {
        buildAnnotatedString {
            append(ayah.text)
            append(' ')
            // U+06DD END OF AYAH followed by the number: the Amiri Quran font draws the number
            // inside the ayah ornament.
            withStyle(SpanStyle(color = islamicColor)) { append('۝'); append(mushafNumber(ayah.ref.ayah)) }
        }
    }
    val ayahLabel = stringResource(R.string.quran_ayah_description, num(ayah.ref.ayah))
    val bookmarkedLabel = stringResource(R.string.quran_bookmarked)
    val bookmarkLabel = stringResource(if (bookmarked) R.string.quran_remove_bookmark else R.string.quran_bookmark)
    Column(Modifier.fillMaxWidth()) {
        if (juzMark != null) {
            Text(
                stringResource(R.string.quran_juz, num(juzMark)),
                style = Noor.type.label,
                color = Noor.colors.islamic,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = NoorSpacing.sm),
            )
        }
        Text(
            text,
            style = style,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Justify,
            modifier = Modifier
                .padding(horizontal = NoorSpacing.sm)
                .fillMaxWidth()
                .clip(NoorShapes.medium)
                .then(if (selected) Modifier.background(islamicColor.copy(alpha = 0.10f)) else Modifier)
                .drawBehind {
                    if (bookmarked) {
                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - 3.dp.toPx() else 0f
                        drawRect(islamicColor, topLeft = Offset(x, 8.dp.toPx()), size = Size(3.dp.toPx(), size.height - 16.dp.toPx()))
                    }
                }
                .combinedClickable(onClick = onTap, onLongClick = onLongPress, onLongClickLabel = bookmarkLabel)
                .semantics {
                    contentDescription = "$ayahLabel. ${ayah.text}"
                    if (bookmarked) stateDescription = bookmarkedLabel
                    onLongClick(bookmarkLabel) { onLongPress(); true }
                }
                .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
        )
        AnimatedVisibility(
            visible = selected,
            enter = expandVertically(motion.standard()) + fadeIn(motion.standard()),
            exit = shrinkVertically(motion.quick()) + fadeOut(motion.quick()),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm, Alignment.CenterHorizontally),
            ) {
                NoorSecondaryButton(
                    bookmarkLabel,
                    onBookmark,
                    icon = if (bookmarked) NoorIcons.BookmarkFilled else NoorIcons.Bookmark,
                    contentColor = Noor.colors.islamic,
                )
                NoorSecondaryButton(stringResource(R.string.quran_copy), onCopy, icon = NoorIcons.Copy)
                NoorSecondaryButton(stringResource(R.string.quran_share), onShare, icon = NoorIcons.Share)
            }
        }
    }
}

@Composable
private fun ReaderFooter(state: ReaderState, onOpenSurah: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = NoorSpacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(horizontal = NoorSpacing.lg), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            state.previous?.let { previous ->
                NoorSecondaryButton(
                    stringResource(R.string.quran_previous_surah, surahShortName(previous)),
                    { onOpenSurah(previous.number) },
                    modifier = Modifier.weight(1f),
                )
            }
            state.next?.let { next ->
                NoorSecondaryButton(
                    stringResource(R.string.quran_next_surah, surahShortName(next)),
                    { onOpenSurah(next.number) },
                    modifier = Modifier.weight(1f),
                    contentColor = Noor.colors.islamic,
                )
            }
        }
        SourceNote(stringResource(R.string.quran_source))
    }
}

@Composable
private fun surahShortName(surah: Surah): String = if (isArabicUi()) surah.arabicName else surah.transliteratedName
