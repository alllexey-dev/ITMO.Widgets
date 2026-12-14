package dev.alllexey.itmowidgets.core.files

import android.content.Context
import androidx.core.content.FileProvider
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import java.io.File
import kotlinx.coroutines.withContext

/**
 * The opened file of [folder] in `cacheDir` (`isu-files`, `request-files`), handed to the system viewer through the
 * app's `FileProvider` (`content://`, read permission for that one intent). Only the latest file of the folder is
 * kept. ISU attachments keep the folder and the authority they had before this class moved to core's `files`.
 */
class AndroidAttachmentFiles(
    private val context: Context,
    private val dispatchers: AppDispatchers,
    private val folder: AttachmentFolder,
) : AttachmentFiles {

    /** One of the cache paths of `res/xml/file_paths.xml`. */
    private val directory get() = File(context.cacheDir, folder.directory)

    override suspend fun save(name: String, mimeType: String, bytes: ByteArray): String = withContext(dispatchers.io) {
        val directory = directory
        directory.deleteRecursively()
        check(directory.mkdirs())
        val file = File(directory, name).apply { writeBytes(bytes) }
        FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", file).toString()
    }

    override suspend fun clear() {
        withContext(dispatchers.io) { directory.deleteRecursively() }
    }

    companion object {
        /** Matches the provider in the manifest: `${applicationId}.files`. */
        const val AUTHORITY_SUFFIX = ".files"
    }
}
