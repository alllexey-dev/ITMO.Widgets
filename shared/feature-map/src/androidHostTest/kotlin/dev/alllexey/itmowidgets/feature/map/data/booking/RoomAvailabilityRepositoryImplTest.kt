package dev.alllexey.itmowidgets.feature.map.data.booking

import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.MyItmoConfiguration
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The booking service over the real MyItmoApi client on a `MockEngine`, with synthetic answers: two groups (4, the
 * coworkings the form books, and 6, with `can_book_unconfirmed`), three categories, and an occupancy whose owners are
 * made up. Every name and number in it is fictional except the two group ids.
 */
class RoomAvailabilityRepositoryImplTest {

    @Test
    fun roomsJoinByTheirIsuIdWithTheNarrowerHorizon() = test { harness ->
        val result = harness.repository().bookable(listOf(room(1, isu = 501), room(2, isu = 777), room(3, isu = null), room(4, isu = 601)))

        val rooms = assertIs<AppResult.Success<Map<Long, BookableRoom>>>(result).value
        // 501: category 7 days, room 14 -> 7. 601: category without a bound, the room's 3 days after 1 day.
        // 501 is in group 4; 601 in group 6, which takes competing requests. Both are offered: the form books every
        // group. A zero capacity is no bound.
        assertEquals(
            mapOf(
                501L to BookableRoom(501, 9201, minDays = 0, maxDays = 7, competingRequests = false, maxCapacity = 6),
                601L to BookableRoom(601, 9203, minDays = 1, maxDays = 3, competingRequests = true, minCapacity = 10, maxCapacity = 120),
            ),
            rooms,
        )
    }

    @Test
    fun theFormFindsItsRoomInTheCatalog() = test { harness ->
        val repository = harness.repository()

        assertEquals(9201, assertIs<AppResult.Success<BookableRoom?>>(repository.room(501)).value?.categoryId)
        assertNull(assertIs<AppResult.Success<BookableRoom?>>(repository.room(999)).value)
        // One catalog read serves both.
        assertEquals(1, harness.requests.count { it.url.encodedPath == GROUPS })
    }

    @Test
    fun theCatalogIsReadOncePerProcess() = test { harness ->
        val repository = harness.repository()
        repository.bookable(listOf(room(1, isu = 501)))
        val first = harness.requests.size
        repository.bookable(listOf(room(4, isu = 601)))

        assertEquals(first, harness.requests.size)
    }

    @Test
    fun anOccasional500OfRoomsInCategoryIsRetried() = test { harness ->
        harness.failures[ROOMS_IN_CATEGORY + "?categoryId=9201"] = 2

        val rooms = assertIs<AppResult.Success<Map<Long, BookableRoom>>>(harness.repository().bookable(listOf(room(1, isu = 501)))).value

        assertEquals(setOf(501L), rooms.keys)
        assertEquals(3, harness.requests.count { it.url.encodedPath == ROOMS_IN_CATEGORY && it.url.parameters["categoryId"] == "9201" })
    }

    @Test
    fun aCategoryThatKeepsFailingIsLeftOutAndAskedAgainNextTime() = test { harness ->
        harness.failures[ROOMS_IN_CATEGORY + "?categoryId=9203"] = READ_ATTEMPTS
        val repository = harness.repository()

        val first = assertIs<AppResult.Success<Map<Long, BookableRoom>>>(repository.bookable(listOf(room(1, isu = 501), room(4, isu = 601)))).value
        assertEquals(setOf(501L), first.keys)

        val second = assertIs<AppResult.Success<Map<Long, BookableRoom>>>(repository.bookable(listOf(room(4, isu = 601)))).value
        assertEquals(setOf(601L), second.keys)
        // Only the failed category is asked again.
        assertEquals(1, harness.requests.count { it.url.encodedPath == GROUPS })
        assertEquals(1, harness.requests.count { it.url.encodedPath == ROOMS_IN_CATEGORY && it.url.parameters["categoryId"] == "9201" })
    }

    @Test
    fun noGroupsIsAFailure() = test { harness ->
        harness.failures[GROUPS] = READ_ATTEMPTS

        assertIs<AppResult.Failure>(harness.repository().bookable(listOf(room(1, isu = 501))))
        assertEquals(READ_ATTEMPTS, harness.requests.size)
    }

