package dev.alllexey.itmowidgets.core.files

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import platform.Foundation.NSURL

/**
 * The opened file of [folder] in the app's temporary directory (`tmp/isu-files`, `tmp/request-files`), which the
 * screen shows with Quick Look by its `file://` address. Only the latest file of the folder is kept.
 */
class IosAttachmentFiles(private val dispatchers: AppDispatchers, folder: AttachmentFolder) : AttachmentFiles {

    private val fileSystem = FileSystem.SYSTEM
    private val directory = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / folder.directory

    override suspend fun save(name: String, mimeType: String, bytes: ByteArray): String = withContext(dispatchers.io) {
        fileSystem.deleteRecursively(directory)
        fileSystem.createDirectories(directory)
        val path = directory / name
        fileSystem.write(path) { write(bytes) }
        checkNotNull(NSURL.fileURLWithPath(path.toString()).absoluteString)
    }

    override suspend fun clear() = withContext(dispatchers.io) { fileSystem.deleteRecursively(directory) }
}
