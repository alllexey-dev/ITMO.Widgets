package dev.alllexey.itmowidgets.feature.sport.work

import android.app.Application
import androidx.work.BackoffPolicy
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.WorkManagerTestInitHelper
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.sport.SportApi
import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.notification.FcmWork
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.core.work.buildWorker
import dev.alllexey.itmowidgets.core.work.startWorkerGraph
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.sport.data.repository.SportAttemptReportSender
import dev.alllexey.itmowidgets.testkit.FakeClock
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The attempt reports' own delivery: ordinary work with a network constraint outside the push chain, one per attempt
 * and lesson, at most [SportAttemptReportWork.MAX_PENDING] waiting, retried while Backend is out of reach and dropped
 * when too old, after the last run or when Backend refuses it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SportAttemptReportWorkTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    /** The test WorkManager is a process-wide singleton: a later test on the real Application must not find it. */
    @After
    fun closeWorkManager() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        WorkManagerImpl.setDelegate(null)
    }

    @Test
    fun `a report is ordinary work that waits for a network and backs off`() {
        val spec = SportAttemptReportWork.request(REPORT).workSpec

        assertFalse(spec.expedited)
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(TimeUnit.MINUTES.toMillis(1), spec.backoffDelayDuration)
        assertEquals(REPORT, SportAttemptReportWork.report(spec.input))
    }

    @Test
    fun `reports never join the push chain, so a waiting one cannot delay the next push`() = runTest {
        val context = startWorkerGraph(module { })
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val queue = WorkManagerSportAttemptReportQueue(context, RecordingDiagnostics())

        queue.submit(REPORT)
        FcmWork.receive(context, """{"type":"known","payload":{}}""", 100001, NOW)

        val work = WorkManager.getInstance(context)
        // The network constraint is unmet in the test: the push waits enqueued, not blocked behind the report.
        assertEquals(listOf(WorkInfo.State.ENQUEUED), work.getWorkInfosForUniqueWork(FcmWork.MESSAGES).get().map { it.state })
        assertEquals(1, work.getWorkInfosByTag(SportAttemptReportWork.TAG).get().size)
    }

    @Test
    fun `one report per attempt and lesson, at most fifty waiting`() = runTest {
        val context = startWorkerGraph(module { })
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val diagnostics = RecordingDiagnostics()
        val queue = WorkManagerSportAttemptReportQueue(context, diagnostics)

        queue.submit(REPORT)
        queue.submit(REPORT.copy(outcome = SportAttemptOutcome.BOOKED))
        for (lesson in 1L..60L) queue.submit(REPORT.copy(attempt = "sport-free:1:$lesson", lessonId = lesson))

        val waiting = WorkManager.getInstance(context).getWorkInfosByTag(SportAttemptReportWork.TAG).get()
        assertEquals(SportAttemptReportWork.MAX_PENDING, waiting.size)
        assertTrue(diagnostics.messages.any { "dropped" in it })
    }

    @Test
    fun `a stored or refused report is done, an unreachable Backend is tried again until the last run`() = runTest {
        val api = FakeSportApi()
        val context = startWorkerGraph(graph(api))
        val input = SportAttemptReportWork.request(REPORT).workSpec.input

        assertEquals(Result.success(), buildWorker<SportAttemptReportWorker>(context, input).doWork())
        assertEquals(listOf(REPORT), api.sent)

        api.failure = BackendException.NotFound("not_found")
        assertEquals(Result.success(), buildWorker<SportAttemptReportWorker>(context, input).doWork())
        api.failure = BackendException.Http(400, "invalid_request_data")
        assertEquals(Result.success(), buildWorker<SportAttemptReportWorker>(context, input).doWork())

        for (failure in listOf(
            BackendException.Transport(IOException("Synthetic offline")),
            BackendException.Http(503, null),
            BackendException.Unauthorized(),
        )) {
            api.failure = failure
            assertEquals(Result.retry(), buildWorker<SportAttemptReportWorker>(context, input).doWork())
        }
        val last = SportAttemptReportWork.MAX_RUNS - 1
        assertEquals(Result.success(), buildWorker<SportAttemptReportWorker>(context, input, runAttemptCount = last).doWork())
    }

    @Test
    fun `a report older than two days is dropped unsent`() = runTest {
        val api = FakeSportApi()
        val old = REPORT.copy(finishedAt = NOW - 49.hours)
        val context = startWorkerGraph(graph(api))

        val result = buildWorker<SportAttemptReportWorker>(context, SportAttemptReportWork.request(old).workSpec.input).doWork()

        assertEquals(Result.success(), result)
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun `the demo and a missing opt-in drop a waiting report unsent`() = runTest {
        for ((optedIn, demo) in listOf(false to false, true to true)) {
            val api = FakeSportApi()
            val context = startWorkerGraph(graph(api, optedIn = optedIn, demo = demo))
            val input = SportAttemptReportWork.request(REPORT).workSpec.input

            assertEquals(Result.success(), buildWorker<SportAttemptReportWorker>(context, input).doWork())
            assertTrue(api.sent.isEmpty())
            org.koin.core.context.stopKoin()
        }
    }

    private fun graph(api: FakeSportApi, optedIn: Boolean = true, demo: Boolean = false) = module {
        val demoMode = FakeDemoMode().apply { active.value = demo }
        single<Clock> { FakeClock(NOW) }
        single<AppDiagnostics> { RecordingDiagnostics() }
        single {
            SportAttemptReportSender(
                api.proxy, FakeBackendGate(optedIn = optedIn, demo = demoMode), demoMode, RecordingDiagnostics()
            )
        }
    }

    /** `SportApi` answering only `reportSportAttempt`: it records the report, or throws [failure]. */
    private class FakeSportApi {
        val sent = mutableListOf<SportAttemptReportRequest>()
        var failure: Exception? = null

        val proxy: SportApi = Proxy.newProxyInstance(
            SportApi::class.java.classLoader, arrayOf(SportApi::class.java)
        ) { _, method, args ->
            check(method.name == "reportSportAttempt") { "unexpected ${method.name}" }
            failure?.let { throw it }
            sent += args!![0] as SportAttemptReportRequest
            Unit
        } as SportApi
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-10-07T06:05:00Z")
        val REPORT = SportAttemptReportRequest(
            attempt = "sport-free:11:3",
            lessonId = 9001,
            outcome = SportAttemptOutcome.FAILED,
            reason = "network",
            receivedAt = Instant.parse("2026-10-07T06:00:01Z"),
            startedAt = Instant.parse("2026-10-07T06:04:30Z"),
            finishedAt = Instant.parse("2026-10-07T06:04:45Z"),
            priority = PushPriority.NORMAL,
            originalPriority = PushPriority.HIGH,
        )
    }
}
