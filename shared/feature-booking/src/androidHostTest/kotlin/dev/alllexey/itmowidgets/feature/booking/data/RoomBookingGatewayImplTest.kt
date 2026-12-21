package dev.alllexey.itmowidgets.feature.booking.data

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingRequest
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.booking.BookingHarness
import dev.alllexey.itmowidgets.feature.booking.BookingHarness.Answer
import dev.alllexey.itmowidgets.feature.booking.data.demo.DemoRoomBookings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import dev.alllexey.itmowidgets.testkit.bodyText
import io.ktor.http.HttpMethod
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * The booking writes over MyItmoApi on a `MockEngine` (nothing reaches my.itmo.ru). Now is Tuesday 15 December 2026,
 * 12:00 in Moscow; `bookings/my` holds the student's booking 9702 of room 9301 on 18 December, 12:00-14:00, agreed.
 */
class RoomBookingGatewayImplTest {

    private val main = TestMainDispatcher()
    private val harness = BookingHarness(main.dispatcher)

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun request(day: Int = 18, from: Int = 12, to: Int = 14, room: Long = 9301, coBookers: List<Long> = emptyList()) = RoomBookingRequest(
        roomId = room,
        start = LocalDateTime(2026, 12, day, from, 0),
        end = LocalDateTime(2026, 12, day, to, 0),
        title = "Семинар",
        participants = 4,
        phone = "+7 (912) 345-67-89",
        coBookers = coBookers,
    )

    private fun TestScope.gateway() = harness.gateway(harness.repository(), backgroundScope)

    private fun posts() = harness.requests.count { it.method == HttpMethod.Post }

    private fun reads() = harness.paths().count { it == BookingHarness.MY_BOOKINGS }

    @Test
    fun aCreatedBookingIsReadAgainAtOnceAndASecondLater() = runTest(main.dispatcher) {
        val gateway = gateway()
        var ticks = 0
        backgroundScope.launch { gateway.changes.collect { ticks++ } }
        runCurrent()

        val write = gateway.book(request(day = 17))

        assertEquals(RoomBookingWrite.Booked(9702, OwnRoomBooking.SENT), write)
        val post = harness.requests.single { it.method == HttpMethod.Post }
        val body = post.bodyText()
        assertTrue("\"co_bookers\":[]" in body)
        listOf("\"room_id\":9301", "\"start_datetime\":\"2026-12-17 12:00\"", "\"end_datetime\":\"2026-12-17 14:00\"",
            "\"participants\":4", "\"contact_phone\":\"+7 (912) 345-67-89\"").forEach { assertTrue(it in body, it) }
        runCurrent()
        assertEquals(1, reads())
        assertEquals(1, ticks)
        // The schedule widgets show the own bookings as rows: each read asks them for a new snapshot.
        assertEquals(1, harness.widgetRefreshes)

        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(2, reads())
        assertEquals(2, ticks)
        assertEquals(2, harness.widgetRefreshes)
        assertEquals(1, posts())
    }

    @Test
    fun sendsOnlyTheSelectedIsuNumbersOnceAndKeepsTheParticipantCount() = runTest(main.dispatcher) {
        val write = gateway().book(request(coBookers = listOf(100003L, 100004L, 100003L)))
        assertTrue(write is RoomBookingWrite.Booked)
        val body = harness.requests.single { it.method == HttpMethod.Post }.bodyText()
        val booking = Json.parseToJsonElement(body).jsonArray.single().jsonObject
        assertEquals(
            setOf(
                "name", "additional_info", "participants", "contact_phone", "event_id", "co_bookers",
                "start_datetime", "end_datetime", "room_id", "equipment", "tech_support",
            ),
            booking.keys,
        )
        assertEquals(Json.parseToJsonElement("[100003,100004]"), booking["co_bookers"])
        assertEquals(Json.parseToJsonElement("4"), booking["participants"])
    }

    @Test
    fun cannotAddTheOwnerOrSubmitUnknownCoBookers() = runTest(main.dispatcher) {
        val gateway = gateway()
        for (invalid in listOf(BookingHarness.OWNER.toLong(), 0L, -1L)) {
            assertTrue(gateway.book(request(coBookers = listOf(invalid))) is RoomBookingWrite.Failed)
        }
        harness.isu = null
        assertTrue(gateway.book(request(coBookers = listOf(100003L))) is RoomBookingWrite.Failed)
        assertTrue(harness.requests.isEmpty())
    }

    @Test
    fun theStartDateRefusalsAreMyItmosAndChangeNothing() = runTest(main.dispatcher) {
        val gateway = gateway()

        harness.createAnswer = Answer("create-too-late.json", 500)
        assertEquals(RoomBookingWrite.Refused(RoomBookingRefusal.TooLate), gateway.book(request()))
        harness.createAnswer = Answer("create-too-early.json", 500)
        assertEquals(RoomBookingWrite.Refused(RoomBookingRefusal.TooEarly), gateway.book(request()))
        assertEquals(0, reads())
    }

    @Test
    fun myItmosOwnWordsAreShownAsItWroteThem() = runTest(main.dispatcher) {
        harness.createAnswer = Answer("error.json", 400)

        assertEquals(RoomBookingWrite.Refused(RoomBookingRefusal.Said("Synthetic failure")), gateway().book(request()))
        assertEquals(1, posts())
    }

