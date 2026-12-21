package dev.alllexey.itmowidgets.core.booking

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDateTime
import kotlin.time.Instant

/**
 * MyITMO's room booking writes for the campus map (docs/features/booking.md "Booking and cancelling"), implemented by
 * the booking feature, which owns the student's bookings: a write goes through it, so its list and stored answer
 * refresh after every write. The map reads [changes] to read the room's busy time again.
 *
 * Writes are never retried: MyITMO checks almost nothing and a repeated request could book twice. When the answer to
 * a booking is lost, the own bookings are read again instead ([RoomBookingWrite.Unconfirmed], [check]).
 */
interface RoomBookingGateway {
    /** The student's own bookings (made by them, not co-booked) of the stored answer; empty before any answer. */
    fun observeOwn(): Flow<List<OwnRoomBooking>>

    /** Reads `bookings/my` again. */
    suspend fun refreshOwn(): AppResult<Unit>

    /** The phone MyITMO's booking service keeps for the student in the form's `+7 (XXX) XXX-XX-XX`, null without one. */
    suspend fun contactPhone(): AppResult<String?>

    /** Books a room once; never retried. */
    suspend fun book(request: RoomBookingRequest): RoomBookingWrite

    /**
     * Whether the booking of [request] whose answer was lost exists after all: reads `bookings/my` again and answers
     * [RoomBookingWrite.Booked] when an own active booking of the same room and time is there, else
     * [RoomBookingWrite.Unconfirmed]. Sends nothing.
     */
    suspend fun check(request: RoomBookingRequest): RoomBookingWrite

    /** Cancels the own booking [bookingId]; a booking cancelled before counts as cancelled. */
    suspend fun cancel(bookingId: Long): RoomBookingWrite

    /**
     * Ticks after a write succeeded, once `bookings/my` was read again, and once more after the follow-up read about
     * a second later: MyITMO often answers the first read with the state from before the write.
     */
    val changes: Flow<Unit>
}

/**
 * One of the student's own bookings: [roomId] is the booking `room_id` (the plan's `isu:room_id`, 0 when unknown),
 * [statusId] MyITMO's status id, [title] the event name. [roomName] (a coworking, a meeting room, a seat),
 * [roomNumber], [building] (MyITMO's category, usually the building) and [address] are MyITMO's texts, empty when it
 * sends none.
 */
data class OwnRoomBooking(
    val id: Long,
    val roomId: Long,
    val start: Instant,
    val end: Instant,
    val statusId: Int,
    val title: String,
    val roomName: String = "",
    val roomNumber: String = "",
    val building: String = "",
    val address: String = "",
) {
    /** Shown as a row of its day in the schedule: anything but a rejected or a cancelled booking. */
    val inSchedule: Boolean get() = statusId != REJECTED && statusId != CANCELLED

    /** Agreed by MyITMO's staff ([AGREED], or [DONE] once it took place); any other status still waits for them. */
    val isAgreed: Boolean get() = statusId == AGREED || statusId == DONE

    /** Still takes place: an active status (anything but rejected, cancelled and done) and not over by [now]. */
    fun isUpcoming(now: Instant): Boolean = statusId !in INACTIVE_STATUSES && maxOf(start, end) > now

    /** MyITMO lets the owner cancel it: statuses 1, 2, 4, 5, 6 and before the start. */
    fun canCancel(now: Instant): Boolean = statusId in CANCELLABLE_STATUSES && start > now

    companion object {
        /** Agreed, sent, draft, needs editing, under review: the statuses in which the owner may cancel. */
        val CANCELLABLE_STATUSES: Set<Int> = setOf(1, 2, 4, 5, 6)

        /** Rejected, cancelled, done. */
        val INACTIVE_STATUSES: Set<Int> = setOf(REJECTED, CANCELLED, DONE)

        /** Sent: a new booking, until MyITMO's staff decide it. */
        const val SENT: Int = 2

        /** Agreed. */
        const val AGREED: Int = 1

        /** Rejected by MyITMO's staff. */
        const val REJECTED: Int = 3

        /** Cancelled. */
        const val CANCELLED: Int = 7

        /** Done: it took place. */
        const val DONE: Int = 8
    }
}

