package dev.alllexey.itmowidgets.feature.sport.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.WorkerParameters
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.sport.data.push.SportAttemptReportQueue
import dev.alllexey.itmowidgets.feature.sport.data.repository.SportAttemptReportSender
import dev.alllexey.itmowidgets.feature.sport.data.repository.SportAttemptReportSender.Delivery
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.koin.core.Koin
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Delivery of the sport attempt reports (Backend's "Attempt reports"): each report is its own ordinary persistent
 * work, never expedited and outside the `fcm-messages` chain, so it never delays the next push. It waits for a
 * network, is retried with exponential backoff while Backend cannot be reached, and is dropped once it is
 * [MAX_AGE] old, after [MAX_RUNS] runs, or when Backend refuses it. At most [MAX_PENDING] wait at once; a report over
 * that is dropped. Sign-out cancels the waiting ones.
 */
object SportAttemptReportWork {
    internal const val TAG = "sport-attempt-reports"
    internal const val REPORT = "report"
    internal const val MAX_PENDING = 50
    internal const val MAX_RUNS = 20
    internal val MAX_AGE = 2.days

    internal val json = Json { explicitNulls = false }

    /** One report per attempt and lesson: a repeat of a waiting one changes nothing. */
    internal fun uniqueName(report: SportAttemptReportRequest) = "$TAG:${report.attempt}:${report.lessonId}"

    internal fun request(report: SportAttemptReportRequest): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SportAttemptReportWorker>()
            .setInputData(
                Data.Builder().putString(REPORT, json.encodeToString(SportAttemptReportRequest.serializer(), report))
                    .build()
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .addTag(TAG)
            .build()

    internal fun report(input: Data): SportAttemptReportRequest? = try {
        input.getString(REPORT)?.let { json.decodeFromString(SportAttemptReportRequest.serializer(), it) }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }
}

/** Android's [SportAttemptReportQueue]: hands each report to [SportAttemptReportWork]; only a local database write. */
class WorkManagerSportAttemptReportQueue(
    private val context: Context,
    private val diagnostics: AppDiagnostics,
) : SportAttemptReportQueue {

    override suspend fun submit(report: SportAttemptReportRequest) {
        val work = WorkManager.getInstance(context)
        val waiting = work.getWorkInfosFlow(
            WorkQuery.Builder.fromTags(listOf(SportAttemptReportWork.TAG))
                .addStates(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED))
                .build()
        ).first().size
        if (waiting >= SportAttemptReportWork.MAX_PENDING) {
            diagnostics.warn(TAG, "Sport attempt report dropped: $waiting waiting")
            return
        }
        work.enqueueUniqueWork(
            SportAttemptReportWork.uniqueName(report), ExistingWorkPolicy.KEEP, SportAttemptReportWork.request(report)
        )
    }

    private companion object {
        const val TAG = "SportAttemptReport"
    }
}

class SportAttemptReportWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params), KoinComponent {
    private val sender: SportAttemptReportSender by inject()
    private val clock: Clock by inject()

    /** WorkManager can run a worker before `Application.onCreate()` has started Koin. */
    override fun getKoin(): Koin = KoinStarter.ensureStarted(applicationContext)

    override suspend fun doWork(): Result {
        val report = SportAttemptReportWork.report(inputData) ?: return Result.success()
        if (clock.now() - report.finishedAt > SportAttemptReportWork.MAX_AGE) return Result.success()
        return when (sender.send(report)) {
            Delivery.SENT, Delivery.DROPPED -> Result.success()
            Delivery.RETRY ->
                if (runAttemptCount + 1 >= SportAttemptReportWork.MAX_RUNS) Result.success() else Result.retry()
        }
    }
}
