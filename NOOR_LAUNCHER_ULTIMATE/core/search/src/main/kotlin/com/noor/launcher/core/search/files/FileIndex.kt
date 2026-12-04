package com.noor.launcher.core.search.files

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * A file in one of the folders the user chose for search. [baseName] is the normalised name
 * without its extension; [location] is the folder it is in, from the chosen folder down.
 */
data class IndexedFile(
    val uri: String,
    val name: String,
    val baseName: String,
    val extension: String,
    val mimeType: String,
    val location: String,
    val modified: Long,
    val hasThumbnail: Boolean,
)

/** The files search knows about, read from the folders the user chose and nowhere else. */
interface FileIndex {
    /** The files in [folders] (tree URIs from the system folder picker), read again when stale. */
    suspend fun files(folders: List<String>): List<IndexedFile>

    /** Forgets the list. */
    fun forget()
}

/**
 * Lists the chosen folders through the Storage Access Framework: NOOR sees only what the user
 * picked in the system's folder picker, and needs no storage permission.
 */
@Singleton
class DocumentTreeIndex @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : FileIndex {

    /** Bounds that keep a huge folder from costing memory and battery. */
    data class Limits(val maxFiles: Int = 5_000, val maxDepth: Int = 8, val maxAgeMs: Long = 10 * 60_000L)

    internal var limits = Limits()

    private val mutex = Mutex()

    @Volatile private var cached: Snapshot? = null

    /** Bumped by [forget], so a walk that was under way then is not kept. */
    @Volatile private var generation = 0

    private class Snapshot(val folders: List<String>, val files: List<IndexedFile>, val readAt: Long)

    override suspend fun files(folders: List<String>): List<IndexedFile> {
        if (folders.isEmpty()) return emptyList()
        fresh(folders)?.let { return it }
        return withContext(io) {
            mutex.withLock {
                fresh(folders)?.let { return@withLock it }
                val startedAt = generation
                val files = ArrayList<IndexedFile>()
                val seen = HashSet<String>()
                for (folder in folders) {
                    if (files.size >= limits.maxFiles) break
                    list(Uri.parse(folder), files, seen)
                }
                if (generation == startedAt) cached = Snapshot(folders, files, SystemClock.elapsedRealtime())
                files
            }
        }
    }

    override fun forget() {
        generation++
        cached = null
    }

    private fun fresh(folders: List<String>): List<IndexedFile>? =
        cached?.takeIf { it.folders == folders && SystemClock.elapsedRealtime() - it.readAt < limits.maxAgeMs }?.files

    /**
     * Walks one chosen folder breadth-first, so the files nearest the top are kept first. [seen]
     * holds the documents already listed, so a folder chosen inside another is not listed twice.
     */
    private suspend fun list(tree: Uri, into: MutableList<IndexedFile>, seen: MutableSet<String>) {
        val rootId = try {
            DocumentsContract.getTreeDocumentId(tree)
        } catch (e: IllegalArgumentException) {
            return
        }
        val rootName = SearchFolders.displayName(context, tree) ?: SearchFolders.fallbackName(rootId)
        val queue = ArrayDeque(listOf(Folder(rootId, rootName, 0)))
        while (queue.isNotEmpty() && into.size < limits.maxFiles) {
            coroutineContext.ensureActive()
            val folder = queue.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder.id)
            val cursor = try {
                context.contentResolver.query(children, COLUMNS, null, null, null)
            } catch (e: SecurityException) {
                return // Access to this folder was taken back, for example when it was removed.
            } catch (e: IllegalArgumentException) {
                continue
            } catch (e: IllegalStateException) {
                continue
            } ?: continue
            cursor.use { c ->
                while (c.moveToNext() && into.size < limits.maxFiles) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1)?.trim().orEmpty()
                    // Hidden files and folders (".thumbnails", ".trash") are not the user's documents.
                    if (name.isEmpty() || name.startsWith('.')) continue
                    val mime = c.getString(2).orEmpty()
                    if (!seen.add("${tree.authority}/$id")) continue
                    if (mime == Document.MIME_TYPE_DIR) {
                        if (folder.depth + 1 < limits.maxDepth) queue.addLast(Folder(id, "${folder.path} › $name", folder.depth + 1))
                        continue
                    }
                    into += file(tree, id, name, mime, folder.path, c)
                }
            }
        }
    }

    private fun file(tree: Uri, id: String, name: String, mime: String, location: String, c: Cursor): IndexedFile {
        val dot = name.lastIndexOf('.')
        val hasExtension = dot in 1 until name.length - 1
        return IndexedFile(
            uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(),
            name = name,
            baseName = ArabicText.normalize(if (hasExtension) name.substring(0, dot) else name),
            extension = if (hasExtension) name.substring(dot + 1).lowercase() else "",
            mimeType = mime.ifEmpty { "application/octet-stream" },
            location = location,
            modified = if (c.isNull(3)) 0L else c.getLong(3),
            hasThumbnail = !c.isNull(4) && c.getInt(4) and Document.FLAG_SUPPORTS_THUMBNAIL != 0,
        )
    }

    private class Folder(val id: String, val path: String, val depth: Int)

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )
    }
}
