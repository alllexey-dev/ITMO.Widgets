package dev.alllexey.itmowidgets.feature.requests.data.check

import dev.alllexey.itmowidgets.core.bell.BellKind
import dev.alllexey.itmowidgets.core.notification.AppNotification
import dev.alllexey.itmowidgets.core.notification.AppNotificationChannels
import dev.alllexey.itmowidgets.core.notification.NotificationDestination
import dev.alllexey.itmowidgets.core.payments.check.PaymentsCheck
import dev.alllexey.itmowidgets.core.payments.check.PaymentsNoticeLog
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.storage.PaymentsCheckPreferences
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.RecordingPaymentsNotifier
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellSource
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/**
 * The check `Общежитие и оплата` with the requests' part over the real MyItmoApi on a `MockEngine` and a fixed clock
 * (12:00 Moscow on 15 December): the first answer is a baseline, a new status label is one bell row and one
 * notification on the channel `requests` under its own switch, the cadence follows the open requests, and the demo
 * and a signed-out state ask nothing.
 */
class RequestsCheckTest {

    private val dispatcher = StandardTestDispatcher()
    private var harness = RequestsHarness(dispatcher)
    private val notifier = RecordingPaymentsNotifier()
    private val preferences = PaymentsCheckPreferences(InMemoryPreferencesDataStore())
    private val sessionTokens = FakeSessionTokenStore()
    private lateinit var repository: RequestsRepository
    private lateinit var log: PaymentsNoticeLog
    private lateinit var check: PaymentsCheck

    init {
        build()
    }

    @Test
    fun theFirstAnswerRecordsNothingAndPostsNothing() = runTest(dispatcher) {
        harness.answers("my.json")

        assertEquals(CheckOutcome.DONE, check.run())

        assertEquals(emptyList(), notifier.shown)
        assertEquals(emptyList(), bell())
    }

    @Test
    fun aNewStatusLabelIsInTheBellAndNotifiedOnce() = runTest(dispatcher) {
        harness.answers("my.json")
        check.run()
        harness.clock.advanceBy(3.hours)
        harness.answers("my-status-changed.json")
        check.run()
        harness.clock.advanceBy(3.hours)
        check.run()

        // 5004 only: 5003 changed its number and comment under the same label, 5002 its date, 5001 is gone, 5006 is new.
        val row = bell().single()
        assertEquals(BellKind.REQUEST, row.kind)
        assertEquals(UiText.Dynamic("Справка для военкомата"), row.title)
        assertEquals(UiText.Dynamic("На рассмотрении"), row.was)
        assertEquals(UiText.Dynamic("Готова к выдаче"), row.now)
        assertEquals(listOf(READY), notifier.shown.map { it.copy(id = 0) })
    }

    @Test
    fun aChangeTheScreenFoundIsNotifiedByTheNextRun() = runTest(dispatcher) {
        harness.answers("my.json")
        check.run()
        harness.answers("my-status-changed.json")
        repository.refresh()

        harness.clock.advanceBy(3.hours)
        check.run()

        assertEquals(listOf(READY), notifier.shown.map { it.copy(id = 0) })
    }

    @Test
    fun withItsSwitchOffNothingIsPostedTheBellStillFillsAndNoBacklogFollows() = runTest(dispatcher) {
        preferences.setRequestsNotificationsEnabled(false)
        harness.answers("my.json")
        check.run()
        harness.clock.advanceBy(3.hours)
        harness.answers("my-status-changed.json")
        check.run()

        preferences.setRequestsNotificationsEnabled(true)
        harness.clock.advanceBy(3.hours)
        check.run()

        assertEquals(emptyList(), notifier.shown)
        assertEquals(1, bell().size)
    }

    @Test
    fun theDormitorySwitchDoesNotSilenceTheRequests() = runTest(dispatcher) {
        preferences.setNotificationsEnabled(false)
        harness.answers("my.json")
        check.run()
        harness.clock.advanceBy(3.hours)
        harness.answers("my-status-changed.json")
        check.run()

        assertEquals(listOf(READY), notifier.shown.map { it.copy(id = 0) })
    }

    @Test
    fun withOpenRequestsTheCheckAsksEveryRunWithoutOnceADay() = runTest(dispatcher) {
        harness.answers("my.json")
        check.run()
        harness.clock.advanceBy(3.hours)
        assertEquals(CheckOutcome.DONE, check.run())
        assertEquals(2, harness.paths().size)

        harness.answers("my-processed.json")
        harness.clock.advanceBy(3.hours)
        check.run()
        harness.clock.advanceBy(3.hours)
        assertEquals(CheckOutcome.SKIPPED, check.run(), "every request is final")
        assertEquals(3, harness.paths().size)
    }

    @Test
    fun withoutASessionNothingRuns() = runTest(dispatcher) {
        sessionTokens.signedIn = false
        harness.answers("my.json")

        assertEquals(CheckOutcome.SKIPPED, check.run())

        assertEquals(emptyList(), harness.requests)
    }

    @Test
    fun theDemoSendsNothingAndRecordsNothing() = runTest(dispatcher) {
        harness = RequestsHarness(dispatcher, demo = true)
        build()
        repository.refresh()
        harness.clock.advanceBy(3.hours)
        repository.refresh()

        assertEquals(CheckOutcome.SKIPPED, check.run())

        assertEquals(emptyList(), harness.requests)
        assertEquals(emptyList(), bell())
        assertTrue(notifier.shown.isEmpty() && notifier.scheduled.isEmpty())
    }

    private fun build() {
        repository = harness.repository()
        log = PaymentsNoticeLog.over(AtomicTextFile("/no-backup/payments_notices.json".toPath(), harness.files), harness.clock, harness.dispatchers)
        check = PaymentsCheck(
            parts = listOf(RequestsCheckPart(repository, harness.bell)),
            preferences = preferences,
            log = log,
            notifier = notifier,
            sessionTokens = sessionTokens,
            demo = harness.demoMode,
            clock = harness.clock,
            time = harness.time,
        )
    }

    private suspend fun bell() = RequestsBellSource(harness.bell).observe().first()

    private companion object {
        val READY = AppNotification(
            channel = AppNotificationChannels.REQUESTS,
            id = 0,
            title = UiText.Dynamic("Справка для военкомата"),
            text = UiText.Res(RequestsStrings.requests_notification_status, listOf("Готова к выдаче")),
            destination = NotificationDestination.Request(5004),
            publicTitle = UiText.Res(RequestsStrings.requests_notification_public),
        )
    }
}
