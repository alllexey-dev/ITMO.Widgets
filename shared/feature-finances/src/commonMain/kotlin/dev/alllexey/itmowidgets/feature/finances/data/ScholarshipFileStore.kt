package dev.alllexey.itmowidgets.feature.finances.data

import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import kotlinx.datetime.LocalDate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/** 1: the last answer of one account. */
private const val FORMAT = 1

/**
 * The last successful scholarship answer: [payouts] the Выплаты, [assignments] the assigned scholarships, [fetchedAt]
 * the wall-clock time it came, [owner] the ISU of the account it belongs to. Amounts are kopecks; no bank account and
 * no accounting comment is ever kept.
 */
@Serializable
internal data class StoredScholarship(
    val format: Int = FORMAT,
    val owner: Int? = null,
    val fetchedAt: Long,
    val payouts: List<StoredPayout> = emptyList(),
    val assignments: List<StoredAssignment> = emptyList(),
)

@Serializable
internal data class StoredPayout(val date: LocalDate, val kopecks: Long, val accruals: List<StoredAccrual> = emptyList())

@Serializable
internal data class StoredAccrual(val name: String, val kopecks: Long)

@Serializable
internal data class StoredAssignment(val kopecks: Long? = null, val periods: List<StoredPeriod> = emptyList())

@Serializable
internal data class StoredPeriod(val start: LocalDate? = null, val end: LocalDate? = null)

/**
 * `noBackup/finances/scholarship.json`, beside the tuition's file: never backed up, cleared with the session. Its
 * clear removes this file only, so the tuition's answer stays. Caller owns IO dispatch.
 */
class ScholarshipFileStore internal constructor(directory: Path, fileSystem: FileSystem) {
    constructor(directories: AppDirectories) : this(directories.noBackup / "finances", FinancesFileSystem)

    private val file = AtomicTextFile(directory / FILE_NAME, fileSystem)

    /** `null` without a file; throws on a corrupt file or another format. */
    internal fun read(): StoredScholarship? {
        val text = file.read() ?: return null
        val stored = StoreJson.decodeFromString<StoredScholarship>(text)
        check(stored.format == FORMAT) { "Unknown scholarship format ${stored.format}" }
        return stored
    }

    internal fun write(stored: StoredScholarship) = file.write(StoreJson.encodeToString(stored))

    fun clear() = file.write(null)

    internal companion object {
        const val FILE_NAME = "scholarship.json"
    }
}

@OptIn(ExperimentalSerializationApi::class)
private val StoreJson = Json {
    explicitNulls = false
    ignoreUnknownKeys = true
    encodeDefaults = true
}
