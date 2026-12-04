package com.noor.launcher.feature.islamic.search

import android.content.Context
import androidx.annotation.StringRes
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.data.islamic.AdhkarRepository
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.search.BilingualIndex
import com.noor.launcher.core.search.IndexEntry
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.islamic.IslamicDestinations as D
import com.noor.launcher.feature.islamic.R
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.first
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** A tool of the Islamic Center, found by its name or another word for it. */
internal data class IslamicTool(
    val destination: String,
    @StringRes val title: Int,
    val glyph: SearchGlyph,
    val aliases: List<String>,
)

internal object IslamicTools {
    val entries = listOf(
        IslamicTool(D.HUB, R.string.islamic_center, SearchGlyph.PRAYER, listOf("islamic center", "islam", "المركز الاسلامي", "اسلاميات")),
        IslamicTool(D.QURAN, R.string.tool_quran, SearchGlyph.QURAN, listOf("quran", "koran", "mushaf", "مصحف", "قران", "القران", "تلاوه")),
        IslamicTool(D.ADHKAR, R.string.tool_adhkar, SearchGlyph.ADHKAR, listOf("adhkar", "azkar", "dhikr", "dua", "hisn", "اذكار", "ذكر", "دعاء", "ادعيه", "حصن المسلم")),
        IslamicTool(D.TASBIH, R.string.tool_tasbih, SearchGlyph.TASBIH, listOf("tasbih", "tasbeeh", "counter", "misbaha", "سبحه", "مسبحه", "تسبيح", "عداد")),
        IslamicTool(D.PRAYERS, R.string.tool_prayers, SearchGlyph.PRAYER, listOf("prayer times", "salah", "salat", "adhan", "مواقيت", "صلاه", "اذان")),
        IslamicTool(D.QIBLA, R.string.tool_qibla, SearchGlyph.QIBLA, listOf("qibla", "kaaba", "makkah", "mecca", "compass", "قبله", "كعبه", "بوصله", "اتجاه")),
        IslamicTool(D.CALENDAR, R.string.tool_calendar, SearchGlyph.CALENDAR, listOf("hijri", "islamic calendar", "ramadan", "eid", "هجري", "تقويم", "رمضان", "عيد")),
        IslamicTool(D.NIGHT, R.string.tool_night, SearchGlyph.NIGHT, listOf("night clock", "bedside", "night mode", "ساعه ليليه", "ليل", "نوم")),
    )
}

/**
 * The Islamic Center in search: its tools by name, Hisn al-Muslim's chapters by title and the
 * Quran's ayahs by their words. Everything is read from the texts bundled with NOOR.
 */
@Singleton
class IslamicSearchProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val quran: QuranRepository,
    private val adhkar: AdhkarRepository,
    private val settings: SettingsRepository,
) : SearchProvider {
    override val source = SearchSource.ISLAMIC

    private val tools: BilingualIndex<IslamicTool> by lazy {
        BilingualIndex(context, IslamicTools.entries.map { IndexEntry(it, it.title, it.aliases) })
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val arabic = context.resources.configuration.locales[0]?.language == Locale.forLanguageTag("ar").language
        val toolSubtitle = context.getString(R.string.search_tool_subtitle)
        val found = tools.search(query).take(MAX_TOOLS).map { match ->
            val tool = match.item
            SearchResult(
                id = "islamic-tool:${tool.destination}",
                source = source,
                title = context.getString(tool.title),
                subtitle = toolSubtitle,
                rank = match.rank,
                target = SearchTarget.NoorIslamic(tool.destination),
                glyph = tool.glyph,
            )
        }.toMutableList()

        val chapters = adhkar.searchChapters(query.text).take(MAX_CHAPTERS)
        val adhkarSubtitle = context.getString(R.string.search_adhkar_subtitle)
        chapters.forEach { chapter ->
            found += SearchResult(
                id = "islamic-adhkar:${chapter.id}",
                source = source,
                title = if (arabic) chapter.arabicTitle else chapter.englishTitle,
                subtitle = adhkarSubtitle,
                rank = MatchRank.ALL_WORDS,
                target = SearchTarget.NoorIslamic(D.adhkarChapter(chapter.id)),
                glyph = SearchGlyph.ADHKAR,
            )
        }

        if (query.normalized.count(Char::isLetter) >= MIN_AYAH_LETTERS) {
            val meta = quran.metadata()
            val numerals = settings.settings.first().appearance.numerals
            quran.search(query.text, MAX_AYAHS).forEach { hit ->
                val surah = meta.surah(hit.ref.surah)
                found += SearchResult(
                    id = "islamic-ayah:${hit.ref.surah}:${hit.ref.ayah}",
                    source = source,
                    title = hit.text,
                    subtitle = context.getString(
                        R.string.search_ayah_subtitle,
                        if (arabic) surah.arabicName else surah.transliteratedName,
                        Numerals.format(hit.ref.ayah, numerals),
                    ),
                    rank = MatchRank.CONTAINS,
                    target = SearchTarget.NoorIslamic(D.reader(AyahRef(hit.ref.surah, hit.ref.ayah))),
                    glyph = SearchGlyph.QURAN,
                )
            }
        }
        return found
    }

    override suspend fun prepare() {
        quran.prepareSearch()
        adhkar.chapters()
    }

    private companion object {
        const val MAX_TOOLS = 2
        const val MAX_CHAPTERS = 2
        const val MAX_AYAHS = 4

        /** The Quran repository needs three letters; fewer would match thousands of ayahs. */
        const val MIN_AYAH_LETTERS = 3
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface IslamicSearchModule {
    @Binds @IntoSet
    fun islamic(impl: IslamicSearchProvider): SearchProvider
}
