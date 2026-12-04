package com.noor.launcher.core.search.files

import android.content.Intent
import android.net.Uri
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Files and documents by name, in the folders the user chose for search and nowhere else. The
 * extension alone ("pdf") lists those files too, after anything found by name.
 */
class FilesProvider @Inject constructor(
    private val index: FileIndex,
    private val settings: SettingsRepository,
) : SearchProvider {
    override val source = SearchSource.FILES

    override suspend fun prepare() {
        index.files(folders())
    }

    override fun release() = index.forget()

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val folders = folders()
        if (folders.isEmpty()) return emptyList()
        val text = query.normalized
        return index.files(folders)
            .mapNotNull { file -> rank(text, file).takeIf { it > MatchRank.NONE }?.let { file to it } }
            // Equally good matches: the most recently changed first.
            .sortedWith(compareByDescending<Pair<IndexedFile, MatchRank>> { it.second }.thenByDescending { it.first.modified })
            .take(source.limit)
            .map { (file, rank) -> file.toResult(rank) }
    }

    private suspend fun folders(): List<String> = settings.settings.first().search.fileFolders

    private fun rank(text: String, file: IndexedFile): MatchRank {
        val byName = TextMatch.rank(text, file.baseName)
        if (file.extension.isEmpty()) return byName
        // "تقرير pdf" (the whole name typed) matches like "تقرير"; "pdf" alone is only related.
        val withoutExtension = text.removeSuffix(" ${file.extension}").takeIf { it != text }?.let { TextMatch.rank(it, file.baseName) } ?: MatchRank.NONE
        val byExtension = if (text == file.extension) MatchRank.RELATED else MatchRank.NONE
        return maxOf(byName, withoutExtension, byExtension)
    }

    private fun IndexedFile.toResult(rank: MatchRank) = SearchResult(
        id = "file:$uri",
        source = source,
        title = name,
        subtitle = location,
        rank = rank,
        target = SearchTarget.Activity(
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        ),
        glyph = glyphFor(mimeType),
        image = uri.takeIf { hasThumbnail },
    )

    internal companion object {
        fun glyphFor(mimeType: String): SearchGlyph = when {
            mimeType.startsWith("image/") -> SearchGlyph.IMAGE
            mimeType.startsWith("video/") || mimeType.startsWith("audio/") -> SearchGlyph.MEDIA
            else -> SearchGlyph.DOCUMENT
        }
    }
}
