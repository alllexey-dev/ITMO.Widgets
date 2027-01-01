package dev.alllexey.itmowidgets.feature.sport.data.golden

import dev.alllexey.itmoapi.myitmo.sport.SportSignResult
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.sport.PendingSportBooking.QueueKind
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.feature.sport.data.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.sport.data.golden.SportGolden.assertGolden
import dev.alllexey.itmowidgets.feature.sport.data.golden.SportGoldenHarness.Companion.NETWORK
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportLesson
import dev.alllexey.itmowidgets.feature.sport.presentation.common.SportBookingAction
import dev.alllexey.itmowidgets.feature.sport.presentation.common.bookingConditions
import java.io.File
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * MyITMO sport fixtures (vendored from MyItmoApi into `myitmo/sport/`) and Backend sport and FCM fixtures (read by
 * path from `:shared:backend-client`'s contract) through the real repositories and push handler to the golden domain
 * values of [SportGolden].
 */
class SportGoldenTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatchers = mainDispatcherRule.appDispatchers
    private val time = FixedAcademicTime(LocalDateTime(2026, 10, 5, 9, 0))

    private fun harness(friends: List<UserSummary> = emptyList()) =
        SportGoldenHarness(dispatchers, time, WALL_CLOCK, friends)

    @Test
    fun `MyITMO catalog, filters and time slots`() = runTest {
        val harness = harness().apply {
            myItmo["GET /api/sport/sign/schedule"] = myItmoFixture("schedule.json")
            myItmo["GET /api/sport/sign/schedule/filters"] = myItmoFixture("filters.json")
            myItmo["GET /api/sport/time_slots"] = myItmoFixture("time-slots.json")
        }

        harness.schedule.refreshSportSchedule()
        harness.schedule.refreshSportFilters()
        harness.schedule.refreshSportTimeSlots()

        assertGolden(
            "myitmo-catalog",
            "catalog" to harness.schedule.observeSportCatalog().first(),
            "filters" to harness.schedule.observeSportFilters().first(),
            "time slots" to harness.schedule.observeSportTimeSlots().first(),
            "requests" to harness.requests
        )
    }

    @Test
    fun `restricted lessons stay hidden except for my actual booking and active queue without new sign-up offers`() = runTest {
        val harness = harness().apply {
            myItmo["GET /api/sport/sign/schedule"] = myItmoFixture("schedule.json")
                .replace("\"lesson_level\": 1", "\"lesson_level\": 3")
                .replace("{\"can_sign_in\": false, \"unavailable_reasons\": [\"synthetic_reason\"]}", "{\"can_sign_in\": true, \"unavailable_reasons\": []}")
                .replace("500001", "9001")
            backend["GET /api/sport/free-sign/entry/my"] = contractFixture("http/sport-free-sign/mySportFreeSignEntries.json")
            backend["GET /api/sport/auto-sign/entry/my"] = """{"success":true,"data":[],"error":null}"""
        }
        harness.schedule.refreshSportSchedule()
        harness.data.refreshSportQueueEntries()
        harness.data.refreshSportQueues()
        harness.data.refreshFriendsBookings()

        val lessons = harness.schedule.observeSportSchedule().first().valueOrNull().orEmpty()
        assertEquals(listOf(9001L, STANDARDS_LESSON), lessons.map { it.lessonId })
        // A later closed entry in the history of the same lesson must not replace the live queue.
        assertEquals(11L, lessons.first().signEntry?.id)
        assertEquals(SportBookingAction.CANCEL_AUTO, lessons.first().bookingConditions().evaluate(time.now()).action)
        assertEquals(SportBookingAction.CANCEL, lessons.last().bookingConditions().evaluate(time.now()).action)
        assertEquals(0, harness.schedule.observeSportCatalog().first().valueOrNull()?.size)

        harness.backend["GET /api/sport/free-sign/entry/my"] = """{"success":true,"data":[],"error":null}"""
        harness.data.refreshSportQueueEntries()
        assertEquals(listOf(STANDARDS_LESSON), harness.schedule.observeSportSchedule().first().valueOrNull()?.map { it.lessonId })
    }

    @Test
    fun `a bound auto queue stays on the real lesson after its prototype left the catalog`() = runTest {
        val harness = harness().apply {
            myItmo["GET /api/sport/sign/schedule"] = myItmoFixture("schedule.json").replace("500001", "9001")
            backend["GET /api/sport/free-sign/entry/my"] = """{"success":true,"data":[],"error":null}"""
            backend["GET /api/sport/auto-sign/entry/my"] = contractFixture("http/sport-auto-sign/mySportAutoSignEntries.json")
        }
        harness.schedule.refreshSportSchedule()
        harness.data.refreshSportQueueEntries()
        harness.data.refreshSportQueues()
        harness.data.refreshFriendsBookings()

        val lessons = harness.schedule.observeSportSchedule().first().valueOrNull().orEmpty()
        assertEquals(22L, lessons.single { it.isLessonReal && it.lessonId == 9001L }.signEntry?.id)
        assertTrue(lessons.none { !it.isLessonReal })
    }

    @Test
    fun `only the lessons of the forecast are predicted`() = runTest {
        val harness = harness().apply { myItmo["GET /api/sport/sign/schedule"] = myItmoFixture("schedule.json") }
        suspend fun lessons(): List<SportLesson> {
            // The merged schedule waits for the queues and the friends; without Backend fixtures each one fails and is empty.
            harness.data.refreshSportQueueEntries()
            harness.data.refreshSportQueues()
            harness.data.refreshFriendsBookings()
            return harness.schedule.observeSportSchedule().first().valueOrNull().orEmpty()
        }
        harness.schedule.refreshSportSchedule()

        // A Backend without a forecast: the published lessons only.
        assertEquals(setOf(TIMETABLE_LESSON, STANDARDS_LESSON), lessons().map { it.lessonId }.toSet())
        assertTrue(lessons().all { it.isLessonReal })

        harness.backend["GET /api/sport/auto-sign/forecast"] = """{"success":true,"data":[{"prototypeLessonId":$STANDARDS_LESSON,
            "start":"2026-10-19T15:00:00Z","end":"2026-10-19T16:30:00Z"}],"error":null}"""
        val predicted = lessons().filter { !it.isLessonReal }
        assertEquals(listOf(STANDARDS_LESSON), predicted.map { it.lessonId })
        assertEquals(Instant.parse("2026-10-19T15:00:00Z"), predicted.single().start)
        assertEquals(Instant.parse("2026-10-19T16:30:00Z"), predicted.single().end)
    }

    @Test
    fun `MyITMO score, periods and attempts`() = runTest {
        val harness = harness().apply {
            myItmo["GET /api/sport/personal/score"] = myItmoFixture("score.json")
            myItmo["GET /api/sport/semesters/list"] = myItmoFixture("semesters.json")
            myItmo["GET /api/sport/semesters/current"] = myItmoFixture("current-semester.json")
            myItmo["GET /api/sport/personal/have_attempts"] = myItmoFixture("attempts.json")
        }

        harness.data.refreshSportScore()
        harness.data.refreshSportAttempts()
        val periods = harness.score.getScorePeriods()
        val summary = harness.score.getScoreSummary(101)
        harness.myItmo["GET /api/sport/personal/score"] = myItmoFixture("score-empty.json")
        val empty = harness.score.getSportScore()

        assertGolden(
            "myitmo-score",
            "score" to harness.data.observeSportScore().first(),
            "attempts" to harness.data.observeSportAttempts().first(),
            "periods" to periods,
            "summary 101" to summary,
            "empty score" to empty,
            "requests" to harness.requests
        )
    }

    @Test
    fun `MyITMO chosen sections are the confirmed bookings and sync to Backend`() = runTest {
        val harness = harness().apply {
            myItmo["GET /api/sport/sign/chosen"] = myItmoFixture("chosen.json")
            backend["POST /api/sport/sign/sync"] = contractFixture("http/sport/syncSportLessons.json")
        }

        harness.bookings.refreshSportBookings()
        val confirmed = harness.bookings.observeConfirmedSportBookings().first()
        harness.myItmo["GET /api/sport/sign/chosen"] = myItmoFixture("empty.json")
        harness.bookings.refreshSportBookings()

        assertGolden(
            "myitmo-bookings",
            "confirmed" to confirmed,
            "empty" to harness.bookings.observeConfirmedSportBookings().first(),
            "requests" to harness.requests
        )
    }

    @Test
    fun `Backend queues, limits and friends`() = runTest {
        val harness = harness(friends = listOf(friend(100002), friend(100003))).apply {
            backend["GET /api/sport/free-sign/entry/my"] = contractFixture("http/sport-free-sign/mySportFreeSignEntries.json")
            backend["GET /api/sport/auto-sign/entry/my"] = contractFixture("http/sport-auto-sign/mySportAutoSignEntries.json")
            backend["GET /api/sport/free-sign/queue/current"] = contractFixture("http/sport-free-sign/currentSportFreeSignQueues.json")
            backend["POST /api/sport/auto-sign/queue/current"] = contractFixture("http/sport-auto-sign/currentSportAutoSignQueues.json")
            backend["GET /api/sport/auto-sign/limits"] = contractFixture("http/sport-auto-sign/sportAutoSignLimits.json")
            backend["GET /api/sport/friends/sport-bookings"] = contractFixture("http/sport/friendsSportBookings.json")
            backend["GET /api/sport/users/100002/bookings"] = contractFixture("http/sport/userSportBookings.json")
        }

        var user: Any? = null
        val requests = buildList {
            // The free-sign and auto-sign requests of one refresh run concurrently: order them by path, each
            // refresh after the previous one.
            addAll(harness.requestsOf { data.refreshSportQueueEntries() }.sorted())
            addAll(harness.requestsOf { data.refreshSportQueues() }.sorted())
            addAll(harness.requestsOf { data.refreshSportAutoSignLimits() })
            addAll(harness.requestsOf { data.refreshFriendsBookings() })
            addAll(harness.requestsOf { user = users.getUserBookings(100002) })
        }

        assertGolden(
            "backend-queues",
            "entries" to harness.data.observeSportQueueEntries().first(),
            "queues" to harness.data.observeSportQueues().first(),
            "limits" to harness.data.observeSportAutoSignLimits().first(),
            "friends" to harness.data.observeFriendsBookings().first(),
            "user 100002" to user,
            "requests" to requests
        )
    }

    @Test
    fun `a queue status this client does not know fails the queue load as before`() = runTest {
        val harness = harness().apply {
            backend["GET /api/sport/free-sign/entry/my"] = contractFixture("http/sport-free-sign/mySportFreeSignEntries.json")
                .replaceFirst("\"WAITING\"", "\"SYNTHETIC_NEW_STATUS\"")
            backend["GET /api/sport/auto-sign/entry/my"] = contractFixture("http/sport-auto-sign/mySportAutoSignEntries.json")
            backend["GET /api/sport/users/100002/bookings"] = contractFixture("http/sport/userSportBookings.json")
                .replaceFirst("\"WAITING\"", "\"SYNTHETIC_NEW_STATUS\"")
        }

        harness.data.refreshSportQueueEntries()

        assertGolden(
            "backend-unknown-status",
            "entries" to harness.data.observeSportQueueEntries().first(),
            "user 100002" to harness.users.getUserBookings(100002)
        )
    }

    @Test
    fun `MyITMO sign-up and Backend queue actions`() = runTest {
        val harness = harness().apply {
            myItmo["POST /api/sport/sign/schedule/lessons"] = myItmoFixture("lessons.json")
            myItmo["DELETE /api/sport/sign/schedule/lessons"] = myItmoFixture("sign-out.json")
            backend["POST /api/sport/free-sign/entry/create"] = contractFixture("http/sport-free-sign/createSportFreeSignEntry.json")
            backend["POST /api/sport/free-sign/entry/11/cancel"] = contractFixture("http/sport-free-sign/cancelSportFreeSignEntry.json")
            backend["POST /api/sport/auto-sign/entry/create"] = contractFixture("http/sport-auto-sign/createSportAutoSignEntry.json")
            backend["POST /api/sport/auto-sign/entry/21/cancel"] = contractFixture("http/sport-auto-sign/cancelSportAutoSignEntry.json")
        }

        val results = linkedMapOf(
            "sign in" to harness.actions.signIn(500001),
            "sign out" to harness.actions.signOut(500001),
            "free create" to harness.actions.createFreeSignEntry(9001, forceSign = true),
            "free cancel" to harness.actions.cancelFreeSignEntry(11),
            "auto create" to harness.actions.createAutoSignEntry(9101),
            "auto cancel" to harness.actions.cancelAutoSignEntry(21)
        )
        harness.myItmo["POST /api/sport/sign/schedule/lessons"] = "400|" + myItmoFixture("sign-in-error.json")
        harness.myItmo["DELETE /api/sport/sign/schedule/lessons"] = "400|" + myItmoFixture("sign-out-error.json")
        results["sign in rejected"] = harness.actions.signIn(500001)
        results["sign out rejected"] = harness.actions.signOut(500001)

        assertGolden("actions", "results" to results, "requests" to harness.requests)
    }

    @Test
    fun `sign-up outcomes keep the MyITMO message and the network distinction`() = runTest {
        val answers = linkedMapOf(
            "signed in" to myItmoFixture("lessons.json"),
            "rejected with reasons (137)" to "400|" + myItmoFixture("sign-in-error.json"),
            "no capacity" to "400|" + refusal(NO_CAPACITY),
            "no capacity with context" to "400|" + refusal("$NO_CAPACITY (student 100001, lesson 500001)"),
            "no capacity among other reasons" to "400|" + refusal("Выбрано 2 занятия на неделе: 2026-10-05, $NO_CAPACITY"),
            "refusal on HTTP 200" to myItmoFixture("sign-in-error.json"),
            "session code on HTTP 200" to """{"error_code":401,"error_message":"synthetic","result":null}""",
            "HTTP 400 with another code" to """400|{"error_code":94,"error_message":"synthetic","result":null}""",
            "HTTP 500 envelope" to """500|{"error_code":1,"error_message":"synthetic","result":null}""",
            "HTTP 502" to "502|<html>Bad Gateway</html>",
            "missing result" to """{"error_code":0,"error_message":null,"result":null}""",
            "network" to NETWORK
        )

        val outcomes = answers.mapValues { (_, answer) ->
            val harness = harness().apply { myItmo["POST /api/sport/sign/schedule/lessons"] = answer }
            // The golden names are the iOS notification service's outcomes (`SportPush.swift`).
            when (harness.signInLesson(9001)) {
                SportSignResult.Booked -> "SIGNED_IN"
                SportSignResult.Full -> "NO_CAPACITY"
                is SportSignResult.Rejected -> "REJECTED"
                is SportSignResult.RetryLater -> "RETRY_LATER"
            }
        }

        assertGolden("sign-outcomes", "outcomes" to outcomes)
    }

    @Test
    fun `free and auto pushes book, satisfy or cancel, notify and refresh`() = runTest {
        val traces = linkedMapOf<String, Any?>()
        for (auto in listOf(false, true)) {
            val kind = if (auto) "auto" else "free"
            val type = if (auto) "SPORT_AUTO_SIGN_LESSONS_PAYLOAD" else "SPORT_FREE_SIGN_LESSONS_PAYLOAD"
            val payload = fcmPayload(type)
            val attempt = Json.parseToJsonElement(contractFixture("fcm/$type.json")).jsonObject.getValue("attempt")
                .jsonPrimitive.content
            for ((case, answer) in listOf(
                "signed in" to myItmoFixture("lessons.json"),
                "rejected" to "400|" + myItmoFixture("sign-in-error.json"),
                "rejected, booked already" to "400|" + myItmoFixture("sign-in-error.json"),
                "rejected, calendar unread" to "400|" + myItmoFixture("sign-in-error.json"),
                "no capacity" to "400|" + refusal(NO_CAPACITY),
                "network" to NETWORK
            )) {
                val harness = harness().apply {
                    myItmo["POST /api/sport/sign/schedule/lessons"] = answer
                    myItmo["GET /api/sport/personal/calendar"] = when (case) {
                        "rejected, booked already" -> myItmoFixture("calendar-booked.json")
                        "rejected, calendar unread" -> "502|<html>Bad Gateway</html>"
                        else -> myItmoFixture("empty.json")
                    }
                    myItmo["GET /api/sport/sign/chosen"] = myItmoFixture("empty.json")
                    backend["POST /api/sport/sign/sync"] = contractFixture("http/sport/syncSportLessons.json")
                    for (lesson in listOf(9001, 9002)) {
                        backend["POST /api/sport/$kind-sign/lesson/$lesson/mark-satisfied"] = contractFixture(
                            if (auto) "http/sport-auto-sign/markSportAutoSignEntrySatisfiedByLesson.json"
                            else "http/sport-free-sign/markSportFreeSignEntrySatisfiedByLesson.json"
                        )
                        backend["POST /api/sport/$kind-sign/lesson/$lesson/cancel"] = contractFixture(
                            if (auto) "http/sport-auto-sign/cancelSportAutoSignEntryByLesson.json"
                            else "http/sport-free-sign/cancelSportFreeSignEntryByLesson.json"
                        )
                    }
                }
                harness.push(if (auto) QueueKind.AUTO else QueueKind.FREE, payload, attempt)
                traces["$kind $case"] = harness.requests + harness.notifications
            }
        }

        assertGolden("push", *traces.map { (case, trace) -> case to trace }.toTypedArray())
    }

    /** MyITMO's enrollment refusal: code 137 with the reasons after the prefix, on HTTP 400 on the live server. */
    private fun refusal(reasons: String) =
        """{"error_code":137,"error_message":"нельзя записать студента: $reasons","result":null}"""

    private fun fcmPayload(type: String) =
        Json.parseToJsonElement(contractFixture("fcm/$type.json")).jsonObject.getValue("data").jsonObject.getValue("payload")

    private fun friend(isu: Int) = UserSummary(isu, "Синтетический друг $isu", null, emptyList(), UserSharing(sport = true, schedule = false))

    private fun myItmoFixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/myitmo/sport/$name")) { "No fixture $name" }
            .use { it.readBytes().decodeToString() }

    /** A golden contract fixture of Backend, vendored into `:shared:backend-client`; never copied. */
    private fun contractFixture(path: String): String =
        File("../backend-client/src/commonTest/resources/contract/$path").readText()

    private companion object {
        const val TIMETABLE_LESSON = 500001L
        const val STANDARDS_LESSON = 500003L
        const val NO_CAPACITY = "нет свободных мест на занятии"
        val WALL_CLOCK: Instant = Instant.parse("2026-10-06T00:00:00Z")
    }
}