    @Test
    fun theOccupancyKeepsOnlyTheTimesOfTheRoom() = test { harness ->
        val result = harness.repository().busy(BookableRoom(501, 9201, maxDays = 7), DATE)

        val busy = assertIs<AppResult.Success<List<BusyInterval>>>(result).value
        assertEquals(
            listOf(
                BusyInterval(Instant.parse("2026-12-16T07:00:00Z"), Instant.parse("2026-12-16T08:30:00Z")),
                BusyInterval(Instant.parse("2026-12-16T13:00:00Z"), Instant.parse("2026-12-16T14:00:00Z")),
            ),
            busy,
        )
        // Nothing of the owners or the events is in what the app keeps.
        val kept = busy.toString()
        listOf("Фамилия", "Имя", "100001", "Мероприятие", "9001").forEach { assertFalse(it in kept, it) }
        val request = harness.requests.single { it.url.encodedPath == ROOM_BOOKINGS }
        assertEquals("9201", request.url.parameters["categoryId"])
        assertEquals("2026-12-16", request.url.parameters["date"])
        assertEquals(listOf("1", "2", "5", "6", "8"), request.url.parameters.getAll("status"))
    }

    @Test
    fun inARoomTakingCompetingRequestsOnlyAgreedAndOwnBookingsTakeTheTime() = test { harness ->
        harness.gateway.own.value = listOf(
            OwnRoomBooking(9006, 601, Instant.parse("2026-12-16T15:00:00Z"), Instant.parse("2026-12-16T16:00:00Z"), OwnRoomBooking.SENT, "Своя"),
        )
        val room = BookableRoom(601, 9203, competingRequests = true)

        val busy = assertIs<AppResult.Success<List<BusyInterval>>>(harness.repository().busy(room, DATE)).value

        // 9004, someone else's sent booking, leaves the time open; 9005 is agreed, 9006 the student's own.
        assertEquals(
            listOf(
                BusyInterval(Instant.parse("2026-12-16T11:00:00Z"), Instant.parse("2026-12-16T12:00:00Z")),
                BusyInterval(Instant.parse("2026-12-16T15:00:00Z"), Instant.parse("2026-12-16T16:00:00Z")),
            ),
            busy,
        )
        // Elsewhere the same occupancy takes the time in every busy status.
        val elsewhere = assertIs<AppResult.Success<List<BusyInterval>>>(harness.repository().busy(room.copy(competingRequests = false), DATE)).value
        assertEquals(3, elsewhere.size)
    }

    @Test
    fun theOccupancyIsReadAnewEveryTime() = test { harness ->
        val repository = harness.repository()
        repository.busy(BookableRoom(501, 9201), DATE)
        repository.busy(BookableRoom(501, 9201), DATE)

        assertEquals(2, harness.requests.count { it.url.encodedPath == ROOM_BOOKINGS })
    }

    @Test
    fun aRoomMissingFromTheOccupancyIsNotTakenForFree() = test { harness ->
        assertEquals(AppResult.Failure(AppError.NotFound), harness.repository().busy(BookableRoom(999, 9201), DATE))
    }

    @Test
    fun theDemoAsksNothingAndOffersItsCoworkingsHallsAndSomeClassrooms() = test { harness ->
        harness.demo.active.value = true
        val repository = harness.repository()
        val plan = listOf(
            room(1, isu = 4242, kind = "coworking"),
            room(2, isu = 4300, kind = "conferenceroom"),
            room(3, isu = 501),
            room(4, isu = 502),
            room(5, isu = 600, kind = "office"),
        )

        val rooms = assertIs<AppResult.Success<Map<Long, BookableRoom>>>(repository.bookable(plan)).value
        val busy = assertIs<AppResult.Success<List<BusyInterval>>>(repository.busy(rooms.getValue(4242), DATE)).value

        // Every third classroom by ISU id: 501, not 502; never an office.
        assertEquals(setOf(4242L, 4300L, 501L), rooms.keys)
        assertTrue(busy.all { it.end > it.start })
        assertEquals(busy, assertIs<AppResult.Success<List<BusyInterval>>>(repository.busy(rooms.getValue(4242), DATE)).value)
        assertEquals(BookableRoom(4242, 9001, maxDays = 7, minCapacity = 1, maxCapacity = 20), rooms.getValue(4242))
        assertEquals(BookableRoom(4300, 9002, maxDays = 7, minCapacity = 10, maxCapacity = 120), rooms.getValue(4300))
        assertEquals(BookableRoom(501, 9003, maxDays = 3, minCapacity = 5, maxCapacity = 60), rooms.getValue(501))
        for (id in rooms.keys) {
            assertEquals(rooms.getValue(id), assertIs<AppResult.Success<BookableRoom?>>(repository.room(id)).value)
        }
        assertEquals(emptyList<HttpRequestData>(), harness.requests)
    }

