package com.noor.launcher.core.search.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.noor.launcher.core.common.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A folder chosen for search: its name, and whether NOOR can still read it. */
data class SearchFolder(val uri: String, val name: String, val readable: Boolean)

/** The folders the user gives search access to, through the system folder picker. */
@Singleton
class SearchFolders @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val resolver = context.contentResolver

    /**
     * Keeps read access to [tree] after NOOR restarts. Returns false if the folder's app does not
     * allow that; the folder is then not added, rather than silently forgotten at the next start.
     */
    fun keep(tree: Uri): Boolean = try {
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (e: SecurityException) {
        false
    }

    /** Gives the access back: the folder was removed from search. */
    fun release(tree: String) {
        try {
            resolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Already gone, for example after the folder was deleted.
        }
    }

    suspend fun describe(trees: List<String>): List<SearchFolder> = withContext(io) {
        val readable = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        trees.map { tree ->
            val uri = Uri.parse(tree)
            val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
            val canRead = tree in readable
            SearchFolder(tree, (if (canRead) displayName(context, uri) else null) ?: fallbackName(id), canRead)
        }
    }

    internal companion object {
        /** The chosen folder's own name, as its app reports it. */
        fun displayName(context: Context, tree: Uri): String? = try {
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            context.contentResolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.trim()?.ifEmpty { null } else null
            }
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }

        /** "primary:Documents/Work" → "Work", for a folder whose app no longer answers. */
        fun fallbackName(documentId: String): String =
            documentId.substringAfterLast(':').trimEnd('/').substringAfterLast('/').ifEmpty { documentId }
    }
}
