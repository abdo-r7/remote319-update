package com.noor.launcher.feature.alarms.search

import android.content.Context
import androidx.annotation.StringRes
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.search.BilingualIndex
import com.noor.launcher.core.search.IndexEntry
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.alarms.R
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import javax.inject.Singleton

/** A page of NOOR's alarms that search opens: the list ([kind] null), or one alarm. */
internal data class AlarmEntry(val key: String, val kind: AlarmKind?, @StringRes val title: Int, val aliases: List<String>)

internal object AlarmsIndex {
    val entries: List<AlarmEntry> = listOf(
        AlarmEntry(
            "list", null, R.string.alarms_title,
            listOf("alarm", "alarms", "alarm clock", "wake up", "منبه", "منبهات", "المنبه", "منبة", "صحيان", "استيقاظ", "ايقاظ", "تنبيه الصبح"),
        ),
        AlarmEntry(
            "fajr", AlarmKind.FAJR, R.string.alarms_fajr,
            listOf("fajr", "fajr alarm", "dawn", "subh", "فجر", "منبه الفجر", "صلاة الفجر", "الصبح", "صلاة الصبح", "الصلاة خير من النوم"),
        ),
        AlarmEntry(
            "jumuah", AlarmKind.JUMUAH, R.string.alarms_jumuah,
            listOf("jumuah", "jumma", "jummah", "friday", "friday prayer", "kahf", "جمعة", "الجمعة", "صلاة الجمعة", "منبه الجمعة", "الكهف", "سورة الكهف"),
        ),
        AlarmEntry(
            "work", AlarmKind.WORK, R.string.alarms_work,
            listOf("work", "work alarm", "office", "job", "morning alarm", "عمل", "شغل", "منبه العمل", "منبه الشغل", "الدوام", "دوام"),
        ),
    )
}

/** NOOR's alarms in search: "منبه" finds the list, "فجر" the Fajr alarm's page. */
@Singleton
class AlarmsSearchProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SearchProvider {
    override val source = SearchSource.SETTINGS

    private val index: BilingualIndex<AlarmEntry> by lazy {
        BilingualIndex(context, AlarmsIndex.entries.map { IndexEntry(it, it.title, it.aliases) })
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> = index.search(query).map { match ->
        val entry = match.item
        SearchResult(
            id = "noor-alarms:${entry.key}",
            source = source,
            // Read on every search, so names follow a change of NOOR's language.
            title = context.getString(entry.title),
            subtitle = context.getString(R.string.search_alarms_subtitle),
            rank = match.rank,
            target = SearchTarget.Activity(NoorScreens.alarms(context, entry.kind?.name)),
            glyph = SearchGlyph.ALARM,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface AlarmsSearchModule {
    @Binds @IntoSet
    fun alarms(impl: AlarmsSearchProvider): SearchProvider
}
