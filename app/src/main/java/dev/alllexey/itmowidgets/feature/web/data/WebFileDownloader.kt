package dev.alllexey.itmowidgets.feature.web.data

import android.webkit.URLUtil
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.feature.web.domain.ItmoWebPolicy
import dev.alllexey.itmowidgets.feature.web.domain.WebDownload
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A file the browser saved in its downloads directory, with the type the site named. */
data class WebFile(val file: File, val mimeType: String)

/**
 * Saves a file an official page offers for download (docs/features/itmo-web.md). The WebView cannot save a file
 * itself, so the request is repeated here with the cookies its store holds for the address ([cookies], never logged
 * or kept). Redirects are followed by hand: every hop must be an official HTTPS page ([allowed]) and gets only its
 * own cookies. [directory] holds one file, the last download, and is emptied on sign-out with the web store.
 */
class WebFileDownloader(
    private val directory: File,
    private val dispatchers: AppDispatchers,
    private val cookies: (url: String) -> String?,
    private val allowed: (url: String) -> Boolean = ItmoWebPolicy::isInternal,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val guessName: (url: String, disposition: String?, mimeType: String?) -> String = URLUtil::guessFileName,
) {
    /** The saved file, or null when the address is not an official one, the site refuses or the file is too large. */
    suspend fun download(request: WebDownload): WebFile? = withContext(dispatchers.io) {
        try {
            fetch(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** Deletes the saved file. */
    fun clear() {
        directory.listFiles()?.forEach { it.deleteRecursively() }
    }

    private suspend fun fetch(request: WebDownload): WebFile? {
        var address = request.url
        repeat(MAX_HOPS) {
            if (!allowed(address)) return null
            val connection = open(URL(address)).apply {
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                request.userAgent?.let { setRequestProperty("User-Agent", it) }
                cookies(address)?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Cookie", it) }
            }
            try {
                when (val code = connection.responseCode) {
                    in REDIRECTS -> address = URL(URL(address), connection.getHeaderField("Location") ?: return null).toString()
                    HttpURLConnection.HTTP_OK -> return save(connection, address, request)
                    else -> throw IOException("HTTP $code")
                }
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private suspend fun save(connection: HttpURLConnection, address: String, request: WebDownload): WebFile? {
        if (connection.contentLengthLong > MAX_BYTES) return null
        val disposition = connection.getHeaderField("Content-Disposition") ?: request.contentDisposition
        val mimeType = connection.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.mimeType?.takeIf { it.isNotBlank() } ?: DEFAULT_MIME_TYPE
        val name = safeName(guessName(address, disposition, mimeType))
        clear()
        directory.mkdirs()
        val target = File(directory, name)
        var total = 0L
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) {
                        output.close()
                        target.delete()
                        return null
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
        return WebFile(target, mimeType)
    }

    internal companion object {
        const val MAX_BYTES = 100L * 1024 * 1024
        private const val MAX_HOPS = 5
        private const val TIMEOUT_MS = 30_000
        private const val BUFFER_BYTES = 64 * 1024
        private const val DEFAULT_MIME_TYPE = "application/octet-stream"
        private const val MAX_NAME_LENGTH = 120
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        /** A plain file name: no path, no leading dot, at most [MAX_NAME_LENGTH] characters with the extension kept. */
        fun safeName(name: String): String {
            val plain = name.substringAfterLast('/').substringAfterLast('\\')
                .filterNot { it.isISOControl() || it in "\"<>|:*?" }.trim().trimStart('.')
            if (plain.isEmpty()) return "file"
            if (plain.length <= MAX_NAME_LENGTH) return plain
            val extension = plain.substringAfterLast('.', "").takeIf { it.length in 1..10 }?.let { ".$it" }.orEmpty()
            return plain.take(MAX_NAME_LENGTH - extension.length) + extension
        }
    }
}
