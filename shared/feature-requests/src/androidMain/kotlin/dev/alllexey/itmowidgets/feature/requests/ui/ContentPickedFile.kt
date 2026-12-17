package dev.alllexey.itmowidgets.feature.requests.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * A file picked through the system's document or photo picker, read through the [resolver] only when it uploads and
 * never copied to storage. The name and size come from the provider's `OpenableColumns` when it gives them.
 */
internal class ContentPickedFile(private val resolver: ContentResolver, private val uri: Uri) : RequestPickedFile {

    private val meta: Pair<String?, Long?> = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null to null
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameColumn >= 0 && !cursor.isNull(nameColumn)) cursor.getString(nameColumn) else null
            val size = if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) cursor.getLong(sizeColumn) else null
            name to size
        }
    }.getOrNull() ?: (null to null)

    override val name: String = meta.first?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()

    override val mimeType: String = runCatching { resolver.getType(uri) }.getOrNull() ?: OCTET_STREAM

    override val size: Long? = meta.second?.takeIf { it >= 0 }

    override fun read(limit: Long): ByteArray? {
        val input = resolver.openInputStream(uri) ?: throw IOException("No stream")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) return@use null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    // A picked file is personal: nothing about it goes to a log.
    override fun toString(): String = "ContentPickedFile"

    private companion object {
        const val OCTET_STREAM = "application/octet-stream"
        const val BUFFER = 64 * 1024
    }
}
