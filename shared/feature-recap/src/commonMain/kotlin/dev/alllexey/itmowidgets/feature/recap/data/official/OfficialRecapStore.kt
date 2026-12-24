package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The numbers of [owner] (an ISU number); [complete] when no answer failed. Neither the token nor an address is kept. */
@Serializable
internal data class StoredOfficialRecap(
    val owner: Int,
    val complete: Boolean,
    val hours: Int? = null,
    val place: Int? = null,
    val nights: Int? = null,
    val streamStudents: Int? = null,
    val barsTotal: Double? = null,
) {
    fun recap() = OfficialRecap(hours, place, nights, streamStudents, barsTotal)
}

internal fun OfficialRecap.toStored(owner: Int, complete: Boolean) =
    StoredOfficialRecap(owner, complete, hours, place, nights, streamStudents, barsTotal)

/** `noBackup/recap-official.json`: never backed up, cleared with the session. Caller owns IO dispatch. */
class OfficialRecapStore internal constructor(private val file: AtomicTextFile) {
    constructor(directories: AppDirectories) : this(AtomicTextFile(directories.noBackup / "recap-official.json"))

    /** `null` without a file; a file that cannot be read is dropped, as it is only a copy of ITMO's answer. */
    internal fun read(): StoredOfficialRecap? = try {
        file.read()?.let { StoreJson.decodeFromString<StoredOfficialRecap>(it) }
    } catch (_: IllegalArgumentException) {
        clear()
        null
    }

    internal fun write(stored: StoredOfficialRecap) = file.write(StoreJson.encodeToString(stored))

    internal fun clear() = file.write(null)

    private companion object {
        val StoreJson = Json { ignoreUnknownKeys = true }
    }
}