/**
 * A new booking as the map's form sends it: [start] and [end] in Moscow time, [phone] already in the form
 * `+7 (XXX) XXX-XX-XX`. The optional [coBookers] are ISU numbers, never names. Leave them, the phone
 * and the title out of [toString].
 */
class RoomBookingRequest(
    val roomId: Long,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val title: String,
    val participants: Int,
    val phone: String,
    coBookers: List<Long> = emptyList(),
) {
    val coBookers: List<Long> = coBookers.distinct()

    override fun equals(other: Any?): Boolean = other is RoomBookingRequest && roomId == other.roomId &&
        start == other.start && end == other.end && title == other.title && participants == other.participants &&
        phone == other.phone && coBookers == other.coBookers

    override fun hashCode(): Int = listOf(roomId, start, end, title, participants, phone, coBookers).hashCode()

    override fun toString(): String = "RoomBookingRequest(roomId=$roomId, start=$start, end=$end, details=[redacted])"
}

/** What became of a booking or a cancellation. */
sealed interface RoomBookingWrite {
    /** Booked: MyITMO's id and status of the new booking (2, sent, in every answer seen). */
    data class Booked(val bookingId: Long, val statusId: Int) : RoomBookingWrite

    data object Cancelled : RoomBookingWrite

    /** MyITMO said no; nothing changed. */
    data class Refused(val reason: RoomBookingRefusal) : RoomBookingWrite

    /**
     * The answer to a booking was lost after the request may have reached MyITMO (no connection, a timeout, a server
     * error), and `bookings/my` does not show it (yet). Not sent again: [RoomBookingGateway.check] looks again.
     */
    data object Unconfirmed : RoomBookingWrite

    /** Failed before anything changed, or a cancellation that `bookings/my` does not show; demo writes are [AppError.DemoUnavailable]. */
    data class Failed(val error: AppError) : RoomBookingWrite
}

/** Why MyITMO refused. */
sealed interface RoomBookingRefusal {
    /** The start has passed (`start_datetime is too late`). */
    data object TooLate : RoomBookingRefusal

    /** The day is beyond the booking horizon (`start_datetime is too early`). */
    data object TooEarly : RoomBookingRefusal

    /** MyITMO's own words, shown as MyITMO wrote them. */
    data class Said(val text: String) : RoomBookingRefusal
}

/** The contact phone of a booking in MyITMO's form `+7 (XXX) XXX-XX-XX`, as my.itmo.ru sends it. */
object RoomBookingPhone {
    /**
     * [phone] in the form, or null when it is not a Russian mobile number. Accepts the form itself, `+7XXXXXXXXXX` as
     * MyITMO keeps it, an `8` instead of `+7` and ten digits without the country code, with spaces, brackets and
     * hyphens anywhere (MyItmoApi's `NewRoomBooking.formatPhone`).
     */
    fun format(phone: String): String? {
        if (phone.any { !it.isDigit() && it !in PUNCTUATION }) return null
        val digits = phone.filter { it.isDigit() }
        val national = when {
            phone.trimStart().startsWith("+") -> digits.takeIf { it.length == 11 && it[0] == '7' }?.substring(1) ?: return null
            digits.length == 10 -> digits
            digits.length == 11 && (digits[0] == '7' || digits[0] == '8') -> digits.substring(1)
            else -> return null
        }
        return "+7 (${national.substring(0, 3)}) ${national.substring(3, 6)}-${national.substring(6, 8)}-${national.substring(8)}"
    }

    /** Whether [phone] is exactly in the form. */
    fun isFormatted(phone: String): Boolean = FORMATTED.matches(phone)

    private const val PUNCTUATION = "+()- "
    private val FORMATTED = Regex("""\+7 \(\d{3}\) \d{3}-\d{2}-\d{2}""")
}
