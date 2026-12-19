package dev.alllexey.itmowidgets.core.notification

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.firebase.messaging.RemoteMessage
import dev.alllexey.itmowidgets.app.AndroidCheckPushScheduler
import dev.alllexey.itmowidgets.app.RequestedChecks
import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.work.startWorkerGraph
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import kotlin.time.Clock
import kotlin.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A push's work starts at once on an idle phone and still waits for the previous push of the chain. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FcmWorkTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    /** The test WorkManager is a process-wide singleton: a later test on the real Application must not find it. */
    @After
    fun closeWorkManager() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        WorkManagerImpl.setDelegate(null)
    }

    @Test
    fun `from API 31 a push is expedited and falls back to ordinary work out of quota`() {
        val spec = FcmWork.messageRequest(PAYLOAD, 100001, RECEIVED, sdkInt = Build.VERSION_CODES.S).workSpec

        assertTrue(spec.expedited)
        assertEquals(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST, spec.outOfQuotaPolicy)
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
    }

    @Test
    fun `below API 31 a push is ordinary work, never a foreground service`() {
        val spec = FcmWork.messageRequest(PAYLOAD, 100001, RECEIVED, sdkInt = Build.VERSION_CODES.R).workSpec

        assertFalse(spec.expedited)
        assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
    }

    @Test
    fun `the work carries the payload, the recipient and the time Firebase handed the message over`() {
        val input = FcmWork.messageRequest(PAYLOAD, 100001, RECEIVED, sdkInt = Build.VERSION_CODES.S).workSpec.input

        assertEquals(PAYLOAD, input.getString(FcmWork.PAYLOAD))
        assertEquals(100001, input.getInt(FcmWork.RECIPIENT, 0))
        assertEquals(RECEIVED, FcmWork.receivedAt(input))
        assertNull(FcmWork.receivedAt(Data.EMPTY))
    }

    @Test
    fun `expedited pushes still queue behind each other in the one chain`() {
        val context = startWorkerGraph(module { })
        WorkManagerTestInitHelper.initializeTestWorkManager(context)

        FcmWork.receive(context, PAYLOAD, 100001, RECEIVED)
        FcmWork.receive(context, PAYLOAD, 100001, RECEIVED)

        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(FcmWork.MESSAGES).get()
        // The network constraint is unmet in the test, so the first waits enqueued and the second is blocked on it.
        assertEquals(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED), infos.map { it.state }.sorted())
    }

    @Test
    fun `the service stamps the message with the Koin clock when Firebase hands it over`() {
        val context = startWorkerGraph(
            module {
                single<Clock> { FixedClock(RECEIVED) }
                single<AppLog> { SilentLog }
            }
        )
        val inputs = mutableListOf<Data>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, capturingConfiguration(inputs))
        val service = Robolectric.buildService(MyFirebaseMessagingService::class.java).create().get()

        service.onMessageReceived(
            RemoteMessage.Builder("test").setData(mapOf("data" to PAYLOAD, "recipient_isu" to "100001")).build()
        )

        val info = WorkManager.getInstance(context).getWorkInfosForUniqueWork(FcmWork.MESSAGES).get().single()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(info.id)
        assertEquals(RECEIVED, FcmWork.receivedAt(inputs.single()))
    }

    @Test
    fun aHintOnlyQueuesItsLocalChecksAndRemainingTimeOutsideTheBookingQueue() {
        val context = startWorkerGraph(module {
            single<Clock> { FixedClock(RECEIVED) }
            single<AppLog> { SilentLog }
            single<CheckPushScheduler> { AndroidCheckPushScheduler(get()) }
        })
        val inputs = mutableListOf<Data>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, capturingConfiguration(inputs))
        val service = Robolectric.buildService(MyFirebaseMessagingService::class.java).create().get()
        fun send(age: Long, ttl: Int, kinds: String = """["sheets","qr","sheets"]""") {
            service.onMessageReceived(RemoteMessage(Bundle().apply {
                putLong("google.sent_time", RECEIVED.toEpochMilliseconds() - age)
                putInt("google.ttl", ttl)
                putString("data", """{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":$kinds}}""")
                putString("recipient_isu", "100001")
            }))
        }
        send(1000, 60, """["schedule","new"]""")
        send(1000, 60, "[]")
        send(1000, 60, """["qr","qr","qr","qr","qr","qr"]""")
        send(-1, 60)
        send(0, 0)
        send(300_000, 3600)
        send(60_000, 60)
        send(58_000, 60)
        val manager = WorkManager.getInstance(context)
        assertTrue(manager.getWorkInfosForUniqueWork(FcmWork.MESSAGES).get().isEmpty())
        val info = manager.getWorkInfosForUniqueWork(RequestedChecks.CHAIN).get().single()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(info.id)
        val input = inputs.single()
        assertNull(input.getString(FcmWork.PAYLOAD))
        assertEquals(100001, input.getInt(FcmWork.RECIPIENT, 0))
        assertEquals(RECEIVED, FcmWork.receivedAt(input))
        assertEquals(STARTED.toEpochMilliseconds(), input.getLong(RequestedChecks.EXPIRES_AT, 0L))
        assertEquals(listOf("SHEETS"), input.getStringArray(RequestedChecks.MARKS)?.toList())
        assertTrue(input.getBoolean(RequestedChecks.PASS, false))
        assertFalse(input.getBoolean(RequestedChecks.SCHEDULE, true))
    }

    @Test
    fun `the service carries a sport push's attempt key and FCM priorities into the work`() {
        val context = startWorkerGraph(
            module {
                single<Clock> { FixedClock(RECEIVED) }
                single<AppLog> { SilentLog }
            }
        )
        val inputs = mutableListOf<Data>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, capturingConfiguration(inputs))
        val service = Robolectric.buildService(MyFirebaseMessagingService::class.java).create().get()
        val data = mapOf("data" to PAYLOAD, "recipient_isu" to "100001", "attempt" to "sport-free:42:3")

        service.onMessageReceived(RemoteMessage.Builder("test").setData(data).build())

        val info = WorkManager.getInstance(context).getWorkInfosForUniqueWork(FcmWork.MESSAGES).get().single()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(info.id)
        val receipt = FcmWork.receipt(inputs.single(), STARTED)
        assertEquals("sport-free:42:3", receipt.attempt)
        assertEquals(RECEIVED, receipt.receivedAt)
        assertEquals(STARTED, receipt.startedAt)
        // A message built without a priority reads as FCM's unknown one.
        assertEquals(PushPriority.UNKNOWN, receipt.priority)
        assertEquals(PushPriority.UNKNOWN, receipt.originalPriority)
    }

    @Test
    fun `priorities are Firebase's or unknown, and a key Backend never issues is not kept`() {
        assertEquals(PushPriority.HIGH, pushPriorityOf(RemoteMessage.PRIORITY_HIGH))
        assertEquals(PushPriority.NORMAL, pushPriorityOf(RemoteMessage.PRIORITY_NORMAL))
        assertEquals(PushPriority.UNKNOWN, pushPriorityOf(RemoteMessage.PRIORITY_UNKNOWN))
        assertEquals(PushPriority.UNKNOWN, pushPriorityOf(7))

        val input = FcmWork.messageRequest(PAYLOAD, 100001, RECEIVED, "x".repeat(65), PushPriority.HIGH, null)
            .workSpec.input
        assertEquals(
            PushReceipt(attempt = null, receivedAt = RECEIVED, startedAt = STARTED, priority = PushPriority.HIGH),
            FcmWork.receipt(input, STARTED),
        )
        assertEquals(PushReceipt(null, null, STARTED), FcmWork.receipt(Data.EMPTY, STARTED))
    }

    /** Runs every work as a no-op that records its input, synchronously as the test WorkManager does. */
    private fun capturingConfiguration(inputs: MutableList<Data>) = Configuration.Builder()
        .setExecutor(SynchronousExecutor())
        .setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(context: Context, className: String, params: WorkerParameters) =
                object : Worker(context, params) {
                    override fun doWork(): Result {
                        inputs += inputData
                        return Result.success()
                    }
                }
        })
        .build()

    private class FixedClock(private val at: Instant) : Clock {
        override fun now() = at
    }

    private object SilentLog : AppLog {
        override fun info(tag: String, message: String) = Unit
        override fun warn(tag: String, message: String, error: Throwable?) = Unit
        override fun error(tag: String, message: String, error: Throwable?) = Unit
    }

    private companion object {
        const val PAYLOAD = """{"type":"known","payload":{}}"""
        val RECEIVED = Instant.fromEpochMilliseconds(1_764_536_400_000)
        val STARTED = Instant.fromEpochMilliseconds(1_764_536_402_000)
    }
}
