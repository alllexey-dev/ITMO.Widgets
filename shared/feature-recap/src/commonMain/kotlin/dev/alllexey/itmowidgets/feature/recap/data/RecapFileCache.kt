package dev.alllexey.itmowidgets.feature.recap.data

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.feature.recap.domain.RecapFiles
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/** [RecapFiles] in `cache/recap`; [scope] outlives the screen, so a file shared right before the close goes away too. */
class RecapFileCache internal constructor(
    private val directory: Path,
    private val fileSystem: FileSystem,
    private val dispatchers: AppDispatchers,
    private val scope: CoroutineScope,
) : RecapFiles, SessionDataCleaner {

    constructor(directories: AppDirectories, dispatchers: AppDispatchers, scope: CoroutineScope) :
        this(directories.cache / "recap", RecapFileSystem, dispatchers, scope)

    private val access = Mutex()
    private var file: Incoming? = null
    private var clearing: Job? = null

    override suspend fun begin(name: String, size: Long): Boolean {
        clearing?.cancel()
        return write {
            delete()
            if (!NAME.matches(name) || size !in 1..MAX_BYTES) return@write false
            fileSystem.createDirectories(directory)
            val path = directory / name
            fileSystem.write(path) {}
            file = Incoming(path, size)
            true
        }
    }

    override suspend fun append(piece: String): Boolean = write {
        val file = file ?: return@write false
        val bytes = Base64.decode(piece)
        if (file.written + bytes.size > file.size) return@write false
        fileSystem.appendingSink(file.path, mustExist = true).buffer().use { it.write(bytes) }
        file.written += bytes.size
        true
    }

    override suspend fun finish(): String? = access.withLock {
        file?.takeIf { it.written == it.size }?.path?.toString()
    }

    override suspend fun clear() {
        write {
            delete()
            true
        }
    }

    override fun clearLater() {
        clearing?.cancel()
        clearing = scope.launch {
            delay(KEPT)
            clear()
        }
    }

    override suspend fun clearSessionData() = clear()

    private fun delete() {
        file = null
        fileSystem.deleteRecursively(directory)
    }

    /** One change at a time, off the caller's thread; false when the disk or the piece fails. */
    private suspend fun write(change: () -> Boolean): Boolean = withContext(dispatchers.io) {
        access.withLock {
            try {
                change()
            } catch (_: IOException) {
                false
            } catch (_: IllegalArgumentException) {
                // Not base64.
                false
            }
        }
    }

    private class Incoming(val path: Path, val size: Long, var written: Long = 0)

    private companion object {
        val NAME = Regex("[A-Za-z0-9_-]+(\\.[A-Za-z0-9]+)?")

        /** A video of the page is about 50 MB. */
        const val MAX_BYTES = 400L * 1024 * 1024
        val KEPT = 10.minutes
    }
}
