package dev.alllexey.itmowidgets.feature.requests.ui

import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.posix.memcpy

/**
 * The files the iOS app picks for a file field (docs/features/requests.md#files), made here so that their bytes are
 * read and copied in Kotlin, off the main thread when the upload runs, never in Swift. Nothing is written to storage.
 */
object RequestPickedFiles {

    /**
     * A file from the document picker: [url] is security-scoped and is opened only while it is read. [mimeType] is
     * what the platform says of its type (`application/octet-stream` when it does not know).
     */
    fun document(url: NSURL, mimeType: String): RequestPickedFile = DocumentFile(url, mimeType)

    /** A photo from the photo picker, already in memory as [data]; [name] its file name. */
    fun photo(data: NSData, name: String, mimeType: String): RequestPickedFile = PhotoFile(data, name, mimeType)

    @OptIn(ExperimentalForeignApi::class)
    private class DocumentFile(private val url: NSURL, override val mimeType: String) : RequestPickedFile {
        override val name: String = url.lastPathComponent.orEmpty()

        override val size: Long? = scoped(url) {
            val path = url.path ?: return@scoped null
            (NSFileManager.defaultManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue
        }

        override fun read(limit: Long): ByteArray? = scoped(url) {
            val data = checkNotNull(NSData.dataWithContentsOfURL(url)) { "The file could not be read" }
            if (data.length.toLong() > limit) null else data.toByteArray()
        }

        override fun toString(): String = "DocumentFile"
    }

    private class PhotoFile(
        private val data: NSData,
        override val name: String,
        override val mimeType: String,
    ) : RequestPickedFile {
        override val size: Long = data.length.toLong()

        override fun read(limit: Long): ByteArray? = if (size > limit) null else data.toByteArray()

        override fun toString(): String = "PhotoFile"
    }

    private inline fun <T> scoped(url: NSURL, block: () -> T): T {
        val started = url.startAccessingSecurityScopedResource()
        try {
            return block()
        } finally {
            if (started) url.stopAccessingSecurityScopedResource()
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { bytes ->
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    }
}
