package dev.alllexey.itmowidgets.core.booking

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlin.time.Instant

class RoomBookingGatewayContractTest {

    @Test
    fun thePhoneIsWrittenInTheFormMyItmoWants() {
        listOf("+79123456789", "89123456789", "9123456789", "+7 (912) 345-67-89", " 8 (912) 345 67 89 ").forEach {
            assertEquals("+7 (912) 345-67-89", RoomBookingPhone.format(it), it)
        }
        listOf("", "+19123456789", "+7912345678", "912-345-67-8", "+7 912 345 67 89 ext", "79123456789x").forEach {
            assertNull(RoomBookingPhone.format(it), it)
        }
        assertTrue(RoomBookingPhone.isFormatted("+7 (912) 345-67-89"))
        assertFalse(RoomBookingPhone.isFormatted("+79123456789"))
    }

    @Test
    fun aRequestKeepsThePhoneAndTheNameOutOfLogs() {
        val request = RoomBookingRequest(
            roomId = 262,
            start = LocalDateTime(2026, 12, 16, 12, 0),
            end = LocalDateTime(2026, 12, 16, 14, 0),
            title = "Секретный семинар",
            participants = 4,
            phone = "+7 (912) 345-67-89",
        )

        val text = request.toString()
        assertFalse("912" in text)
        assertFalse("Секретный" in text)
        assertTrue("262" in text)
        assertEquals(request, request.copyOf())
    }

    @Test
    fun coBookersAreAnIndependentSnapshotAndNeverAppearInText() {
        val ids = mutableListOf(100003L, 100005L, 100003L)
        val request = RoomBookingRequest(
            262, LocalDateTime(2026, 12, 16, 12, 0), LocalDateTime(2026, 12, 16, 14, 0),
            "Meeting", 4, "+7 (912) 345-67-89", ids,
        )
        ids.clear()
        assertEquals(listOf(100003L, 100005L), request.coBookers)
        assertEquals(request, request.copyOf())
        assertEquals(request.hashCode(), request.copyOf().hashCode())
        assertNotEquals(request, request.copyOf(emptyList()))
        assertFalse("100003" in request.toString() || "100005" in request.toString())
    }

    @Test
    fun onlyAnOwnBookingBeforeItsStartInAnOpenStatusCanBeCancelled() {
        val now = Instant.parse("2026-12-15T09:00:00Z")
        fun booking(status: Int, start: String = "2026-12-15T10:00:00Z") =
            OwnRoomBooking(1, 262, Instant.parse(start), Instant.parse("2026-12-15T11:00:00Z"), status, "Семинар")

        listOf(1, 2, 4, 5, 6).forEach { assertTrue(booking(it).canCancel(now), "status $it") }
        listOf(3, 7, 8).forEach { assertFalse(booking(it).canCancel(now), "status $it") }
        assertFalse(booking(1, start = "2026-12-15T09:00:00Z").canCancel(now))
        assertTrue(booking(1, start = "2026-12-15T08:30:00Z").isUpcoming(now))
        assertFalse(booking(7).isUpcoming(now))
    }

    private fun RoomBookingRequest.copyOf(ids: List<Long> = coBookers) =
        RoomBookingRequest(roomId, start, end, title, participants, phone, ids)
}
