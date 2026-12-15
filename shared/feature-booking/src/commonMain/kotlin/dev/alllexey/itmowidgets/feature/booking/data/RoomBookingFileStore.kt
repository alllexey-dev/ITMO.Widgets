package dev.alllexey.itmowidgets.feature.booking.data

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
 * The last successful answer of `bookings/my`: [bookings] every booking the student made or co-books, [fetchedAt] the
 * wall-clock time it came, [owner] the ISU of the account it belongs to.
 */
@Serializable
internal data class StoredRoomBookings(
    val format: Int = FORMAT,
    val owner: Int? = null,
    val fetchedAt: Long,
    val bookings: List<StoredRoomBooking> = emptyList(),
)

/**
 * One booking as the device keeps it: times in epoch milliseconds, my.itmo's status id and name, names already short
 * (`Фамилия И. О.`); [organizer] null for the student's own booking.
 */
@Serializable
internal data class StoredRoomBooking(
    val id: Long,
    val roomId: Long = 0,
    val roomName: String = "",
    val roomNumber: String = "",
    val building: String = "",
    val address: String = "",
    val start: Long,
    val end: Long,
    val statusId: Int,
    val statusName: String = "",
    val eventName: String = "",
    val participants: Int = 0,
    val organizer: String? = null,
    val coBookers: List<String> = emptyList(),
)

/** `noBackup/booking/bookings.json`: never backed up, cleared with the session. Caller owns IO dispatch. */
class RoomBookingFileStore internal constructor(private val directory: Path, private val fileSystem: FileSystem) {
    constructor(directories: AppDirectories) : this(directories.noBackup / "booking", BookingFileSystem)

    private val file = AtomicTextFile(directory / "bookings.json", fileSystem)

    /** `null` without a file; throws on a corrupt file or another format. */
    internal fun read(): StoredRoomBookings? {
        val text = file.read() ?: return null
        val stored = StoreJson.decodeFromString<StoredRoomBookings>(text)
        check(stored.format == FORMAT) { "Unknown room bookings format ${stored.format}" }
        return stored
    }

    internal fun write(stored: StoredRoomBookings) = file.write(StoreJson.encodeToString(stored))

    fun clear() = fileSystem.deleteRecursively(directory)
}

@OptIn(ExperimentalSerializationApi::class)
private val StoreJson = Json {
    explicitNulls = false
    ignoreUnknownKeys = true
    encodeDefaults = true
}
