package dev.alllexey.itmowidgets.core.notification

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.alllexey.itmowidgets.client.sport.model.PushPriority
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.di.KoinStarter
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import org.koin.core.Koin
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Persistent work owns network processing beyond Firebase's short callback lifetime. */
object FcmWork {
    internal const val TAG = "fcm-processing"
    internal const val PAYLOAD = "payload"
    internal const val RECIPIENT = "recipient_isu"
    internal const val RECEIVED_AT = "received_at_ms"
    internal const val ATTEMPT = "attempt"
    internal const val PRIORITY = "priority"
    internal const val ORIGINAL_PRIORITY = "original_priority"
    internal const val MESSAGES = "fcm-messages"

    /** KEEP: every process start calls this, and a waiting sync reads the current token when it runs anyway. */
    fun syncToken(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork("fcm-token-sync", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<FcmTokenWorker>().build())
    }

    /**
     * One push becomes one link of the serialized `fcm-messages` chain, so two pushes never book concurrently and
     * a booking outlives Firebase's short callback. [receivedAt] is the device time Firebase handed the message over;
     * [attempt] is a sport queue push's attempt key and [priority] and [originalPriority] the FCM priorities it
     * arrived and was sent with, all three for the attempt report.
     */
    fun receive(
        context: Context,
        json: String,
        recipientIsu: Int,
        receivedAt: Instant,
        attempt: String? = null,
        priority: PushPriority? = null,
        originalPriority: PushPriority? = null,
    ) {
        if (json.toByteArray(Charsets.UTF_8).size > FcmPayloadDispatcher.MAX_PAYLOAD_BYTES) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            MESSAGES, ExistingWorkPolicy.APPEND_OR_REPLACE,
            messageRequest(json, recipientIsu, receivedAt, attempt, priority, originalPriority)
        )
    }

    /**
     * Expedited from API 31: an expedited job starts at once and keeps running in Doze and in any standby bucket.
     * Ordinary work runs in Doze only while the short temporary allowlist of a high-priority push lasts, and
     * JobScheduler stops it when that ends, so a slow booking at night waited for the phone to wake. Out of quota
     * it runs as ordinary work rather than being dropped. Below API 31 WorkManager would run expedited work as a
     * foreground service, which the app does not declare (`scripts/check-play-policy.sh`), so there it stays
     * ordinary work.
     */
    internal fun messageRequest(
        json: String,
        recipientIsu: Int,
        receivedAt: Instant,
        attempt: String? = null,
        priority: PushPriority? = null,
        originalPriority: PushPriority? = null,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): OneTimeWorkRequest {
        val builder = OneTimeWorkRequestBuilder<FcmMessageWorker>()
            .setInputData(
                Data.Builder()
                    .putString(PAYLOAD, json)
                    .putInt(RECIPIENT, recipientIsu)
                    .putLong(RECEIVED_AT, receivedAt.toEpochMilliseconds())
                    .putString(ATTEMPT, attempt?.takeIf { it.length in 1..SportAttemptReportRequest.MAX_ATTEMPT_LENGTH })
                    .putString(PRIORITY, priority?.name)
                    .putString(ORIGINAL_PRIORITY, originalPriority?.name)
                    .build()
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG)
        if (sdkInt >= Build.VERSION_CODES.S) builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        return builder.build()
    }

    /** When Firebase handed the message of [input] over; null for work enqueued before the field existed. */
    internal fun receivedAt(input: Data): Instant? =
        input.getLong(RECEIVED_AT, 0L).takeIf { it > 0L }?.let(Instant::fromEpochMilliseconds)

    /**
     * What the work of [input] knows about its push for the attempt report; [startedAt] is when the work began. Work
     * enqueued by an older build has no attempt key and so reports nothing.
     */
    internal fun receipt(input: Data, startedAt: Instant) = PushReceipt(
        attempt = input.getString(ATTEMPT),
        receivedAt = receivedAt(input),
        startedAt = startedAt,
        priority = input.getString(PRIORITY)?.let { name -> PushPriority.entries.firstOrNull { it.name == name } },
        originalPriority = input.getString(ORIGINAL_PRIORITY)
            ?.let { name -> PushPriority.entries.firstOrNull { it.name == name } },
    )

    fun cancelMessages(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }
}

class FcmMessageWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val currentUser: CurrentUserProvider by inject()
    private val sessionTokens: SessionTokenStore by inject()
    private val backendGate: BackendGate by inject()
    private val dispatcher: FcmPayloadDispatcher by inject()
    private val clock: Clock by inject()

    /** WorkManager can run a worker before `Application.onCreate()` has started Koin. */
    override fun getKoin(): Koin = KoinStarter.ensureStarted(applicationContext)

    override suspend fun doWork(): Result {
        val startedAt = clock.now()
        // A push for another account, signed out or without the opt-in is dropped unreported: the device has no
        // right or no credentials to tell Backend about it.
        if (!FcmDeliveryGuard.canDeliver(
                inputData.getInt(FcmWork.RECIPIENT, 0), currentUser.getCurrentUser()?.isu,
                sessionTokens.hasRefreshToken(),
                backendGate.isOptedIn()
            )
        ) return Result.success()
        val json = inputData.getString(FcmWork.PAYLOAD) ?: return Result.success()
        dispatcher.dispatch(json, FcmWork.receipt(inputData, startedAt))
        // Booking retries are reserved by Backend, never blindly replay a complete push.
        return Result.success()
    }
}

class FcmTokenWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val tokenSync: FcmTokenSync by inject()

    /** WorkManager can run a worker before `Application.onCreate()` has started Koin. */
    override fun getKoin(): Koin = KoinStarter.ensureStarted(applicationContext)

    override suspend fun doWork(): Result {
        return try {
            tokenSync.sync()
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
