package dev.alllexey.itmowidgets.feature.sport.data.push

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmoapi.myitmo.sport.SportSignResult
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.push.FcmDecoder
import dev.alllexey.itmowidgets.client.sport.SportApi
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptOutcome
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReasons
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.client.sport.model.SportLessonDto
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.notification.PushReceipt
import dev.alllexey.itmowidgets.core.schedule.ScheduleWidgetRefreshRequester
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.sport.PendingSportBooking.QueueKind
import dev.alllexey.itmowidgets.core.sport.PendingSportBookingsRepository
import dev.alllexey.itmowidgets.feature.sport.data.bell.SportResultLog
import dev.alllexey.itmowidgets.feature.sport.domain.repository.SportBookingRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The booking decision of a free or auto queue push, the same on every platform: Android's FCM handler
 * (`SportSignPushHandler`) and the iOS notification service call it with the payload and show what [book] reports.
 *
 * Each lesson is decoded on its own and skipped when malformed, unnamed, repeated or already ended (by the wall
 * clock), then booked on MyITMO. A booking is reported, marked satisfied on Backend and refreshes the schedule widgets;
 * MyITMO's refusal is reported and cancels the queue entry; both go to the bell's [SportResultLog]; a full lesson stays queued; any other failure is retried
 * by Backend later. Afterwards the bookings and the pending queues refresh. The demo session and a missing opt-in
 * book nothing.
 *
 * MyITMO refuses a repeated sign-up like any other (the day's lesson, the same time), so a refusal is checked against
 * the personal calendar first: a lesson already there was booked by another device of the account or by the student,
 * and is marked satisfied without a notice. When the calendar cannot be read the refusal decides nothing and Backend
 * retries.
 *
 * A push with Backend's attempt key ([PushReceipt.attempt]) also leaves one attempt report per lesson in the given
 * [SportAttemptReportQueue] once its outcome is known: BOOKED, REJECTED and FULL by MyITMO's answer, FAILED with the
 * reason of a missing answer ([failureReason]), SKIPPED for an ended (`lesson_ended`) or malformed (`malformed`) lesson
 * and for a refused one that is booked already (`already_booked`).
 * A lesson without a usable id, a repeated one and a booking the opt-in stopped midway leave none. Submitting never
 * delays the booking's own calls and a failure of it is only logged.
 */
class SportSignPushBooker(
    private val myItmo: MyItmoClient,
    private val dispatchers: AppDispatchers,
    private val api: SportApi,
    private val bookings: SportBookingRepository,
    private val pending: PendingSportBookingsRepository,
    private val widgets: ScheduleWidgetRefreshRequester,
    private val clock: Clock,
    private val diagnostics: AppDiagnostics,
    private val backend: BackendGate,
    private val demo: DemoMode,
    private val results: SportResultLog
) {

    /**
     * Books the lessons of [payload], a push of the [queue]'s type, and hands each booking or refusal to [report];
     * a failing [report] never undoes the booking. With [receipt]'s attempt key each lesson's attempt report goes to
     * [attempts].
     */
    suspend fun book(
        queue: QueueKind,
        payload: JsonElement,
        receipt: PushReceipt = PushReceipt.NONE,
        attempts: SportAttemptReportQueue = SportAttemptReportQueue.None,
        report: suspend (SportSignNotice) -> Unit,
    ) {
        if (demo.isActive() || !backend.mayCallBackend()) return
        val lessons = (payload as? JsonObject)?.get(LESSONS) as? JsonArray ?: return
        val attempt = AttemptReporter(receipt, attempts)
        val seen = mutableSetOf<Long>()
        for (element in lessons.take(MAX_LESSONS)) {
            safely {
                val lesson = try {
                    decode(queue, element)
                } catch (_: BackendException) {
                    // The decoder's cause may quote the payload, which names people: log only the fact.
                    diagnostics.warn(TAG, "Malformed sport push lesson skipped")
                    rawLessonId(element)?.let { attempt.skipped(it, SportAttemptReasons.MALFORMED) }
                    return@safely
                }
                // Delayed work must not book an expired or malformed lesson.
                if (lesson.id <= 0 || !seen.add(lesson.id)) return@safely
                if (lesson.end <= clock.now()) return@safely attempt.skipped(lesson.id, SportAttemptReasons.LESSON_ENDED)
                val section = lesson.sectionName.trim().takeIf { it.isNotEmpty() }
                    ?: return@safely attempt.skipped(lesson.id, SportAttemptReasons.MALFORMED)
                // The opt-in turned off midway: no right to call Backend, the report included.
                if (!backend.mayCallBackend()) return@safely
                val result = try {
                    withContext(dispatchers.io) { myItmo.sport.signInLesson(lesson.id) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    // Not MyItmoApi's classified answer (a token store failing, say): no decision, as before.
                    diagnostics.warn(TAG, "Sport push booking failed for lesson ${lesson.id}", failure)
                    attempt.answered(lesson.id, AttemptVerdict(SportAttemptOutcome.FAILED, failureReason(failure)))
                    return@safely
                }
                // MyITMO refuses a repeated sign-up like any other: what is in the calendar already is no refusal.
                val bookedAlready = result is SportSignResult.Rejected && try {
                    isInCalendar(lesson)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    diagnostics.warn(TAG, "Sport push refusal not checked for lesson ${lesson.id}", failure)
                    attempt.answered(lesson.id, AttemptVerdict(SportAttemptOutcome.FAILED, failureReason(failure)))
                    return@safely
                }
                val answeredAt = clock.now()
                if (bookedAlready) {
                    safely { markSatisfied(queue, lesson.id) }
                    safely { widgets.refreshScheduleWidgets() }
                    attempt.answered(lesson.id, AttemptVerdict(SportAttemptOutcome.SKIPPED, ALREADY_BOOKED), answeredAt)
                    return@safely
                }
                when (result) {
                    SportSignResult.Booked -> {
                        val notice = SportSignNotice(lesson.id, section, lesson.start, booked = true)
                        // A failed report must never turn a successful booking into a cancellation.
                        safely { results.add(notice) }
                        safely { report(notice) }
                        safely { markSatisfied(queue, lesson.id) }
                        safely { widgets.refreshScheduleWidgets() }
                    }
                    is SportSignResult.Rejected -> {
                        val notice = SportSignNotice(lesson.id, section, lesson.start, booked = false)
                        safely { results.add(notice) }
                        safely { report(notice) }
                        safely { cancel(queue, lesson.id) }
                        safely { widgets.refreshScheduleWidgets() }
                    }
                    SportSignResult.Full -> Unit
                    is SportSignResult.RetryLater ->
                        diagnostics.warn(TAG, "Sport push booking deferred for lesson ${lesson.id}")
                }
                // After the booking's own calls: the report waits for them, never the other way round.
                attempt.answered(lesson.id, result.attemptVerdict(), answeredAt)
            }
        }
        safely { bookings.refreshSportBookings() }
        safely { pending.refresh() }
    }

    /**
     * One lesson at a time, so a malformed lesson costs only itself, as with 1.x. The decoder takes whole payloads;
     * a payload of this one lesson keeps the free and auto `type` decoding in the client.
     */
    private fun decode(queue: QueueKind, lesson: JsonElement): SportLessonDto {
        val single = JsonObject(mapOf(LESSONS to JsonArray(listOf(lesson))))
        val lessons = when (queue) {
            QueueKind.AUTO -> FcmDecoder.sportAutoSignLessons(single).sportLessons
            QueueKind.FREE -> FcmDecoder.sportFreeSignLessons(single).sportLessons
        }
        return lessons.single()
    }

    /**
     * Whether the personal calendar has [lesson]. The range is the lesson's UTC date and its neighbours, which covers
     * its date in Moscow.
     */
    private suspend fun isInCalendar(lesson: SportLessonDto): Boolean {
        val day = lesson.start.toLocalDateTime(TimeZone.UTC).date
        val calendar = withContext(dispatchers.io) {
            myItmo.sport.getPersonalSportCalendar(day.minus(1, DateTimeUnit.DAY), day.plus(1, DateTimeUnit.DAY))
        }
        return calendar.any { date -> date.lessons.orEmpty().any { it.id == lesson.id } }
    }

    private suspend fun markSatisfied(queue: QueueKind, id: Long) = when (queue) {
        QueueKind.AUTO -> api.markSportAutoSignEntrySatisfiedByLesson(id)
        QueueKind.FREE -> api.markSportFreeSignEntrySatisfiedByLesson(id)
    }

    private suspend fun cancel(queue: QueueKind, id: Long) = when (queue) {
        QueueKind.AUTO -> api.cancelSportAutoSignEntryByLesson(id)
        QueueKind.FREE -> api.cancelSportFreeSignEntryByLesson(id)
    }

    /** The lesson id of a payload entry the decoder refused, when it still has a usable one. */
    private fun rawLessonId(element: JsonElement): Long? =
        ((element as? JsonObject)?.get("id") as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }

    /** Builds and submits the attempt reports of one push; nothing without an attempt key or a receive time. */
    private inner class AttemptReporter(private val receipt: PushReceipt, private val queue: SportAttemptReportQueue) {

        suspend fun skipped(lessonId: Long, reason: String) =
            answered(lessonId, AttemptVerdict(SportAttemptOutcome.SKIPPED, reason))

        suspend fun answered(lessonId: Long, verdict: AttemptVerdict, finishedAt: Instant = clock.now()) {
            val attempt = receipt.attempt ?: return
            val receivedAt = receipt.receivedAt ?: return
            safely {
                queue.submit(
                    SportAttemptReportRequest(
                        attempt = attempt,
                        lessonId = lessonId,
                        outcome = verdict.outcome,
                        reason = verdict.reason,
                        receivedAt = receivedAt,
                        startedAt = receipt.startedAt,
                        finishedAt = finishedAt,
                        priority = receipt.priority,
                        originalPriority = receipt.originalPriority,
                    )
                )
            }
        }
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            diagnostics.warn(TAG, "Sport push operation failed", error)
        }
    }

    private companion object {
        const val TAG = "SportSignPush"
        const val LESSONS = "sportLessons"
        const val MAX_LESSONS = 100

        /** The attempt report's reason for a refused lesson that is booked already; Backend stores any code. */
        const val ALREADY_BOOKED = "already_booked"
    }
}
