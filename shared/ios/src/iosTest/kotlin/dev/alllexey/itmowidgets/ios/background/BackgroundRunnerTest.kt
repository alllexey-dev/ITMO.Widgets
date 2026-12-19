package dev.alllexey.itmowidgets.ios.background

import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.core.work.RefreshStep
import dev.alllexey.itmowidgets.core.work.RefreshStepKeys
import dev.alllexey.itmowidgets.core.work.RefreshStepLog
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSource
import dev.alllexey.itmowidgets.testkit.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The runner with fake steps: order, the deadline, the period skip, retries and runs that never overlap. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundRunnerTest {

    private val clock = FakeClock(Instant.parse("2026-10-07T09:00:00Z"))
    private val stepLog = InMemoryStepLog()
    private val events = mutableListOf<String>()

    @Test
    fun coldStartDoesNotSpendTheDigestBeforeTheSessionIsRead() = runTest {
        session.value = SessionState.Initializing
        val runner = runner(step("marks", period = 3.hours))
        val running = async { runner.run() }
        runCurrent()
        assertTrue(events.isEmpty())
        assertNull(stepLog.dueAt("marks"))
        session.value = signedIn()
        assertEquals(StepResult.DONE, running.await().resultOf("marks"))
        assertEquals(listOf("marks", "settle", "reschedule"), events)
    }

    @Test
    fun initialSessionDelayIsPartOfTheDeadlineAndDoesNotAdvanceThePeriod() = runTest {
        session.value = SessionState.Initializing
        val runner = runner(step("marks", period = 3.hours))
        assertEquals(StepResult.CUT, runner.run().resultOf("marks"))
        assertEquals(BackgroundRunner.DEADLINE, testScheduler.currentTime.milliseconds)
        assertEquals(listOf("reschedule"), events)
        assertNull(stepLog.dueAt("marks"))
    }

    @Test
    fun aClosedLoginKeepsPendingPersonalChecksButAllowsWidgetCleanup() = runTest {
        val personal = listOf(
            RefreshStepKeys.SCHEDULE_CHANGES, RefreshStepKeys.MARKS, RefreshStepKeys.PAYMENTS, RefreshStepKeys.QR_PASS,
        )
        val runner = runner(step(RefreshStepKeys.WIDGET_SNAPSHOTS), *personal.map { step(it, period = 3.hours) }.toTypedArray())
        val due = clock.now() - 1.hours
        personal.forEach { stepLog.record(it, due, retries = 1) }
        for (blocked in listOf(SessionState.SigningOut, SessionState.ReauthenticationRequired, SessionState.SignedOut)) {
            events.clear()
            session.value = blocked
            val report = runner.run()
            assertEquals(listOf(RefreshStepKeys.WIDGET_SNAPSHOTS, "settle", "reschedule"), events)
            for (key in personal) {
                assertEquals(StepResult.SKIPPED, report.resultOf(key))
                assertEquals(due, stepLog.dueAt(key))
                assertEquals(1, stepLog.retries(key))
            }
        }
    }

    @Test
    fun replacingAnAccountInterruptsOnlyItsWorkAndLeavesTheNextRunUsable() = runTest {
        val runner = runner(slowStep(RefreshStepKeys.MARKS, 3.hours, 2.seconds))
        val started = async { runner.run() }
        runCurrent()
        session.value = signedIn(222222)
        assertEquals(StepResult.SKIPPED, started.await().resultOf(RefreshStepKeys.MARKS))
        assertNull(stepLog.dueAt(RefreshStepKeys.MARKS))
        assertEquals(StepResult.DONE, runner.run().resultOf(RefreshStepKeys.MARKS))
        assertEquals(clock.now() + 3.hours, stepLog.dueAt(RefreshStepKeys.MARKS))
    }

    @Test
    fun stepsRunInOrderThenTheNotificationsSettleThenTheNextWakeIsAsked() = runTest {
        val runner = runner(step("widgets"), step("schedule", period = 2.hours), step("marks", period = 2.hours))

        val report = runner.run()

        assertEquals(listOf("widgets", "schedule", "marks", "settle", "reschedule"), events)
        assertEquals(listOf("widgets", "schedule", "marks"), report.steps.map { it.key })
        assertTrue(report.steps.all { it.result == StepResult.DONE })
    }

    @Test
    fun theDeadlineCancelsTheRunningStepAndLeavesTheRestOut() = runTest {
        var cancelled = false
        val slow = RefreshStep("schedule", 2.hours) {
            events += "schedule"
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val runner = runner(step("widgets"), slow, step("marks", period = 2.hours))

        val report = runner.run()

        assertEquals(StepResult.DONE, report.resultOf("widgets"))
        assertEquals(StepResult.CUT, report.resultOf("schedule"))
        assertEquals(StepResult.CUT, report.resultOf("marks"))
        assertTrue(cancelled)
        assertEquals(listOf("widgets", "schedule", "reschedule"), events)
        assertEquals(BackgroundRunner.DEADLINE, testScheduler.currentTime.milliseconds)
        // A cut step is not recorded: the next run tries it at once.
        assertNull(stepLog.dueAt("schedule"))
    }

    @Test
    fun aStepThatRanWithinItsPeriodIsSkippedOnAnEarlyWakeOrAForeground() = runTest {
        val runner = runner(step("widgets"), step("schedule", period = 2.hours))

        runner.run()
        clock.advanceBy(1.hours)
        val early = runner.run()
        clock.advanceBy(1.hours)
        val due = runner.run()

        assertEquals(StepResult.NOT_DUE, early.resultOf("schedule"))
        assertEquals(StepResult.DONE, due.resultOf("schedule"))
        assertEquals(2, events.count { it == "schedule" })
        assertEquals(3, events.count { it == "widgets" }, "a step without a period runs every time")
    }

    @Test
    fun runsNeverOverlapAndTheSecondFindsTheCheckDone() = runTest {
        var running = 0
        var overlapped = false
        val check = RefreshStep("schedule", 2.hours) {
            running++
            overlapped = overlapped || running > 1
            delay(5.seconds)
            running--
            events += "schedule"
            CheckOutcome.DONE
        }
        val runner = runner(check)

        val first = async { runner.run() }
        val second = async { runner.run() }

        assertEquals(StepResult.DONE, first.await().resultOf("schedule"))
        assertEquals(StepResult.NOT_DUE, second.await().resultOf("schedule"))
        assertEquals(listOf("schedule"), events.filter { it == "schedule" })
        assertTrue(!overlapped)
    }

    @Test
    fun aRetryComesBackAfterTheBackoffTwiceThenWaitsForTheNextPeriod() = runTest {
        val runner = runner(step("schedule", period = 2.hours, outcome = CheckOutcome.RETRY))

        assertEquals(StepResult.RETRY, runner.run().resultOf("schedule"))
        clock.advanceBy(10.minutes)
        assertEquals(StepResult.NOT_DUE, runner.run().resultOf("schedule"))
        clock.advanceBy(5.minutes)
        assertEquals(StepResult.RETRY, runner.run().resultOf("schedule"))
        clock.advanceBy(BackgroundRunner.RETRY_DELAY)
        assertEquals(StepResult.RETRY, runner.run().resultOf("schedule"))
        clock.advanceBy(BackgroundRunner.RETRY_DELAY)
        assertEquals(StepResult.NOT_DUE, runner.run().resultOf("schedule"), "two retries, then the next period")
        clock.advanceBy(2.hours)
        assertEquals(StepResult.RETRY, runner.run().resultOf("schedule"))
        assertEquals(4, events.count { it == "schedule" })
    }

    @Test
    fun aFailingStepCountsAsARetryAndTheNextStepStillRuns() = runTest {
        val failing = RefreshStep("schedule", 2.hours) { error("synthetic failure") }
        val log = RecordingLog()
        val runner = runner(failing, step("marks", period = 2.hours), log = log)

        val report = runner.run()

        assertEquals(StepResult.RETRY, report.resultOf("schedule"))
        assertEquals(StepResult.DONE, report.resultOf("marks"))
        assertEquals(clock.now() + BackgroundRunner.RETRY_DELAY, stepLog.dueAt("schedule"))
        assertTrue(log.warnings.any { "schedule" in it })
    }

    @Test
    fun aSkippedStepIsTriedAgainOnTheNextRun() = runTest {
        val runner = runner(step("schedule", period = 2.hours, outcome = CheckOutcome.SKIPPED))

        assertEquals(StepResult.SKIPPED, runner.run().resultOf("schedule"))
        assertEquals(StepResult.SKIPPED, runner.run().resultOf("schedule"))
        assertEquals(2, events.count { it == "schedule" })
    }

    @Test
    fun theSystemEndingTheTaskStillAsksForTheNextWake() = runTest {
        val runner = runner(RefreshStep("schedule", 2.hours) { awaitCancellation() })

        val run = launch { runner.run() }
        runCurrent()
        run.cancel(CancellationException("the app refresh task expired"))
        advanceUntilIdle()

        assertEquals(listOf("reschedule"), events)
    }

    @Test
    fun theRunnerRunsOnEveryTrigger() = runTest {
        val runner = runner(step("widgets"))
        val triggers = MutableSharedFlow<Unit>()

        val job = runner.launchIn(backgroundScope, triggers)
        runCurrent()
        triggers.emit(Unit)
        triggers.emit(Unit)
        advanceUntilIdle()
        job.cancel()

        assertEquals(2, events.count { it == "widgets" })
    }

    @Test
    fun aColdSilentLaunchOnlyRunsTheHintUntilTheFirstForeground() = runTest {
        val runner = runner(step(RefreshStepKeys.QR_PASS), step(RefreshStepKeys.MARKS))
        val foregrounds = MutableSharedFlow<Unit>()
        val requests = MutableSharedFlow<Unit>()
        val triggers = IosBackgroundRefresh.triggers(false, foregrounds, requests)
        val job = runner.launchIn(backgroundScope, triggers)
        runCurrent()
        val now = clock.now().toEpochMilliseconds()
        val data = """{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":["qr"]}}"""
        runner.runCheckPush(data, 123456, now, now) { request() }
        assertEquals(listOf("forced-pass"), events)
        foregrounds.emit(Unit)
        runCurrent()
        assertEquals(listOf("forced-pass", RefreshStepKeys.QR_PASS, RefreshStepKeys.MARKS, "settle", "reschedule"), events)
        job.cancel()
        events.clear()
        val launch = runner.launchIn(backgroundScope, IosBackgroundRefresh.triggers(true, foregrounds, requests))
        runCurrent()
        assertEquals(listOf(RefreshStepKeys.QR_PASS, RefreshStepKeys.MARKS, "settle", "reschedule"), events)
        launch.cancel()
    }

    @Test
    fun theBoundStepsRunInTheFixedOrderAndAnUnplacedStepIsAWiringError() {
        val bound = listOf(
            step(RefreshStepKeys.CALENDAR_SYNC),
            step(RefreshStepKeys.PAYMENTS),
            step(RefreshStepKeys.MARKS),
            step(RefreshStepKeys.SCHEDULE_CHANGES),
            step(RefreshStepKeys.QR_PASS),
            step(RefreshStepKeys.SPORT_WIDGET),
            step(RefreshStepKeys.WIDGET_SNAPSHOTS),
        )

        assertEquals(RefreshStepKeys.ORDER, IosBackgroundRefresh.ordered(bound).map { it.key })
        assertFailsWith<IllegalArgumentException> { IosBackgroundRefresh.ordered(bound + step("unplaced")) }
    }

    @Test
    fun theMarkCheckRunsAfterTheScheduleChangesWithinTheDeadline() = runTest {
        val schedule = slowStep(RefreshStepKeys.SCHEDULE_CHANGES, RefreshStepKeys.SCHEDULE_CHANGES_PERIOD, 10.seconds)
        val marks = slowStep(RefreshStepKeys.MARKS, RefreshStepKeys.MARKS_PERIOD, 10.seconds)
        val runner = runner(*IosBackgroundRefresh.ordered(listOf(marks, schedule)).toTypedArray())

        val report = runner.run()

        assertEquals(listOf(RefreshStepKeys.SCHEDULE_CHANGES, RefreshStepKeys.MARKS, "settle", "reschedule"), events)
        assertEquals(StepResult.DONE, report.resultOf(RefreshStepKeys.MARKS))
        assertTrue(testScheduler.currentTime.milliseconds < BackgroundRunner.DEADLINE)
    }

    @Test
    fun aSlowScheduleCheckLeavesTheMarkCheckToTheNextRun() = runTest {
        val schedule = slowStep(RefreshStepKeys.SCHEDULE_CHANGES, RefreshStepKeys.SCHEDULE_CHANGES_PERIOD, 20.seconds)
        val marks = slowStep(RefreshStepKeys.MARKS, RefreshStepKeys.MARKS_PERIOD, 10.seconds)
        val runner = runner(schedule, marks)

        val cut = runner.run()
        val next = runner.run()

        assertEquals(StepResult.DONE, cut.resultOf(RefreshStepKeys.SCHEDULE_CHANGES))
        assertEquals(StepResult.CUT, cut.resultOf(RefreshStepKeys.MARKS))
        assertEquals(StepResult.NOT_DUE, next.resultOf(RefreshStepKeys.SCHEDULE_CHANGES))
        assertEquals(StepResult.DONE, next.resultOf(RefreshStepKeys.MARKS), "a cut check runs on the next wake")
    }

    @Test
    fun theMarkCheckKeepsAndroidsThreeHoursAcrossWakesAndForegrounds() = runTest {
        val runner = runner(step(RefreshStepKeys.MARKS, period = RefreshStepKeys.MARKS_PERIOD))

        runner.run()
        clock.advanceBy(2.hours)
        val foreground = runner.run()
        clock.advanceBy(1.hours)
        val due = runner.run()

        assertEquals(StepResult.NOT_DUE, foreground.resultOf(RefreshStepKeys.MARKS))
        assertEquals(StepResult.DONE, due.resultOf(RefreshStepKeys.MARKS))
        assertEquals(2, events.count { it == RefreshStepKeys.MARKS })
        assertEquals(3.hours, RefreshStepKeys.MARKS_PERIOD)
    }

    private val session = MutableStateFlow<SessionState>(signedIn())

    private fun signedIn(isu: Int = 123456, demo: Boolean = false) =
        SessionState.SignedIn(CurrentUser(isu, null, null), demo)

    private fun request(
        allowed: suspend () -> Boolean = { true },
        pass: suspend () -> CheckOutcome = { events += "forced-pass"; CheckOutcome.DONE },
    ) = RequestedRefresh(
        session = session,
        allowed = allowed,
        marks = { sources ->
            events += sources.joinToString { it.name }
            CheckOutcome.DONE
        },
        pass = pass,
    )

    @Test
    fun aSilentPushRequestsOnlyTheNamedSourcesWithoutAlertOrPeriodicBookkeeping() = runTest {
        val runner = runner(*RefreshStepKeys.ORDER.map { step(it, period = 2.hours) }.toTypedArray())
        val now = clock.now().toEpochMilliseconds()
        suspend fun deliver(kinds: String) {
            val data = """{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":$kinds}}"""
            runner.runCheckPush(data, 123456, now, now) { request() }
        }
        deliver("""["marks","marks"]""")
        deliver("""["qr"]""")
        deliver("""["sheets","bars","schedule"]""")
        assertEquals(
            listOf(
                "MY_ITMO", "settle", "forced-pass", RefreshStepKeys.WIDGET_SNAPSHOTS, RefreshStepKeys.SCHEDULE_CHANGES,
                "BARS, SHEETS", RefreshStepKeys.CALENDAR_SYNC, "settle",
            ),
            events,
        )
        assertTrue(RefreshStepKeys.ORDER.all { stepLog.dueAt(it) == null })
    }

    @Test
    fun aSilentPushRejectsMalformedOrExpiredBatchesAndSharesTheDeliveryDeadlineWithColdStart() = runTest {
        val runner = runner(step(RefreshStepKeys.QR_PASS))
        val now = clock.now().toEpochMilliseconds()
        val data = """{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":["qr"]}}"""
        suspend fun reject(json: String = data, age: Long = 0, owner: Int = 123456) {
            val report = runner.runCheckPush(json, owner, now, now - age) { error("must be rejected before lookup") }
            assertTrue(report.steps.isEmpty())
        }
        reject("not-json")
        reject(data.replace("qr", "future"))
        reject(data.replace("CHECK_REQUEST_PAYLOAD", "SPORT_AGENT_BOOKED_PAYLOAD"))
        reject(age = -1)
        reject(age = 300_000)
        reject(owner = 0)
        val foreign = runner.runCheckPush(data, 654321, now, now) { request() }
        assertTrue(foreign.steps.isEmpty())
        session.value = SessionState.Initializing
        val report = runner.runCheckPush(data, 123456, now, now - 299_000) { request() }
        assertEquals(1_000L, testScheduler.currentTime)
        assertEquals(StepResult.CUT, report.resultOf(RefreshStepKeys.QR_PASS))
        assertTrue(events.isEmpty())
    }

    @Test
    fun requestedStepsKeepTheirOrderButNotThePeriodicGatesOrBookkeeping() = runTest {
        val steps = RefreshStepKeys.ORDER.map { step(it, period = 2.hours) }
        val runner = runner(*steps.toTypedArray())
        val later = clock.now() + 1.hours
        steps.forEach { stepLog.record(it.key, later, retries = 1) }

        val report = runner.runRequested(123456, true, setOf(MarkSource.MY_ITMO, MarkSource.SHEETS), true, request())

        assertEquals(
            listOf(
                RefreshStepKeys.WIDGET_SNAPSHOTS, "forced-pass", RefreshStepKeys.SCHEDULE_CHANGES,
                "MY_ITMO, SHEETS", RefreshStepKeys.CALENDAR_SYNC, "settle",
            ),
            events,
        )
        assertTrue(report.steps.all { it.result == StepResult.DONE })
        assertNull(report.resultOf(RefreshStepKeys.SPORT_WIDGET))
        assertNull(report.resultOf(RefreshStepKeys.PAYMENTS))
        for (step in steps) {
            assertEquals(later, stepLog.dueAt(step.key))
            assertEquals(1, stepLog.retries(step.key))
        }
        assertTrue(runner.run().steps.all { it.result == StepResult.NOT_DUE })
    }

    @Test
    fun aPassHintNeverRunsTheHourlyStepOrPostsAndNeverLogsTheFailurePayload() = runTest {
        val log = RecordingLog()
        val runner = runner(step(RefreshStepKeys.QR_PASS), step(RefreshStepKeys.MARKS), log = log)
        val report = runner.runRequested(123456, false, emptySet(), true, request {
            error("synthetic private response")
        })

        assertEquals(StepResult.RETRY, report.resultOf(RefreshStepKeys.QR_PASS))
        assertTrue(events.isEmpty())
        assertTrue(log.warnings.single().contains(RefreshStepKeys.QR_PASS))
        assertNull(log.lastError)
        assertNull(stepLog.dueAt(RefreshStepKeys.QR_PASS))
    }

    @Test
    fun aHintDuringInitializationWaitsForTheRestoredAccountWithinTheSameBudget() = runTest {
        val runner = runner(step(RefreshStepKeys.MARKS, period = 3.hours))
        session.value = SessionState.Initializing
        val result = async { runner.runRequested(123456, false, setOf(MarkSource.SHEETS), false, request()) }
        runCurrent()
        assertTrue(events.isEmpty())
        delay(1.seconds)
        session.value = signedIn()
        assertEquals(StepResult.DONE, result.await().resultOf(RefreshStepKeys.MARKS))
        assertEquals(listOf("SHEETS", "settle"), events)
        assertNull(stepLog.dueAt(RefreshStepKeys.MARKS))
    }

    @Test
    fun aHintForAnAccountOtherThanTheRestoredOneIsDropped() = runTest {
        val runner = runner(step(RefreshStepKeys.QR_PASS))
        session.value = SessionState.Initializing
        val result = async { runner.runRequested(123456, false, emptySet(), true, request()) }
        runCurrent()
        session.value = signedIn(222222)
        assertTrue(result.await().steps.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun initializationUsesTheRequestedDeadlineAndLeavesNoPendingRun() = runTest {
        val runner = runner(step(RefreshStepKeys.QR_PASS))
        session.value = SessionState.Initializing
        val result = runner.runRequested(123456, false, emptySet(), true, request())
        assertEquals(BackgroundRunner.DEADLINE, testScheduler.currentTime.milliseconds)
        assertEquals(StepResult.CUT, result.resultOf(RefreshStepKeys.QR_PASS))
        session.value = signedIn()
        advanceUntilIdle()
        assertTrue(events.isEmpty())
    }

    @Test
    fun aRequestMustStillBeForThisNonDemoAccountAfterWaiting() = runTest {
        val runner = runner(step(RefreshStepKeys.MARKS), step(RefreshStepKeys.QR_PASS))
        val active = session.value
        for (invalid in listOf(
            SessionState.SignedOut, SessionState.SigningOut,
            SessionState.ReauthenticationRequired, SessionState.SignedIn(null), signedIn(222222), signedIn(demo = true),
        )) {
            session.value = invalid
            assertTrue(runner.runRequested(123456, false, setOf(MarkSource.BARS), true, request()).steps.isEmpty())
        }
        session.value = active
        assertTrue(runner.runRequested(123456, false, emptySet(), false, request()).steps.isEmpty())
        val off = request(allowed = { false })
        assertTrue(runner.runRequested(123456, false, setOf(MarkSource.BARS), true, off).steps.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun requestedMarksWaitForAnOrdinaryRunAndDoNotDependOnItsDueDate() = runTest {
        val runner = runner(slowStep(RefreshStepKeys.MARKS, 3.hours, 2.seconds))
        val regular = async { runner.run() }
        val requested = async { runner.runRequested(123456, false, setOf(MarkSource.BARS), false, request()) }

        regular.await()
        assertEquals(StepResult.DONE, requested.await().resultOf(RefreshStepKeys.MARKS))
        assertEquals(listOf(RefreshStepKeys.MARKS, "settle", "reschedule", "BARS", "settle"), events)
        assertEquals(clock.now() + 3.hours, stepLog.dueAt(RefreshStepKeys.MARKS))
    }

    @Test
    fun aSessionReplacementWhileQueuedDropsTheRequestEvenForTheSameIsu() = runTest {
        val runner = runner(slowStep(RefreshStepKeys.MARKS, 3.hours, 2.seconds))
        val regular = async { runner.run() }
        val requested = async { runner.runRequested(123456, false, setOf(MarkSource.SHEETS), false, request()) }
        runCurrent()
        session.value = SessionState.SignedOut
        session.value = signedIn()
        regular.await()
        assertTrue(requested.await().steps.isEmpty())
        assertEquals(listOf(RefreshStepKeys.MARKS, "settle", "reschedule"), events)
    }

    @Test
    fun requestedWorkIsCancelledOnAccountChangeOrSystemExpiration() = runTest {
        val runner = runner(
            RefreshStep(RefreshStepKeys.SCHEDULE_CHANGES, 2.hours) { awaitCancellation() },
            step(RefreshStepKeys.MARKS),
        )
        for (change in listOf(false, true)) {
            val work = async { runner.runRequested(123456, true, setOf(MarkSource.BARS), false, request()) }
            runCurrent()
            if (change) session.value = signedIn(222222) else work.cancel()
            assertFailsWith<CancellationException> { work.await() }
        }
        assertTrue(events.isEmpty())
        assertNull(stepLog.dueAt(RefreshStepKeys.SCHEDULE_CHANGES))
    }

    @Test
    fun theRequestedDeadlineCoversAllStepsWithoutSchedulingAnotherWake() = runTest {
        val runner = runner(
            RefreshStep(RefreshStepKeys.SCHEDULE_CHANGES, 2.hours) { awaitCancellation() },
            step(RefreshStepKeys.MARKS),
        )

        val report = runner.runRequested(123456, true, setOf(MarkSource.MY_ITMO), false, request())

        assertEquals(BackgroundRunner.DEADLINE, testScheduler.currentTime.milliseconds)
        assertEquals(StepResult.CUT, report.resultOf(RefreshStepKeys.SCHEDULE_CHANGES))
        assertEquals(StepResult.CUT, report.resultOf(RefreshStepKeys.MARKS))
        assertTrue(events.isEmpty())
    }

    private fun runner(
        vararg steps: RefreshStep,
        log: AppLog = RecordingLog(),
    ) = BackgroundRunner(
        steps = steps.toList(),
        stepLog = stepLog,
        reschedule = { events += "reschedule" },
        settle = { events += "settle" },
        sessions = session,
        clock = clock,
        log = log,
    )

    private fun step(key: String, period: Duration = Duration.ZERO, outcome: CheckOutcome = CheckOutcome.DONE) =
        RefreshStep(key, period) {
            events += key
            outcome
        }

    /** A check of [key] that takes [duration] of the runner's time. */
    private fun slowStep(key: String, period: Duration, duration: Duration) = RefreshStep(key, period) {
        delay(duration)
        events += key
        CheckOutcome.DONE
    }

    private class InMemoryStepLog : RefreshStepLog {
        private val due = mutableMapOf<String, Pair<Instant, Int>>()

        override fun dueAt(key: String): Instant? = due[key]?.first

        override fun retries(key: String): Int = due[key]?.second ?: 0

        override fun record(key: String, dueAt: Instant, retries: Int) {
            due[key] = dueAt to retries
        }

        override fun forget(key: String) {
            due.remove(key)
        }

        override fun forgetAll() = due.clear()
    }

    private class RecordingLog : AppLog {
        val warnings = mutableListOf<String>()
        var lastError: Throwable? = null

        override fun info(tag: String, message: String) = Unit

        override fun warn(tag: String, message: String, error: Throwable?) {
            lastError = error
            warnings += message
        }

        override fun error(tag: String, message: String, error: Throwable?) = Unit
    }
}
