package com.noor.launcher.core.search.files

import android.app.Application
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentTreeIndexTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val documents = Robolectric.setupContentProvider(FakeDocumentsProvider::class.java, FakeDocumentsProvider.AUTHORITY).apply {
        folder("primary:Documents", "Documents")
        file("doc:report", "تقرير المشروع.pdf", "application/pdf", parent = "primary:Documents", modified = 100)
        file("doc:hidden", ".nomedia", "application/octet-stream", parent = "primary:Documents")
        file("doc:photo", "photo.jpg", "image/jpeg", parent = "primary:Documents", thumbnail = true)
        folder("dir:work", "Work", parent = "primary:Documents")
        file("doc:plan", "plan.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", parent = "dir:work")
        folder("dir:deep", "Deep", parent = "dir:work")
        file("doc:deep", "notes", "text/plain", parent = "dir:deep")
        folder("dir:thumbs", ".thumbnails", parent = "primary:Documents")
        file("doc:thumb", "x.jpg", "image/jpeg", parent = "dir:thumbs")
        folder("primary:Music", "Music")
        file("doc:song", "nasheed.mp3", "audio/mpeg", parent = "primary:Music")
    }
    private val docsTree = documents.tree("primary:Documents").toString()
    private val musicTree = documents.tree("primary:Music").toString()
    private val index = DocumentTreeIndex(context, Dispatchers.Unconfined)

    @Test
    fun `the chosen folder is listed with its subfolders, without hidden files`() = runTest {
        val files = index.files(listOf(docsTree)).associateBy { it.name }
        assertThat(files.keys).containsExactly("تقرير المشروع.pdf", "photo.jpg", "plan.docx", "notes")
        val report = files.getValue("تقرير المشروع.pdf")
        assertThat(report.baseName).isEqualTo("تقرير المشروع")
        assertThat(report.extension).isEqualTo("pdf")
        assertThat(report.location).isEqualTo("Documents")
        assertThat(report.modified).isEqualTo(100)
        assertThat(report.uri).isEqualTo(DocumentsContract.buildDocumentUriUsingTree(documents.tree("primary:Documents"), "doc:report").toString())
        assertThat(files.getValue("photo.jpg").hasThumbnail).isTrue()
        assertThat(report.hasThumbnail).isFalse()
        assertThat(files.getValue("plan.docx").location).isEqualTo("Documents › Work")
        assertThat(files.getValue("notes").location).isEqualTo("Documents › Work › Deep")
        assertThat(files.getValue("notes").extension).isEmpty()
    }

    @Test
    fun `a folder chosen inside another is not listed twice`() = runTest {
        val work = documents.tree("dir:work").toString()
        val names = index.files(listOf(docsTree, work)).map { it.name }
        assertThat(names.count { it == "plan.docx" }).isEqualTo(1)
        assertThat(names.count { it == "notes" }).isEqualTo(1)
    }

    @Test
    fun `a huge folder is cut off, nearest files first`() = runTest {
        index.limits = DocumentTreeIndex.Limits(maxDepth = 2)
        assertThat(index.files(listOf(docsTree)).map { it.name }).doesNotContain("notes")
        index.forget()
        index.limits = DocumentTreeIndex.Limits(maxFiles = 2)
        assertThat(index.files(listOf(docsTree)).map { it.name }).containsExactly("تقرير المشروع.pdf", "photo.jpg")
    }

    @Test
    fun `a walk that was under way when file search was turned off is not kept`() = runTest {
        documents.whileReading = { index.forget() }
        assertThat(index.files(listOf(musicTree)).map { it.name }).containsExactly("nasheed.mp3")
        documents.whileReading = null

        val before = documents.queries
        index.files(listOf(musicTree))
        assertThat(documents.queries).isGreaterThan(before)
    }

    @Test
    fun `the list is kept until the folders change, and a folder that lost access is skipped`() = runTest {
        index.files(listOf(docsTree))
        val reads = documents.queries
        index.files(listOf(docsTree))
        assertThat(documents.queries).isEqualTo(reads)

        documents.revoked += "primary:Documents"
        assertThat(index.files(listOf(docsTree, musicTree)).map { it.name }).containsExactly("nasheed.mp3")
    }

    @Test
    fun `search keeps access to a chosen folder, names it, and gives the access back`() = runTest {
        val folders = SearchFolders(context, Dispatchers.Unconfined)
        assertThat(folders.keep(documents.tree("primary:Documents"))).isTrue()
        assertThat(context.contentResolver.persistedUriPermissions.map { it.uri.toString() to it.isReadPermission })
            .containsExactly(docsTree to true)
        assertThat(folders.describe(listOf(docsTree))).containsExactly(SearchFolder(docsTree, "Documents", readable = true))

        folders.release(docsTree)
        assertThat(context.contentResolver.persistedUriPermissions).isEmpty()
        // Without access, the folder is named from its path and marked unreadable.
        assertThat(folders.describe(listOf(docsTree))).containsExactly(SearchFolder(docsTree, "Documents", readable = false))
        assertThat(SearchFolders.fallbackName("primary:Documents/Work")).isEqualTo("Work")
    }
}