    @Test
    fun aClientErrorWithoutWordsIsAFailureThatChangedNothing() = runTest(main.dispatcher) {
        harness.createAnswer = Answer("create-server-error.json", 400)

        val write = gateway().book(request())

        assertTrue(write is RoomBookingWrite.Failed, "$write")
        assertEquals(0, reads())
    }

    @Test
    fun aLostAnswerIsLookedForInTheOwnBookingsAndNeverSentAgain() = runTest(main.dispatcher) {
        harness.createAnswer = Answer.LOST
        val gateway = gateway()

        // 9702 is the student's agreed booking of this room and time: the lost answer did create it.
        assertEquals(RoomBookingWrite.Booked(9702, OwnRoomBooking.AGREED), gateway.book(request()))
        // Another time is not there: whether it was made is unknown.
        assertEquals(RoomBookingWrite.Unconfirmed, gateway.book(request(day = 19)))
        assertEquals(2, posts())
        // Checking again reads `bookings/my` and sends nothing.
        assertEquals(RoomBookingWrite.Unconfirmed, gateway.check(request(day = 19)))
        assertEquals(2, posts())
    }

    @Test
    fun aServerErrorMayHaveBeenWrittenSoTheOwnBookingsAreRead() = runTest(main.dispatcher) {
        harness.createAnswer = Answer("create-server-error.json", 500)

        assertEquals(RoomBookingWrite.Unconfirmed, gateway().book(request(day = 19)))
        assertEquals(1, posts())
        assertEquals(1, reads())
    }

    @Test
    fun aBookingOfSomeoneElseOrAnotherRoomIsNotTakenForTheLostOne() = runTest(main.dispatcher) {
        harness.createAnswer = Answer.LOST
        val gateway = gateway()

        // 9704 (16 December, 16:00-18:00) is someone else's.
        assertEquals(RoomBookingWrite.Unconfirmed, gateway.book(request(day = 16, from = 16, to = 18)))
        assertEquals(RoomBookingWrite.Unconfirmed, gateway.book(request(room = 9999)))
    }

    @Test
    fun aCancellationReadsTheBookingsAgain() = runTest(main.dispatcher) {
        val gateway = gateway()

        assertEquals(RoomBookingWrite.Cancelled, gateway.cancel(9702))
        assertEquals("/api/booking/bookings/9702", harness.requests.first().url.encodedPath)
        assertEquals(1, reads())

        harness.cancelAnswer = Answer("cancel-already.json", 400)
        assertEquals(RoomBookingWrite.Cancelled, gateway.cancel(9702))
    }

    @Test
    fun aLostCancellationCountsOnlyWhenTheBookingsSaySo() = runTest(main.dispatcher) {
        harness.cancelAnswer = Answer.LOST
        val gateway = gateway()

        // 9703 is cancelled in `bookings/my`; 9702 is still agreed.
        assertEquals(RoomBookingWrite.Cancelled, gateway.cancel(9703))
        assertEquals(RoomBookingWrite.Failed(AppError.Network), gateway.cancel(9702))
        assertEquals(2, harness.requests.count { it.method == HttpMethod.Delete })
    }

    @Test
    fun thePhoneComesFromMyItmoInTheForm() = runTest(main.dispatcher) {
        assertEquals(AppResult.Success("+7 (900) 000-00-00"), gateway().contactPhone())
    }

    @Test
    fun theOwnBookingsAreTheStudentsOnlyWithTheirRoom() = runTest(main.dispatcher) {
        val gateway = gateway()
        gateway.refreshOwn()

        val own = gateway.observeOwn().first()

        assertFalse(own.any { it.id == 9704L })
        val booking = own.first { it.id == 9702L }
        assertEquals(
            OwnRoomBooking(
                9702, 9301, booking.start, booking.end, 1, "Синтетическая бронь",
                roomName = "Синтетическая переговорная", roomNumber = "0001", building = "Синтетический корпус",
                address = "Тестовая ул., 1",
            ),
            booking,
        )
        // Nobody's name or phone is in them.
        assertFalse("Тестов Тест" in own.toString() || "Тестова Тестина" in own.toString() || "900" in own.toString())
    }

    @Test
    fun theDemoWritesNothingAndSaysSo() = runTest(main.dispatcher) {
        harness.demoMode.active.value = true
        val gateway = gateway()

        assertEquals(RoomBookingWrite.Failed(AppError.DemoUnavailable), gateway.book(request()))
        assertEquals(RoomBookingWrite.Failed(AppError.DemoUnavailable), gateway.check(request()))
        assertEquals(RoomBookingWrite.Failed(AppError.DemoUnavailable), gateway.cancel(9702))
        assertEquals(AppResult.Success(DemoRoomBookings.PHONE), gateway.contactPhone())
        advanceUntilIdle()
        assertEquals(emptyList(), harness.requests)
    }

    @Test
    fun theSentRequestKeepsThePhoneOutOfItsText() {
        val booking = request().toNewRoomBooking()

        assertFalse("912" in booking.toString())
        assertEquals("+7 (912) 345-67-89", booking.contactPhone)
        assertEquals(9301, booking.roomId)
    }
}
