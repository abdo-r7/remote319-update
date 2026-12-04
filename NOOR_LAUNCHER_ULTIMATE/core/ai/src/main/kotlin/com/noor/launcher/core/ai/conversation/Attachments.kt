package com.noor.launcher.core.ai.conversation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/** A file copied into NOOR's own files, ready to send with a question. */
data class PendingAttachment(val path: String, val name: String, val mediaType: String) {
    val isImage: Boolean get() = mediaType.startsWith("image/")
}

sealed interface AttachmentImport {
    data class Ready(val attachment: PendingAttachment) : AttachmentImport

    /** Not a PDF, a text file or a picture. */
    data object Unsupported : AttachmentImport

    /** Over [Attachments.MAX_PDF_BYTES] (PDF) or [Attachments.MAX_TEXT_BYTES] (text). */
    data object TooLarge : AttachmentImport

    data object Unreadable : AttachmentImport
}

/**
 * Files the user sends to the online assistant: PDFs and text files as documents, pictures as
 * images. Each is copied into NOOR's own files when it is chosen (pictures scaled down to what the
 * model reads, and re-encoded, which leaves out their location and other metadata), kept with its
 * conversation, and deleted with it. A message stores only a placeholder ([ConversationStore.FILE_BLOCK]);
 * the file's content is put in when a request is sent.
 */
@Singleton
class Attachments @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ConversationStore,
) {
    suspend fun import(uri: Uri): AttachmentImport = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val type = resolver.getType(uri)?.lowercase().orEmpty()
            val name = displayName(uri)
            when {
                type == PDF || name.endsWith(".pdf", ignoreCase = true) -> copy(uri, name, PDF, "pdf", MAX_PDF_BYTES)
                type.startsWith("text/") || TEXT_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } ->
                    copy(uri, name, TEXT, "txt", MAX_TEXT_BYTES)
                type.startsWith("image/") -> image(uri, name)
                else -> AttachmentImport.Unsupported
            }
        } catch (e: IOException) {
            AttachmentImport.Unreadable
        } catch (e: SecurityException) {
            AttachmentImport.Unreadable
        }
    }

    /** Deletes a file that was chosen but not sent. */
    suspend fun discard(attachment: PendingAttachment) = withContext(Dispatchers.IO) {
        if (attachment.path.startsWith("${ConversationStore.ATTACHMENTS_DIR}/")) store.attachmentFile(attachment.path).delete()
    }

    /** The placeholder a message stores for [attachment]. */
    fun placeholder(attachment: PendingAttachment): JSONObject = JSONObject()
        .put("type", ConversationStore.FILE_BLOCK)
        .put("path", attachment.path)
        .put("name", attachment.name)
        .put("media_type", attachment.mediaType)

    /**
     * The content block a placeholder stands for, as the API takes it: a document for a PDF or a
     * text file, an image for a picture. A file that is gone becomes a note saying so.
     */
    fun expand(placeholder: JSONObject): JSONObject {
        val file = store.attachmentFile(placeholder.optString("path"))
        val name = placeholder.optString("name")
        val type = placeholder.optString("media_type")
        if (!file.isFile) return JSONObject().put("type", "text").put("text", "[The attached file \"$name\" is no longer on the phone.]")
        return when {
            type == PDF -> JSONObject().put("type", "document").put("title", name).put(
                "source",
                JSONObject().put("type", "base64").put("media_type", PDF).put("data", Base64.getEncoder().encodeToString(file.readBytes())),
            )
            type == TEXT -> JSONObject().put("type", "document").put("title", name).put(
                "source",
                JSONObject().put("type", "text").put("media_type", TEXT).put("data", file.readText(Charsets.UTF_8)),
            )
            else -> JSONObject().put("type", "image").put(
                "source",
                JSONObject().put("type", "base64").put("media_type", type).put("data", Base64.getEncoder().encodeToString(file.readBytes())),
            )
        }
    }

    private fun copy(uri: Uri, name: String, type: String, extension: String, limit: Long): AttachmentImport {
        val path = store.newAttachmentPath(extension)
        val target = store.attachmentFile(path)
        target.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(uri) ?: return AttachmentImport.Unreadable
        var copied = 0L
        input.use { source ->
            target.outputStream().use { sink ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > limit) {
                        sink.close()
                        target.delete()
                        return AttachmentImport.TooLarge
                    }
                    sink.write(buffer, 0, read)
                }
            }
        }
        if (copied == 0L) {
            target.delete()
            return AttachmentImport.Unreadable
        }
        if (type == TEXT && !validUtf8(target)) {
            target.delete()
            return AttachmentImport.Unsupported
        }
        return AttachmentImport.Ready(PendingAttachment(path, name, type))
    }

    private fun image(uri: Uri, name: String): AttachmentImport {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_IMAGE_SIDE) {
                val scale = MAX_IMAGE_SIDE.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val path = store.newAttachmentPath("jpg")
        val target: File = store.attachmentFile(path)
        target.parentFile?.mkdirs()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        return AttachmentImport.Ready(PendingAttachment(path, name, JPEG))
    }

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "file" }

    private fun validUtf8(file: File): Boolean = runCatching {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(file.readBytes()))
    }.isSuccess

    companion object {
        const val PDF = "application/pdf"
        const val TEXT = "text/plain"
        const val JPEG = "image/jpeg"

        /** At most this many files with one message. */
        const val MAX_FILES = 3
        const val MAX_PDF_BYTES = 10L * 1024 * 1024
        const val MAX_TEXT_BYTES = 512L * 1024
        private const val MAX_IMAGE_SIDE = 1568
        private const val JPEG_QUALITY = 85
        private const val BUFFER = 64 * 1024
        private val TEXT_EXTENSIONS = listOf(".txt", ".md", ".csv")
    }
}
