package com.noor.launcher.core.search.files

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/**
 * Stands in for an app that offers folders through the system folder picker. Answers the two
 * questions NOOR asks: a document's own row, and a folder's children.
 */
class FakeDocumentsProvider : ContentProvider() {
    class Doc(val name: String, val mime: String, val modified: Long = 0, val flags: Int = 0, val parent: String? = null)

    val docs = LinkedHashMap<String, Doc>()
    var queries = 0

    /** Folders whose access was taken back: reading them fails as it does on a phone. */
    val revoked = mutableSetOf<String>()

    /** Runs as a folder is read, to stand for something happening meanwhile on another thread. */
    var whileReading: (() -> Unit)? = null

    fun folder(id: String, name: String, parent: String? = null) {
        docs[id] = Doc(name, Document.MIME_TYPE_DIR, parent = parent)
    }

    fun file(id: String, name: String, mime: String, parent: String, modified: Long = 0, thumbnail: Boolean = false) {
        docs[id] = Doc(name, mime, modified, if (thumbnail) Document.FLAG_SUPPORTS_THUMBNAIL else 0, parent)
    }

    fun tree(rootId: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, rootId)

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        queries++
        whileReading?.invoke()
        val segments = uri.pathSegments // tree/{root}/document/{id}[/children]
        if (segments[1] in revoked) throw SecurityException("No access to ${segments[1]}")
        val id = segments[3]
        val rows = if (segments.size == 5) docs.filterValues { it.parent == id } else docs.filterKeys { it == id }
        val columns = projection ?: emptyArray()
        return MatrixCursor(columns).apply {
            rows.forEach { (docId, doc) ->
                addRow(
                    columns.map {
                        when (it) {
                            Document.COLUMN_DOCUMENT_ID -> docId
                            Document.COLUMN_DISPLAY_NAME -> doc.name
                            Document.COLUMN_MIME_TYPE -> doc.mime
                            Document.COLUMN_LAST_MODIFIED -> doc.modified
                            Document.COLUMN_FLAGS -> doc.flags
                            else -> null
                        }
                    },
                )
            }
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "com.noor.test.documents"
    }
}
