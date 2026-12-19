package dev.alllexey.itmowidgets.app

import android.app.Application
import android.content.Context
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.WorkManagerTestInitHelper
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.notification.FcmWork
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.RecordingAppLog
import dev.alllexey.itmowidgets.core.work.buildWorker
import dev.alllexey.itmowidgets.core.work.startWorkerGraph
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSource
import dev.alllexey.itmowidgets.testkit.FakeClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RequestedChecksTest {
    @get:Rule val stopKoin = StopKoinRule()
    private val now = Instant.parse("2026-10-10T09:00:00Z")
    private val clock = FakeClock(now)
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(optedIn = true, demo = demo)
    private val tokens = FakeSessionTokenStore()
    private var user = CurrentUser(123456, "Synthetic", null)
    private val session = FakeSessionRepository(SessionState.SignedIn(user))
    private val events = mutableListOf<String>()
    private val log = RecordingAppLog()
    private val sheet = RequestedChecks(false, setOf(MarkSource.SHEETS), false)
    private val everything = RequestedChecks(true, MarkSource.entries.toSet(), true)

    @After
    fun closeWorkManager() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        WorkManagerImpl.setDelegate(null)
    }

    private fun graph(refreshPass: suspend () -> Unit = { events += "pass" }) = startWorkerGraph(module {
        single<Clock> { clock }
        single<SessionTokenStore> { tokens }
        single<SessionRepository> { session }
        single<DemoMode> { demo }
        single<BackendGate> { gate }
        single<AppLog> { log }
        single<CurrentUserProvider> {
            object : CurrentUserProvider {
                override suspend fun getCurrentUser() = user
            }
        }
        single<CheckActions> {
            object : CheckActions {
                override fun widgets() { events += "widgets" }
                override suspend fun calendar() { events += "calendar" }
                override suspend fun schedule() { events += "schedule" }
                override suspend fun marks(sources: Set<MarkSource>) { events += sources.joinToString() }
                override suspend fun pass() = refreshPass()
            }
        }
    })

    private suspend fun Context.run(request: RequestedChecks, isu: Int = 123456) {
        val input = request.work(isu, now).workSpec.input
        assertEquals(Result.success(), buildWorker<RequestedChecksWorker>(this, input).doWork())
    }

    @Test
    fun independentWorkIsExpeditedOnlyFromApi31AndNeverStoresThePayload() {
        val job = sheet.work(123456, now, api = 31)
        assertTrue(job.workSpec.expedited)
        assertEquals(NetworkType.CONNECTED, job.workSpec.constraints.requiredNetworkType)
        assertEquals(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST, job.workSpec.outOfQuotaPolicy)
        assertFalse(sheet.work(123456, now, api = 30).workSpec.expedited)
        assertTrue(FcmWork.TAG in job.tags)
        assertEquals(
            setOf(FcmWork.RECIPIENT, FcmWork.RECEIVED_AT, RequestedChecks.SCHEDULE, RequestedChecks.MARKS, RequestedChecks.PASS),
            job.workSpec.input.keyValueMap.keys,
        )
    }

    @Test
    fun aSlowCheckNeverQueuesABookingBehindItAndSignOutCancelsBoth() {
        val context = graph()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        sheet.enqueue(context, 123456, now)
        RequestedChecks(false, emptySet(), false).enqueue(context, 123456, now)
        everything.enqueue(context, 0, now)
        FcmWork.receive(context, "{}", 123456, now)
        val work = WorkManager.getInstance(context)
        fun status(chain: String) = work.getWorkInfosForUniqueWork(chain).get().single().state
        assertEquals(WorkInfo.State.ENQUEUED, status(RequestedChecks.CHAIN))
        assertEquals(WorkInfo.State.ENQUEUED, status(FcmWork.MESSAGES))
        FcmWork.cancelMessages(context)
        assertEquals(WorkInfo.State.CANCELLED, status(RequestedChecks.CHAIN))
        assertEquals(WorkInfo.State.CANCELLED, status(FcmWork.MESSAGES))
    }

    @Test
    fun aColdProcessUsesTheCurrentOwnerWithoutRegisteringADevice() = runTest {
        val context = graph()
        session.mutableState.value = SessionState.Initializing
        context.run(sheet)
        context.run(RequestedChecks(true, emptySet(), false))
        context.run(RequestedChecks(false, emptySet(), true))
        assertEquals(listOf("SHEETS", "widgets", "calendar", "schedule", "pass"), events)
        assertEquals(0, session.initializeCalls)
    }

    @Test
    fun neverRunsForAnExpiredRequestForeignAccountDemoOrDisabledServices() = runTest {
        val context = graph()
        context.run(everything, 999999)
        tokens.signedIn = false
        context.run(everything)
        tokens.signedIn = true
        gate.optedIn.value = false
        context.run(everything)
        gate.optedIn.value = true
        demo.active.value = true
        context.run(everything)
        demo.active.value = false
        user = user.copy(isu = 999999)
        context.run(everything)
        user = user.copy(isu = 123456)
        session.mutableState.value = SessionState.SigningOut
        context.run(everything)
        session.mutableState.value = SessionState.SignedIn(user)
        clock.advanceBy(5.minutes)
        context.run(everything)
        assertTrue(events.isEmpty())
    }

    @Test
    fun checkingOneSourceCannotPreventAnotherOrExposeItsPrivateError() = runTest {
        val context = graph { error("private input") }
        context.run(everything)
        assertEquals(listOf("widgets", "calendar", "schedule", "MY_ITMO, BARS, SHEETS"), events)
        assertFalse("private input" in log.lines.single())
    }

    @Test
    fun revokingAccessBetweenStepsSkipsTheRestOfTheBatch() = runTest {
        val context = graph { gate.optedIn.value = false }
        context.run(everything)
        assertTrue(events.isEmpty())
    }

    @Test
    fun aColdWorkerKeepsRunningWhenTheSameAccountInitializes() = runTest {
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val context = graph {
            entered.complete(Unit)
            resume.await()
            events += "pass"
        }
        session.mutableState.value = SessionState.Initializing
        val job = async { context.run(everything) }
        entered.await()
        session.mutableState.value = SessionState.SignedIn(user)
        resume.complete(Unit)
        job.await()
        assertEquals(listOf("pass", "widgets", "calendar", "schedule", "MY_ITMO, BARS, SHEETS"), events)
    }

    @Test
    fun aColdWorkerBindsOnlyOnceAndNeverFollowsAnotherLogin() = runTest {
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val context = graph {
            entered.complete(Unit)
            resume.await()
            events += "pass"
        }
        session.mutableState.value = SessionState.Initializing
        val job = async { context.run(everything) }
        entered.await()
        session.mutableState.value = SessionState.SignedIn(user)
        yield()
        session.mutableState.value = SessionState.SignedIn(CurrentUser(123456, "Second session", null))
        resume.complete(Unit)
        job.await()
        assertTrue(events.isEmpty())
    }

    @Test
    fun aColdWorkerDoesNotAdoptAnotherOwnerOrDemo() = runTest {
        val context = graph {
            session.mutableState.value = SessionState.SignedIn(CurrentUser(654321, "Other", null))
        }
        session.mutableState.value = SessionState.Initializing
        context.run(everything)
        assertTrue(events.isEmpty())
        session.mutableState.value = SessionState.Initializing
        gate.beforeAnswer = { session.mutableState.value = SessionState.SignedIn(user, demo = true) }
        context.run(everything)
        assertTrue(events.isEmpty())
    }

    @Test
    fun theOptInIsRecheckedAfterColdStart() = runTest {
        val context = graph {
            session.mutableState.value = SessionState.SignedIn(user)
            gate.optedIn.value = false
        }
        session.mutableState.value = SessionState.Initializing
        context.run(everything)
        assertTrue(events.isEmpty())
    }

    @Test
    fun aSessionChangeInterruptsASuspendedActionAndDropsAllOtherSources() = runTest {
        val entered = CompletableDeferred<Unit>()
        val context = graph {
            entered.complete(Unit)
            awaitCancellation()
        }
        val job = async { context.run(everything) }
        entered.await()
        session.mutableState.value = SessionState.SignedOut
        job.await()
        assertTrue(events.isEmpty())
    }
}
