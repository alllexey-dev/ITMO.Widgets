package dev.alllexey.itmowidgets.feature.sport.data.push

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.notification.PushReceipt
import io.ktor.client.network.sockets.ConnectTimeoutException
import java.net.SocketTimeoutException
import kotlinx.coroutines.flow.first
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.feature.sport.data.bell.SportResultLog
import dev.alllexey.itmowidgets.testkit.fakeFileSystemOf
import okio.Path.Companion.toPath
import dev.alllexey.itmowidgets.core.notification.AppNotification
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.schedule.ScheduleWidgetRefreshRequester
import dev.alllexey.itmowidgets.core.sport.PendingSportBooking.QueueKind
import dev.alllexey.itmowidgets.core.sport.PendingSportBookingsRepository
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.sport.data.Core2Harness
import dev.alllexey.itmowidgets.feature.sport.data.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.sport.domain.repository.SportBookingRepository
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.respondJson
import java.io.IOException
import java.lang.reflect.Proxy
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** The shared booking decision of the free and auto queue pushes, with the notification each report becomes. */
class SportSignPushBookerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatchers = mainDispatcherRule.appDispatchers

    @Test fun `both payload types book then satisfy notify and refresh every projection`() = runTest {
        for (auto in listOf(false, true)) {
            val fixture = Fixture(auto)
            fixture.run()
            assertEquals(listOf("/api/sport/${if (auto) "auto" else "free"}-sign/lesson/42/mark-satisfied"), fixture.queue)
            assertEquals(1, fixture.notifications.size)
            val notification = fixture.notifications.single()
            assertEquals(UiText.Res(CoreStrings.notification_sport_success), notification.title)
            assertEquals(NotificationDestination.Sport, notification.destination)
            assertEquals(AppNotificationChannels.SPORT, notification.channel)
            assertEquals(UiText.Res(CoreStrings.notification_sport_lesson, listOf("Секция", "21 сент., 12:00")), notification.text)
            assertEquals(42L.hashCode(), notification.id)
            assertEquals(1, fixture.bookingsRefresh)
            assertEquals(1, fixture.pendingRefresh)
            assertEquals(1, fixture.widgetRefresh)
            assertEquals(listOf(42L to true), fixture.results.observe().first().map { it.lessonId to it.booked })
        }
    }

    @Test fun `legacy capacity signature leaves the queue active without notification`() = runTest {
        val fixture = Fixture(false)
        fixture.response = errorJson(NO_CAPACITY_MESSAGE + " synthetic-context-more-than-20")
        fixture.run()
        assertTrue(fixture.queue.isEmpty())
        assertTrue(fixture.notifications.isEmpty())
        assertTrue(fixture.results.observe().first().isEmpty())
    }

    @Test fun `other MyITMO rejections cancel only the matching kind and notify failure`() = runTest {
        for (auto in listOf(false, true)) {
            val fixture = Fixture(auto)
            fixture.response = errorJson("Synthetic booking rule rejection")
            fixture.run()
            assertEquals(listOf("/api/sport/${if (auto) "auto" else "free"}-sign/lesson/42/cancel"), fixture.queue)
            assertEquals(UiText.Res(CoreStrings.notification_sport_failure), fixture.notifications.single().title)
            assertEquals(listOf(42L to false), fixture.results.observe().first().map { it.lessonId to it.booked })
        }
        // Preserve the legacy signature's context-length condition, not a generic substring test.
        val shortContext = Fixture(false)
        shortContext.response = errorJson(NO_CAPACITY_MESSAGE + "x".repeat(20))
        shortContext.run()
        assertTrue(shortContext.queue.single().endsWith("/cancel"))
    }

    @Test fun `network and malformed responses never cancel or notify`() = runTest {
        val fixture = Fixture(false)
        fixture.networkFailure = true
        fixture.run()
        assertTrue(fixture.queue.isEmpty())
        assertTrue(fixture.notifications.isEmpty())
        fixture.networkFailure = false
        fixture.response = """{"error_code":0,"result":null}"""
        fixture.run()
        assertTrue(fixture.queue.isEmpty())
        assertTrue(fixture.notifications.isEmpty())
    }

    @Test fun `lessons and notification failures are independent and duplicate expired lessons are skipped`() = runTest {
        val fixture = Fixture(false)
        fixture.failFirst = true
        fixture.failNotifier = true
        fixture.run(lesson(41), lesson(42), lesson(42), lesson(43, expired = true))
        assertEquals(listOf("/api/sport/free-sign/lesson/42/mark-satisfied"), fixture.queue)
        assertEquals(2, fixture.signCalls)
        assertEquals(1, fixture.pendingRefresh)
    }

    @Test fun `a malformed lesson is skipped and the next one is still booked`() = runTest {
        val fixture = Fixture(true)
        fixture.run("""{"id":41,"sectionName":"Секция"}""", "\"not a lesson\"", lesson(42))
        assertEquals(listOf("/api/sport/auto-sign/lesson/42/mark-satisfied"), fixture.queue)
        assertEquals(1, fixture.signCalls)
        assertEquals(listOf("WARNING:SportSignPush:Malformed sport push lesson skipped"), fixture.diagnostics.messages.take(2).distinct())
    }

    @Test fun `an envelope on a non-2xx status is retried later, never cancelled`() = runTest {
        val fixture = Fixture(false)
        fixture.status = 400
        fixture.response = errorJson("Synthetic booking rule rejection")
        fixture.run()
        assertTrue(fixture.queue.isEmpty())
        assertTrue(fixture.notifications.isEmpty())
    }

    @Test fun `disabled community services do not book or refresh`() = runTest {
        val fixture = Fixture(false)
        fixture.run(enabled = false)
        assertEquals(0, fixture.signCalls)
        assertEquals(0, fixture.bookingsRefresh)
    }

    @Test fun `the demo session neither books nor reaches Backend even with the opt-in`() = runTest {
        val fixture = Fixture(true)
        fixture.demo.active.value = true
        fixture.run()
        assertEquals(0, fixture.signCalls)
        assertTrue(fixture.queue.isEmpty())
        assertEquals(0, fixture.bookingsRefresh)
    }

    @Test fun `each answer becomes one attempt report with the push's times and priorities`() = runTest {
        val booked = Fixture(false).apply { run() }
        assertEquals(
            listOf(
                SportAttemptReportRequest(
                    attempt = "sport-free:42:3", lessonId = 42, outcome = SportAttemptOutcome.BOOKED,
                    receivedAt = RECEIVED, startedAt = STARTED, finishedAt = NOW,
                    priority = PushPriority.NORMAL, originalPriority = PushPriority.HIGH,
                )
            ),
            booked.reports,
        )
        for ((response, outcome) in listOf(
            errorJson("Synthetic booking rule rejection") to SportAttemptOutcome.REJECTED,
            errorJson(NO_CAPACITY_MESSAGE + " synthetic-context-more-than-20") to SportAttemptOutcome.FULL,
        )) {
            val fixture = Fixture(true).apply { this.response = response; run() }
            assertEquals(listOf(outcome to null), fixture.reports.map { it.outcome to it.reason })
        }
    }

    @Test fun `no answer from MyITMO is FAILED with the reason its cause tells`() = runTest {
        val cases = listOf(
            setUp { failure = IOException("Synthetic network failure") } to "network",
            setUp { failure = SocketTimeoutException("Synthetic read timeout") } to "timeout",
            setUp { failure = ConnectTimeoutException("Synthetic connect timeout", null) } to "network",
            setUp { status = 400; response = errorJson("Synthetic booking rule rejection") } to "myitmo_error",
            setUp { status = 502; response = "<html>Bad Gateway</html>" } to "myitmo_error",
            setUp { response = """{"error_code":0,"result":null}""" } to "myitmo_error",
        )
        for ((setUp, reason) in cases) {
            val fixture = Fixture(false).apply(setUp)
            fixture.run()
            assertEquals(reason, listOf(SportAttemptOutcome.FAILED to reason), fixture.reports.map { it.outcome to it.reason })
            assertTrue(fixture.queue.isEmpty())
        }
    }

    @Test fun `failure reasons tell a refused session from other MyITMO errors`() {
        assertEquals("auth", failureReason(MyItmoException.Auth(401)))
        assertEquals("auth", failureReason(MyItmoException.Api(200, 401)))
        assertEquals("myitmo_error", failureReason(MyItmoException.Api(200, 403)))
        assertEquals("myitmo_error", failureReason(MyItmoException.Decode()))
        assertEquals("myitmo_error", failureReason(IllegalStateException("Synthetic")))
        assertEquals("network", failureReason(MyItmoException.Network(IOException("Synthetic"))))
        assertEquals("timeout", failureReason(MyItmoException.Network(SocketTimeoutException("Synthetic"))))
    }

    @Test fun `skipped lessons are reported with their reason, unusable ids not at all`() = runTest {
        val fixture = Fixture(true)
        fixture.run(
            lesson(41, expired = true),
            """{"id":43,"sectionName":"Секция"}""",
            lesson(44, section = "   "),
            "\"not a lesson\"",
            """{"id":"45","sectionName":"Секция"}""",
            """{"id":0,"sectionName":"Секция"}""",
            lesson(42),
            lesson(42),
        )
        assertEquals(
            listOf(
                Triple(41L, SportAttemptOutcome.SKIPPED, "lesson_ended"),
                Triple(43L, SportAttemptOutcome.SKIPPED, "malformed"),
                Triple(44L, SportAttemptOutcome.SKIPPED, "malformed"),
                Triple(45L, SportAttemptOutcome.SKIPPED, "malformed"),
                Triple(42L, SportAttemptOutcome.BOOKED, null),
            ),
            fixture.reports.map { Triple(it.lessonId, it.outcome, it.reason) },
        )
        assertTrue(fixture.reports.all { it.startedAt == STARTED && it.finishedAt == NOW })
    }

    @Test fun `a push without an attempt key books as before and reports nothing`() = runTest {
        for (receipt in listOf(PushReceipt.NONE, RECEIPT.copy(attempt = null), RECEIPT.copy(receivedAt = null))) {
            val fixture = Fixture(false)
            fixture.run(receipt = receipt)
            assertEquals(listOf("/api/sport/free-sign/lesson/42/mark-satisfied"), fixture.queue)
            assertTrue(fixture.reports.isEmpty())
        }
    }

    @Test fun `the demo and a missing opt-in report nothing`() = runTest {
        val demo = Fixture(false).apply { this.demo.active.value = true }
        demo.run()
        val optedOut = Fixture(false)
        optedOut.run(enabled = false)
        assertTrue(demo.reports.isEmpty())
        assertTrue(optedOut.reports.isEmpty())
    }

    @Test fun `a failing report queue never touches the booking`() = runTest {
        val fixture = Fixture(true)
        fixture.failQueue = true
        fixture.run(lesson(41), lesson(42))
        assertEquals(
            listOf("/api/sport/auto-sign/lesson/41/mark-satisfied", "/api/sport/auto-sign/lesson/42/mark-satisfied"),
            fixture.queue,
        )
        assertEquals(2, fixture.notifications.size)
    }

    private fun setUp(block: Fixture.() -> Unit) = block

    private inner class Fixture(auto: Boolean) {
        val demo = FakeDemoMode()
        private val gate = FakeBackendGate(optedIn = false, demo = demo)
        private val queueKind = if (auto) QueueKind.AUTO else QueueKind.FREE
        val queue = mutableListOf<String>()
        val notifications = mutableListOf<AppNotification>()
        val diagnostics = RecordingDiagnostics()
        var response = """{"error_code":0,"result":[42]}"""
        var status = 200
        var networkFailure = false
        var failure: Exception? = null
        var failQueue = false
        val reports = mutableListOf<SportAttemptReportRequest>()
        var failFirst = false
        var failNotifier = false
        var signCalls = 0
        var bookingsRefresh = 0
        var pendingRefresh = 0
        var widgetRefresh = 0
        private val clients = Core2Harness(Core2Harness.session()) { request ->
            if (request.url.host == "my.itmo.ru") {
                signCalls++
                if (networkFailure || (failFirst && signCalls == 1)) throw IOException("Synthetic network failure")
                failure?.let { throw it }
                respondJson(response, io.ktor.http.HttpStatusCode.fromValue(status))
            } else {
                queue += request.url.encodedPath
                respondJson("""{"success":true,"data":"OK","error":null}""")
            }
        }
        private val api = clients.client.sport
        val results = SportResultLog(
            AtomicTextFile("/sport_results.json".toPath(), fakeFileSystemOf()),
            FakeClock(Instant.parse("2026-09-15T10:00:00Z")),
            dispatchers,
        )
        private val booker = SportSignPushBooker(
            clients.myItmo, dispatchers, api,
            proxy<SportBookingRepository> { method, _ ->
                check(method == "refreshSportBookings")
                bookingsRefresh++; Unit
            }, proxy<PendingSportBookingsRepository> { method, _ ->
                check(method == "refresh")
                pendingRefresh++; Unit
            }, ScheduleWidgetRefreshRequester { widgetRefresh++ },
            FakeClock(NOW), diagnostics, gate, demo, results)
        private val attempts = SportAttemptReportQueue { report ->
            if (failQueue) error("Synthetic queue failure")
            reports += report
        }

        suspend fun run(vararg lessons: String, enabled: Boolean = true, receipt: PushReceipt = RECEIPT) {
            gate.optedIn.value = enabled
            val payload = "{\"sportLessons\":[${lessons.ifEmpty { arrayOf(lesson(42)) }.joinToString(",")}] }"
            booker.book(queueKind, kotlinx.serialization.json.Json.parseToJsonElement(payload), receipt, attempts) { notice ->
                if (failNotifier) error("Synthetic notification failure")
                notifications += notice.toAppNotification()
            }
        }
    }

    companion object {
        private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>?) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> call(method.name, args) } as T

        private val NOW = Instant.parse("2026-09-15T10:00:00Z")
        private val RECEIVED = Instant.parse("2026-09-15T09:59:50Z")
        private val STARTED = Instant.parse("2026-09-15T09:59:58Z")
        private val RECEIPT = PushReceipt(
            attempt = "sport-free:42:3", receivedAt = RECEIVED, startedAt = STARTED,
            priority = PushPriority.NORMAL, originalPriority = PushPriority.HIGH,
        )

        private const val NO_CAPACITY_MESSAGE = "нельзя записать студента: нет свободных мест на занятии"

        private fun errorJson(message: String) = """{"error_code":2,"error_message":"$message","result":null}"""
        private fun lesson(id: Long, expired: Boolean = false, section: String = "  Секция  "): String {
            val date = if (expired) "2026-09-01" else "2026-09-21"
            return """{"id":$id,"sectionId":2,"sectionName":"$section","sectionLevel":1,"level":1,"typeId":2,""" +
                """"buildingId":13,"roomName":"Зал","start":"${date}T12:00:00+03:00","end":"${date}T13:00:00+03:00",""" +
                """"timeSlotId":3,"teacherIsu":900001,"teacherFio":"Тренер"}"""
        }
    }
}
