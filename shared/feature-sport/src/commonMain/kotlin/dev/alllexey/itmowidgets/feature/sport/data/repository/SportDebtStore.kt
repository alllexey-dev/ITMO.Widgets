package dev.alllexey.itmowidgets.feature.sport.data.repository

import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last debt answer of My ITMO, `noBackup/sport_debt.json`, so Сегодня's `Нужно сделать` shows a debt offline and
 * without a request. Blocking: the caller runs it on the IO dispatcher. A corrupt file reads as none.
 */
class SportDebtStore internal constructor(private val file: AtomicTextFile) {

    constructor(directories: AppDirectories) : this(AtomicTextFile(directories.noBackup / FILE_NAME))

    fun read(): SportDebt? = try {
        file.read()?.let { JSON.decodeFromString<StoredSportDebt>(it).toModel() }
    } catch (_: Exception) {
        null
    }

    /** Keeps [debt]; null removes the file. */
    fun write(debt: SportDebt?) {
        file.write(debt?.let { JSON.encodeToString(StoredSportDebt.serializer(), StoredSportDebt.of(it)) })
    }

    @Serializable
    private data class StoredSportDebt(
        val hasDebt: Boolean,
        val neededScore: Double? = null,
        val specialAttempts: Int? = null,
    ) {
        fun toModel() = SportDebt(hasDebt, neededScore, specialAttempts)

        companion object {
            fun of(debt: SportDebt) = StoredSportDebt(debt.hasDebt, debt.neededScore, debt.specialAttempts)
        }
    }

    internal companion object {
        const val FILE_NAME = "sport_debt.json"
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
