package com.noor.launcher.feature.spaces.search

import android.content.Context
import androidx.annotation.StringRes
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.search.BilingualIndex
import com.noor.launcher.core.search.IndexEntry
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.spaces.R
import com.noor.launcher.feature.spaces.SpacesDestinations
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A space search opens: the hub ([space] null), or one space, at [destination] (its own page unless
 * said otherwise). Only built spaces are listed.
 */
internal data class SpaceEntry(
    val space: NoorSpace?,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val glyph: SearchGlyph,
    val aliases: List<String>,
    val destination: String? = space?.id,
)

internal object SpacesIndex {
    val entries: List<SpaceEntry> = listOf(
        SpaceEntry(
            null, R.string.spaces_title, R.string.search_spaces_hub_subtitle, SearchGlyph.SPACES,
            listOf("spaces", "noor spaces", "مساحات", "المساحات", "مساحات نور", "مساحة"),
        ),
        SpaceEntry(
            NoorSpace.DRIVING, R.string.space_driving, R.string.search_spaces_subtitle, SearchGlyph.DRIVING,
            listOf(
                "driving", "drive", "driving mode", "car", "car mode", "android auto", "قيادة", "القيادة", "وضع القيادة",
                "سيارة", "السيارة", "وضع السيارة", "سواقة", "سياقة", "اندرويد اوتو",
            ),
        ),
        SpaceEntry(
            NoorSpace.TRAVEL, R.string.space_travel, R.string.search_spaces_subtitle, SearchGlyph.TRAVEL,
            listOf("travel", "trip", "journey", "flight", "traveller", "سفر", "السفر", "رحلة", "مسافر", "طيران", "سياحة"),
        ),
        SpaceEntry(
            NoorSpace.ENTERTAINMENT, R.string.space_entertainment, R.string.search_spaces_subtitle, SearchGlyph.MEDIA,
            listOf("entertainment", "fun", "leisure", "ترفيه", "الترفيه", "تسلية"),
        ),
        SpaceEntry(
            NoorSpace.TASKS, R.string.space_tasks, R.string.search_tasks_subtitle, SearchGlyph.TASKS,
            listOf("tasks", "task", "my tasks", "to do", "to-do", "todo", "task list", "مهام", "المهام", "مهامي", "مهمة", "المهمات", "مهماتي", "قائمة المهام"),
        ),
        SpaceEntry(
            NoorSpace.TASKS, R.string.search_new_task, R.string.search_tasks_subtitle, SearchGlyph.TASKS,
            listOf("new task", "add task", "add a task", "مهمة جديدة", "أضف مهمة", "اضف مهمة", "إضافة مهمة", "اضافة مهمة"),
            destination = SpacesDestinations.TASKS_NEW,
        ),
    )
}

/** NOOR's spaces in search: "قيادة" opens driving mode, "سفر" the travel space, "مهمة جديدة" a new task. */
@Singleton
class SpacesSearchProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SearchProvider {
    override val source = SearchSource.SETTINGS

    private val index: BilingualIndex<SpaceEntry> by lazy {
        BilingualIndex(context, SpacesIndex.entries.map { IndexEntry(it, it.title, it.aliases) })
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> = index.search(query).map { match ->
        val entry = match.item
        SearchResult(
            id = "noor-spaces:${entry.destination ?: "hub"}",
            source = source,
            // Read on every search, so names follow a change of NOOR's language.
            title = context.getString(entry.title),
            subtitle = context.getString(entry.subtitle),
            rank = match.rank,
            target = SearchTarget.Activity(NoorScreens.spaces(context, entry.destination)),
            glyph = entry.glyph,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
interface SpacesSearchModule {
    @Binds @IntoSet
    fun spaces(impl: SpacesSearchProvider): SearchProvider
}