    @Test
    fun aSessionChangeForgetsTheCatalog() = test { harness ->
        val repository = harness.repository()
        repository.bookable(listOf(room(1, isu = 501)))
        repository.clearSessionData()
        repository.bookable(listOf(room(1, isu = 501)))

        assertEquals(2, harness.requests.count { it.url.encodedPath == GROUPS })
    }

    private fun test(block: suspend TestScope.(Harness) -> Unit) {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) { block(Harness(dispatcher)) }
    }

    private fun room(id: Long, isu: Long?, kind: String = "education") =
        MapRoom("$id", 13, 0, "room", kind, null, "$id", isu, 30.0, 59.0)

    private class Harness(private val dispatcher: CoroutineDispatcher) {
        val clock = FakeClock(Instant.parse("2026-12-15T09:10:00Z"))
        val requests = mutableListOf<HttpRequestData>()
        val demo = FakeDemoMode()
        val gateway = FakeRoomBookingGateway()

        /** How many more times a path (with its query, if given so) answers HTTP 500 before it succeeds. */
        val failures = mutableMapOf<String, Int>()

        private val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = this@Harness.dispatcher
                addHandler { request ->
                    requests += request
                    val path = request.url.encodedPath
                    val key = listOf(path + "?" + request.url.encodedQuery, path).firstOrNull { (failures[it] ?: 0) > 0 }
                    if (key != null) {
                        failures[key] = failures.getValue(key) - 1
                        return@addHandler respondJson(SERVER_ERROR, HttpStatusCode.InternalServerError)
                    }
                    respondJson(
                        when (path) {
                            GROUPS -> GROUPS_JSON
                            CATEGORIES -> CATEGORIES_JSON.getValue(request.url.parameters["groupId"]!!)
                            ROOMS_IN_CATEGORY -> ROOMS_JSON.getValue(request.url.parameters["categoryId"]!!)
                            ROOM_BOOKINGS -> OCCUPANCY_JSON
                            else -> throw AssertionError("Unexpected request $path")
                        },
                    )
                }
            },
        )

        private val client = MyItmoClient(
            MyItmoConfiguration.DEFAULT,
            storage = object : TokenStorage {
                private var tokens: TokenSet? = TokenSet("access", clock.now() + 365.days, "refresh", clock.now() + 365.days, "header.payload.signature")

                override suspend fun read(): TokenSet? = tokens

                override suspend fun write(tokens: TokenSet?) {
                    this.tokens = tokens
                }
            },
            engine = engine,
            clock = clock,
        )

        private val time = object : AcademicTimeProvider {
            override val timeZone: TimeZone = TimeZone.of("Europe/Moscow")

            override fun today(): LocalDate = now().toLocalDateTime(timeZone).date

            override fun now(): Instant = clock.now()
        }

        fun repository() = RoomAvailabilityRepositoryImpl(client, demo, time, AppDispatchers(dispatcher, dispatcher, dispatcher), gateway)
    }

    private companion object {
        val DATE = LocalDate(2026, 12, 16)
        const val GROUPS = "/api/booking/dictionary/rooms/groups"
        const val CATEGORIES = "/api/booking/dictionary/rooms/categories"
        const val ROOMS_IN_CATEGORY = "/api/booking/rooms/roomsInCategory"
        const val ROOM_BOOKINGS = "/api/booking/rooms/roomBookings"

        const val SERVER_ERROR = """{"error_code":"internal_server_error","error_message":"ошибка сервера","result":null}"""

        val GROUPS_JSON = """
            {"error_code":null,"error_message":null,"result":[
              {"group_id":4,"group_name":"Синтетические коворкинги","can_book_unconfirmed":false},
              {"group_id":6,"group_name":"Синтетические аудитории","can_book_unconfirmed":true}
            ]}
        """.trimIndent()

        val CATEGORIES_JSON = mapOf(
            "4" to """{"error_code":null,"error_message":null,"result":[{"category_id":9201,"category_name":"Синтетический корпус","min_days":0,"max_days":7}]}""",
            "6" to """{"error_code":null,"error_message":null,"result":[
                {"category_id":9202,"category_name":"Синтетический зал","min_days":0,"max_days":30},
                {"category_id":9203,"category_name":"Синтетические аудитории","min_days":null,"max_days":null}]}""",
        )

        val ROOMS_JSON = mapOf(
            "9201" to """{"error_code":null,"error_message":null,"result":[
                {"room_id":501,"room_name":"Синтетический коворкинг","room_number":"1","min_booking_days":0,"max_booking_days":14,"min_cap":0,"max_cap":6}]}""",
            "9202" to """{"error_code":null,"error_message":null,"result":[]}""",
            "9203" to """{"error_code":null,"error_message":null,"result":[
                {"room_id":601,"room_name":"Синтетическая аудитория","room_number":"2","min_booking_days":1,"max_booking_days":3,"min_cap":10,"max_cap":120},
                {"room_id":501,"room_name":"Тот же коворкинг ещё раз","room_number":"1","min_booking_days":5,"max_booking_days":6}]}""",
        )

        // Two bookings of 501, three of 601 (9006 is the student's own) and one of another room; the owners and events are
        // made up.
        val OCCUPANCY_JSON = """
            {"error_code":null,"error_message":null,"result":[
              {"room_id":501,"room_name":"Синтетический коворкинг","room_number":"1","address":"","bookings":[
                {"booking_id":9001,"booking_name":"Мероприятие","start_datetime":"2026-12-16T10:00:00+03:00","end_datetime":"2026-12-16T11:30:00+03:00",
                 "owner_isu":100001,"owner_fio":"Фамилия Имя","status":{"status_id":2,"status_name":"Отправлена"}},
                {"booking_id":9002,"booking_name":"Мероприятие","start_datetime":"2026-12-16T16:00:00+03:00","end_datetime":"2026-12-16T17:00:00+03:00",
                 "owner_isu":100001,"owner_fio":"Фамилия Имя","status":{"status_id":1,"status_name":"Согласована"}}]},
              {"room_id":601,"room_name":"Синтетическая аудитория","room_number":"2","address":"","bookings":[
                {"booking_id":9004,"booking_name":"Мероприятие","start_datetime":"2026-12-16T10:00:00+03:00","end_datetime":"2026-12-16T11:30:00+03:00",
                 "owner_isu":100001,"owner_fio":"Фамилия Имя","status":{"status_id":2,"status_name":"Отправлена"}},
                {"booking_id":9005,"booking_name":"Мероприятие","start_datetime":"2026-12-16T14:00:00+03:00","end_datetime":"2026-12-16T15:00:00+03:00",
                 "owner_isu":100002,"owner_fio":"Фамилия Имя","status":{"status_id":1,"status_name":"Согласована"}},
                {"booking_id":9006,"booking_name":"Мероприятие","start_datetime":"2026-12-16T18:00:00+03:00","end_datetime":"2026-12-16T19:00:00+03:00",
                 "owner_isu":100003,"owner_fio":"Фамилия Имя","status":{"status_id":2,"status_name":"Отправлена"}}]},
              {"room_id":502,"room_name":"Другая","room_number":"3","address":"","bookings":[
                {"booking_id":9003,"booking_name":"Мероприятие","start_datetime":"2026-12-16T09:00:00+03:00","end_datetime":"2026-12-16T10:00:00+03:00",
                 "owner_isu":100002,"owner_fio":"Фамилия Имя","status":{"status_id":2,"status_name":"Отправлена"}}]}
            ]}
        """.trimIndent()
    }
}
