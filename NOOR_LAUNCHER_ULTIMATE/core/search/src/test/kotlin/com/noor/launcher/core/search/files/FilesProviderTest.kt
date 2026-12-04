package com.noor.launcher.core.search.files

import android.content.Intent
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.SearchSettings
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilesProviderTest {

    private class FakeIndex(val files: List<IndexedFile>) : FileIndex {
        var reads = 0
        var forgotten = 0
        override suspend fun files(folders: List<String>): List<IndexedFile> {
            reads++
            return files
        }
        override fun forget() {
            forgotten++
        }
    }

    private fun file(name: String, mime: String, modified: Long, location: String = "Documents", thumbnail: Boolean = false): IndexedFile {
        val dot = name.lastIndexOf('.')
        return IndexedFile(
            uri = "content://docs/tree/root/document/${name.hashCode()}",
            name = name,
            baseName = ArabicText.normalize(if (dot > 0) name.substring(0, dot) else name),
            extension = if (dot > 0) name.substring(dot + 1).lowercase() else "",
            mimeType = mime,
            location = location,
            modified = modified,
            hasThumbnail = thumbnail,
        )
    }

    private val reportOld = file("report 2023.pdf", "application/pdf", modified = 1)
    private val reportNew = file("report_2024.pdf", "application/pdf", modified = 5)
    private val workReport = file("work report.docx", "application/msword", modified = 9, location = "Documents › Work")
    private val taqrir = file("تقرير المشروع.pdf", "application/pdf", modified = 3)
    private val photo = file("صورة العائلة.jpg", "image/jpeg", modified = 7, thumbnail = true)
    private val song = file("nasheed.mp3", "audio/mpeg", modified = 2)

    private val index = FakeIndex(listOf(reportOld, reportNew, workReport, taqrir, photo, song))
    private val settings = FakeSettingsRepository(NoorSettings(search = SearchSettings(files = true, fileFolders = listOf("content://docs/tree/root"))))
    private val provider = FilesProvider(index, settings)

    private suspend fun names(query: String) = provider.search(SearchQuery(query)).map { it.title }

    @Test
    fun `names rank like every other source, the newest first among equals`() = runTest {
        val results = provider.search(SearchQuery("report"))
        assertThat(results.map { it.title }).containsExactly("report_2024.pdf", "report 2023.pdf", "work report.docx").inOrder()
        assertThat(results.map { it.rank }).containsExactly(MatchRank.PREFIX, MatchRank.PREFIX, MatchRank.WORD_PREFIX).inOrder()
        assertThat(names("التقرير")).containsExactly("تقرير المشروع.pdf")
        assertThat(names("مشروع")).containsExactly("تقرير المشروع.pdf")
    }

    @Test
    fun `the whole name with its extension finds the file, and the extension alone lists that kind`() = runTest {
        assertThat(provider.search(SearchQuery("report_2024.pdf")).first().let { it.title to it.rank })
            .isEqualTo("report_2024.pdf" to MatchRank.EXACT)
        val pdfs = provider.search(SearchQuery("pdf"))
        assertThat(pdfs.map { it.title }).containsExactly("report_2024.pdf", "تقرير المشروع.pdf", "report 2023.pdf").inOrder()
        assertThat(pdfs.map { it.rank }.distinct()).containsExactly(MatchRank.RELATED)
    }

    @Test
    fun `a row opens the file in the user's app for its type, with read access granted`() = runTest {
        val row = provider.search(SearchQuery("work")).single()
        assertThat(row.subtitle).isEqualTo("Documents › Work")
        assertThat(row.glyph).isEqualTo(SearchGlyph.DOCUMENT)
        assertThat(row.image).isNull()
        val intent = (row.target as SearchTarget.Activity).intent
        assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(intent.data.toString()).isEqualTo(workReport.uri)
        assertThat(intent.type).isEqualTo("application/msword")
        assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)

        val picture = provider.search(SearchQuery("صوره")).single()
        assertThat(picture.glyph).isEqualTo(SearchGlyph.IMAGE)
        assertThat(picture.image).isEqualTo(photo.uri)
        assertThat(provider.search(SearchQuery("nasheed")).single().glyph).isEqualTo(SearchGlyph.MEDIA)
    }

    @Test
    fun `with no folder chosen nothing is read, and turning the source off forgets the list`() = runTest {
        settings.update { it.copy(search = it.search.copy(fileFolders = emptyList())) }
        assertThat(provider.search(SearchQuery("report"))).isEmpty()
        assertThat(index.reads).isEqualTo(0)
        provider.release()
        assertThat(index.forgotten).isEqualTo(1)
    }
}
