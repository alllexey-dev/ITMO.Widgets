package dev.alllexey.itmowidgets.feature.schedule.data.days

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.lesson.DayLesson
import dev.alllexey.itmowidgets.core.lesson.LessonChange
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.QueuePlace
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.navigation.toDetailsArgs
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.schedule.DayLessonsGateway
import dev.alllexey.itmowidgets.core.schedule.LessonOccurrence
import dev.alllexey.itmowidgets.core.schedule.ROOM_BOOKING_TYPE_ID
import dev.alllexey.itmowidgets.core.schedule.ScheduleChange
import dev.alllexey.itmowidgets.core.schedule.ScheduleChangeField
import dev.alllexey.itmowidgets.core.schedule.ScheduleChangeKind
import dev.alllexey.itmowidgets.core.schedule.SchedulePreferencesRepository
import dev.alllexey.itmowidgets.core.sport.PendingSportBooking
import dev.alllexey.itmowidgets.core.sport.PendingSportBookingsRepository
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.schedule.data.local.ScheduleLocalDataSource
import dev.alllexey.itmowidgets.feature.schedule.domain.ScheduleDays
import dev.alllexey.itmowidgets.feature.schedule.domain.ScheduleRepository
import dev.alllexey.itmowidgets.feature.schedule.domain.scheduleDate
import dev.alllexey.itmowidgets.feature.schedule.domain.toScheduleRow
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.ScheduleChangesRepository
import dev.alllexey.itmowidgets.feature.schedule.domain.changes.toLessonDetailsArgs
import dev.alllexey.itmowidgets.feature.schedule.domain.model.DaySchedule
import dev.alllexey.itmowidgets.feature.schedule.domain.model.Lesson
import dev.alllexey.itmowidgets.feature.schedule.domain.model.toDetailsArgs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Schedule days from the cache, for Сегодня ([DayLessonsGateway]) and the schedule feed ([ScheduleDays]). The own
 * schedule: each cached lesson with the newest change found on it, the cancelled lessons of the change history on
 * their old day, the own sport queues while the queue rows are on and the own room bookings while their rows are on
 * (cancelled and rejected ones left out, one MyITMO already lists as a lesson of the day too). Another user's: their cached lessons, a change
 * mark where the occurrence is one of the viewer's own, and `Вы` on the lessons the viewer's own cache has too. Cache
 * only; [refresh] fetches. The join runs on the default dispatcher: the feed's window can hold a whole semester.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleDaysImpl(
    private val repository: ScheduleRepository,
    private val local: ScheduleLocalDataSource,
    private val changes: ScheduleChangesRepository,
    private val pending: PendingSportBookingsRepository,
    private val bookings: RoomBookingGateway,
    private val preferences: SchedulePreferencesRepository,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
) : ScheduleDays, DayLessonsGateway {

    override fun observe(from: LocalDate, to: LocalDate): Flow<List<LessonDay>> = observe(null, from, to)

    override suspend fun refresh(from: LocalDate, to: LocalDate): AppResult<Unit> = refresh(null, from, to)

    override fun observe(userIsu: Int?, from: LocalDate, to: LocalDate): Flow<List<LessonDay>> =
        if (userIsu == null) own(from, to) else other(userIsu, from, to)

    /** The own schedule also reads the sport queues and the room bookings whose rows are on; their failures do not count. */
    override suspend fun refresh(userIsu: Int?, from: LocalDate, to: LocalDate): AppResult<Unit> {
        if (userIsu != null) return repository.refreshSchedule(userIsu, from, to)
        val queuesOn = preferences.observeSportAutoSignEnabled().first()
        val bookingsOn = preferences.observeRoomBookingsEnabled().first()
        if (!queuesOn && !bookingsOn) return repository.refreshSchedule(null, from, to)
        return coroutineScope {
            val queues = if (queuesOn) async { pending.refresh() } else null
            val booked = if (bookingsOn) async { bookings.refreshOwn() } else null
            val schedule = repository.refreshSchedule(null, from, to)
            queues?.await()
            booked?.await()
            schedule
        }
    }

    private fun own(from: LocalDate, to: LocalDate): Flow<List<LessonDay>> = combine(
        repository.observeScheduleForRange(null, from, to),
        changes.observeChanges(),
        queues(),
        roomBookings(),
    ) { days, found, queued, booked -> OwnSources(days, found, queued, booked) }.map { (days, found, queued, booked) ->
        val byDate = days.associateBy { it.date }
        val newest = found.newestByOccurrence()
        val cancelled = found.filter { it.kind == ScheduleChangeKind.CANCELLED }.groupBy { it.before?.date }
        val queuedByDate = queued.groupBy { it.date() }
        val bookedByDate = booked.groupBy { it.date() }
        val dates = (days.map { it.date } + cancelled.keys.filterNotNull() + queuedByDate.keys + bookedByDate.keys)
            .filter { it in from..to }
            .distinct()
            .sorted()
        dates.map { date ->
            val cached = byDate[date]
            val listed = cached?.lessons.orEmpty().map { it.toDayLesson(date, newest) }
            val lessons = listed +
                cancelled[date].orEmpty().cancelledOn(cached?.lessons.orEmpty()) +
                queuedByDate[date].orEmpty().map { it.toDayLesson() } +
                bookedByDate[date].orEmpty().map { it.toScheduleRow(time.timeZone) }.filter { row -> listed.none { it.sameBooking(row) } }
            LessonDay(date, lessons.sortedBy { it.start }, cachedAt(null, date), cached?.week())
        }
    }.flowOn(dispatchers.default)

    private data class OwnSources(
        val days: List<DaySchedule>,
        val found: List<ScheduleChange>,
        val queued: List<PendingSportBooking>,
        val booked: List<OwnRoomBooking>,
    )

    private fun other(userIsu: Int, from: LocalDate, to: LocalDate): Flow<List<LessonDay>> = combine(
        repository.observeScheduleForRange(userIsu, from, to),
        repository.observeScheduleForRange(null, from, to),
        changes.observeChanges(),
    ) { days, own, found -> Triple(days, own, found) }.map { (days, own, found) ->
        val mine = own.flatMap { day -> day.lessons.map { LessonOccurrence(it.pairId, day.date) } }.toSet()
        val newest = found.newestByOccurrence()
        days.sortedBy { it.date }.map { day ->
            val lessons = day.lessons.map { lesson ->
                lesson.toDayLesson(day.date, newest).copy(withYou = LessonOccurrence(lesson.pairId, day.date) in mine)
            }
            LessonDay(day.date, lessons.sortedBy { it.start }, cachedAt(userIsu, day.date), day.week())
        }
    }.flowOn(dispatchers.default)

    private fun queues(): Flow<List<PendingSportBooking>> = preferences.observeSportAutoSignEnabled().flatMapLatest { on ->
        if (!on) {
            flowOf(emptyList())
        } else {
            pending.observePendingBookings().map { result ->
                result.valueOrNull().orEmpty().distinctBy { it.queueKind to it.queueId }
            }
        }
    }

    private fun roomBookings(): Flow<List<OwnRoomBooking>> = preferences.observeRoomBookingsEnabled().flatMapLatest { on ->
        if (!on) flowOf(emptyList()) else bookings.observeOwn().map { own -> own.filter { it.inSchedule }.distinctBy { it.id } }
    }

    private fun cachedAt(userIsu: Int?, date: LocalDate): Instant? =
        local.peekTimestamp(userIsu, date)?.let(Instant::fromEpochMilliseconds)

    private fun DaySchedule.week(): Int? = weekNumber.takeIf { it > 0 }

    private fun Lesson.toDayLesson(date: LocalDate, newest: Map<LessonOccurrence, ScheduleChange>): DayLesson {
        val change = newest[LessonOccurrence(pairId, date)]
        return DayLesson(
            start = start,
            end = end,
            subject = subjectName,
            typeId = kindId,
            teacher = teacherFio,
            room = room?.raw,
            building = building?.raw,
            online = formatId == REMOTE_FORMAT,
            target = LessonTarget.Lesson(toDetailsArgs(date)),
            note = note,
            videoUrl = zoomUrl?.takeIf(String::isNotBlank),
            change = change?.toLessonChange(),
            sport = if (flowTypeId == SPORT_FLOW) SportMark.BOOKED else null,
        )
    }

    private fun ScheduleChange.toLessonChange() = LessonChange(
        detectedAt = detectedAt.toLocalDateTime(time.timeZone),
        previousRoom = before?.room?.takeIf { ScheduleChangeField.PLACE in fields },
        cancelled = kind == ScheduleChangeKind.CANCELLED,
    )

    /** The newest change on each occurrence it touches; of two found at once, the first. */
    private fun List<ScheduleChange>.newestByOccurrence(): Map<LessonOccurrence, ScheduleChange> {
        val newest = HashMap<LessonOccurrence, ScheduleChange>()
        forEach { change ->
            change.occurrences().forEach { occurrence ->
                val current = newest[occurrence]
                if (current == null || change.detectedAt > current.detectedAt) newest[occurrence] = change
            }
        }
        return newest
    }

    /**
     * The day's cancellations (all of them on that day): a cancelled lesson stays on its day struck through, unless
     * the cache still has it (then it is marked there).
     */
    private fun List<ScheduleChange>.cancelledOn(cached: List<Lesson>): List<DayLesson> =
        filter { change -> cached.none { it.pairId == change.before?.pairId } }
            .distinctBy { it.before?.pairId }
            .map { change ->
                val slot = checkNotNull(change.before)
                DayLesson(
                    start = slot.start,
                    end = slot.end,
                    subject = change.subjectName,
                    typeId = change.typeId,
                    teacher = slot.teacherName,
                    room = slot.room,
                    building = slot.building,
                    online = slot.formatId == REMOTE_FORMAT,
                    target = LessonTarget.Lesson(change.toLessonDetailsArgs()),
                    change = change.toLessonChange(),
                )
            }

    private fun PendingSportBooking.date(): LocalDate = start.toLocalDateTime(time.timeZone).date

    private fun PendingSportBooking.toDayLesson() = DayLesson(
        start = start.toLocalDateTime(time.timeZone).time,
        end = end.toLocalDateTime(time.timeZone).time,
        subject = sectionName,
        typeId = SPORT_TYPE,
        teacher = teacherFio,
        room = roomName,
        building = null,
        online = false,
        target = LessonTarget.PendingSport(toDetailsArgs(time.timeZone)),
        sport = SportMark.QUEUED,
        // A predicted lesson is not published yet: its place is the weekly queue's, not this lesson's.
        queue = if (!isPrediction && position > 0 && total > 0) QueuePlace(position, total) else null,
    )

    private fun OwnRoomBooking.date(): LocalDate = scheduleDate(time.timeZone)

    /** MyITMO's own lesson of a booking (its booking flow) at the same time in the same room as [row]. */
    private fun DayLesson.sameBooking(row: DayLesson): Boolean {
        if (typeId != ROOM_BOOKING_TYPE_ID || start != row.start || end != row.end) return false
        val listedRoom = room?.trim()?.takeIf(String::isNotEmpty)
        return listedRoom == null || row.room == null || listedRoom == row.room
    }

    private companion object {
        /** MyITMO's `format_id` of a remote lesson. */
        const val REMOTE_FORMAT = 3

        /** MyITMO flow types: 2 academic pairs, 3 sport. */
        const val SPORT_FLOW = 3

        /** MyITMO's lesson type id of sport. */
        const val SPORT_TYPE = 11
    }
}
