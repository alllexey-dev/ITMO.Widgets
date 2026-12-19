package dev.alllexey.itmowidgets.app

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppLog
import dev.alllexey.itmowidgets.core.notification.CheckPush
import dev.alllexey.itmowidgets.core.notification.CheckPushScheduler
import dev.alllexey.itmowidgets.core.notification.FcmDeliveryGuard
import dev.alllexey.itmowidgets.core.notification.FcmWork
import dev.alllexey.itmowidgets.core.schedule.CalendarSync
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import dev.alllexey.itmowidgets.feature.qr.ui.widget.QrCodeWidgetProvider
import dev.alllexey.itmowidgets.feature.qr.work.QrWidgetWork
import dev.alllexey.itmowidgets.feature.recordbook.data.marks.MarksCheck
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.MarkSource
import dev.alllexey.itmowidgets.feature.schedule.data.changes.ScheduleChangesCheck
import dev.alllexey.itmowidgets.feature.schedule.work.ScheduleWidgetWork
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class AndroidCheckPushScheduler(private val context: Context) : CheckPushScheduler {
    override fun enqueue(push: CheckPush) {
        RequestedChecks(
            push.schedule, push.markSources(MarkSource.MY_ITMO, MarkSource.BARS, MarkSource.SHEETS), push.qr,
        ).enqueue(context, push.recipientIsu, push.receivedAt, push.expiresAt)
    }
}

/** A local selection, never a copy of the message, lesson, mark, sheet selector or pass. */
internal data class RequestedChecks(val schedule: Boolean, val marks: Set<MarkSource>, val qr: Boolean) {
    val empty: Boolean get() = !schedule && marks.isEmpty() && !qr

    fun enqueue(context: Context, recipientIsu: Int, receivedAt: Instant, expiresAt: Instant) {
        if (recipientIsu <= 0 || empty) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            CHAIN, ExistingWorkPolicy.APPEND_OR_REPLACE, work(recipientIsu, receivedAt, expiresAt),
        )
    }

    internal fun work(
        recipientIsu: Int,
        receivedAt: Instant,
        expiresAt: Instant,
        api: Int = Build.VERSION.SDK_INT,
    ): OneTimeWorkRequest {
        val request = OneTimeWorkRequestBuilder<RequestedChecksWorker>()
            .setInputData(workDataOf(
                FcmWork.RECIPIENT to recipientIsu,
                FcmWork.RECEIVED_AT to receivedAt.toEpochMilliseconds(),
                EXPIRES_AT to expiresAt.toEpochMilliseconds(),
                SCHEDULE to schedule,
                MARKS to marks.map { it.name }.toTypedArray(),
                PASS to qr,
            ))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(FcmWork.TAG)
        if (api >= Build.VERSION_CODES.S) request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        return request.build()
    }

    companion object {
        const val CHAIN = "requested-checks"
        const val EXPIRES_AT = "expires_at_ms"
        const val SCHEDULE = "schedule"
        const val MARKS = "marks"
        const val PASS = "pass"
    }
}

/** The app composes feature actions here. No feature imports the work of another feature. */
internal interface CheckActions {
    fun widgets()
    suspend fun calendar()
    suspend fun schedule()
    suspend fun marks(sources: Set<MarkSource>)
    suspend fun pass()
}

/** Independent of the booking queue. Sign-out cancels both queues using the same processing tag. */
class RequestedChecksWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val recipient = inputData.getInt(FcmWork.RECIPIENT, 0)
        val received = FcmWork.receivedAt(inputData) ?: return Result.success()
        val expires = Instant.fromEpochMilliseconds(inputData.getLong(RequestedChecks.EXPIRES_AT, 0L))
        if (expires <= received || expires > received + CheckPush.MAX_TTL_SECONDS.seconds) return Result.success()
        val marks = inputData.getStringArray(RequestedChecks.MARKS)?.map { raw ->
            MarkSource.entries.firstOrNull { it.name == raw } ?: return Result.success()
        }?.toSet() ?: return Result.success()
        val request = RequestedChecks(
            inputData.getBoolean(RequestedChecks.SCHEDULE, false), marks, inputData.getBoolean(RequestedChecks.PASS, false),
        )
        if (recipient <= 0 || request.empty) return Result.success()
        val graph = KoinStarter.ensureStarted(applicationContext)
        val clock = graph.get<Clock>()
        val sessions = graph.get<SessionRepository>().state
        val start = sessions.value
        // A worker can start before the shell. Do not initialize the UI session or trigger device registration.
        if (start != SessionState.Initializing &&
            (start !is SessionState.SignedIn || start.demo || start.user?.isu != recipient)
        ) return Result.success()

        // The shell can finish reading the very same account while a cold worker is running.
        // Both the session observer and step gates can see this transition first. Bind once;
        // every later change, even to another session of that ISU, invalidates the batch.
        val bound = AtomicReference(start)
        fun sameSession(state: SessionState): Boolean {
            if (state is SessionState.SignedIn && !state.demo && state.user?.isu == recipient) {
                bound.compareAndSet(SessionState.Initializing, state)
            }
            return bound.get() === state
        }

        suspend fun allowed(): Boolean {
            currentCoroutineContext().ensureActive()
            val now = clock.now()
            if (now < received || now >= expires || graph.get<DemoMode>().isActive()) return false
            val enabled = graph.get<BackendGate>().mayCallBackend()
            val current = graph.get<CurrentUserProvider>().getCurrentUser()?.isu
            currentCoroutineContext().ensureActive()
            return FcmDeliveryGuard.canDeliver(
                recipient, current, graph.get<SessionTokenStore>().hasRefreshToken(), enabled,
            ) && sameSession(sessions.value) && clock.now() < expires
        }

        if (!allowed()) return Result.success()
        val actions = graph.get<CheckActions>()
        suspend fun runStep(action: suspend () -> Unit) {
            if (!allowed()) return
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Never log a private response. Another selected source can still make progress.
                graph.get<AppLog>().warn("RequestedChecks", "Check failed")
            }
        }

        withTimeoutOrNull(expires - clock.now()) {
            val work = launch(start = CoroutineStart.LAZY) {
                if (request.qr) runStep(actions::pass)
                if (request.schedule) {
                    runStep { actions.widgets() }
                    runStep(actions::calendar)
                    runStep(actions::schedule)
                }
                if (request.marks.isNotEmpty()) runStep { actions.marks(request.marks) }
            }
            val changed = launch(start = CoroutineStart.UNDISPATCHED) {
                sessions.first { !sameSession(it) }
                work.cancel()
            }
            try {
                work.join()
            } finally {
                changed.cancel()
            }
        }
        // A hint does not own rescheduling. The regular periodic jobs are the fallback.
        return Result.success()
    }
}

internal class AndroidCheckActions(
    private val context: Context,
    private val sync: CalendarSync,
    private val changes: ScheduleChangesCheck,
    private val grades: MarksCheck,
    private val qr: QrCodeRepository,
) : CheckActions {
    override fun widgets() = ScheduleWidgetWork.enqueueUpdate(context, force = true)

    override suspend fun calendar() = sync.requestSync()

    override suspend fun schedule() {
        changes.run()
    }

    override suspend fun marks(sources: Set<MarkSource>) {
        grades.run(sources)
    }

    override suspend fun pass() {
        // The widget worker already forces a refresh. Never fetch the same code twice.
        if (QrCodeWidgetProvider.widgetIds(context).isEmpty()) qr.refreshQrHex(force = true)
        else QrWidgetWork.enqueueUpdate(context, force = true)
    }
}
