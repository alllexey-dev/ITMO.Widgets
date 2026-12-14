package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/** 1: the last answer of one account. */
private const val FORMAT = 1

/**
 * The last successful answer: [requests] the student's own Заявки, [fetchedAt] the wall-clock time it came (epoch
 * milliseconds), [owner] the ISU of the account it belongs to.
 */
@Serializable
internal data class StoredRequests(
    val format: Int = FORMAT,
    val owner: Int? = null,
    val fetchedAt: Long,
    val requests: List<StoredRequest> = emptyList(),
)

/** One request as stored; instants in epoch milliseconds. */
@Serializable
internal data class StoredRequest(
    val id: Long,
    val name: String,
    val notice: String = "",
    val status: Int,
    val statusName: String = "",
    val templateId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** `noBackup/requests/requests.json`: never backed up, cleared with the session. Caller owns IO dispatch. */
class RequestsFileStore internal constructor(private val directory: Path, private val fileSystem: FileSystem) {
    constructor(directories: AppDirectories) : this(directories.noBackup / "requests", RequestsFileSystem)

    private val file = AtomicTextFile(directory / "requests.json", fileSystem)

    /** `null` without a file; throws on a corrupt file or another format. */
    internal fun read(): StoredRequests? {
        val text = file.read() ?: return null
        val stored = StoreJson.decodeFromString<StoredRequests>(text)
        check(stored.format == FORMAT) { "Unknown requests format ${stored.format}" }
        return stored
    }

    internal fun write(stored: StoredRequests) = file.write(StoreJson.encodeToString(stored))

    fun clear() = fileSystem.deleteRecursively(directory)
}

@OptIn(ExperimentalSerializationApi::class)
private val StoreJson = Json {
    explicitNulls = false
    ignoreUnknownKeys = true
    encodeDefaults = true
}
