package dev.alllexey.itmowidgets.feature.schedule.data.days

import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.lesson.QueuePlace
import dev.alllexey.itmowidgets.core.lesson.RoomBookingMark
import dev.alllexey.itmowidgets.core.lesson.SportMark
import dev.alllexey.itmowidgets.core.schedule.ROOM_BOOKING_TYPE_ID
import dev.alllexey.itmowidgets.core.schedule.ScheduleChangeField
import dev.alllexey.itmowidgets.core.schedule.ScheduleChangeKind
import dev.alllexey.itmowidgets.core.testing.FakePendingSportBookingsRepository
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.core.testing.FakeSchedulePreferencesRepository
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.scheduleChange
import dev.alllexey.itmowidgets.core.testing.slot
import dev.alllexey.itmowidgets.feature.schedule.FakeScheduleChangesRepository
import dev.alllexey.itmowidgets.feature.schedule.FakeScheduleRepository
import dev.alllexey.itmowidgets.feature.schedule.data.local.CacheEntry
import dev.alllexey.itmowidgets.feature.schedule.data.local.ScheduleLocalDataSource
import dev.alllexey.itmowidgets.feature.schedule.domain.model.DaySchedule
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetTimelineSamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class ScheduleDaysImplTest {

    private val tuesday = LocalDate(2026, 9, 8)
    private val wednesday = LocalDate(2026, 9, 9)

    @Test
    fun aCachedLessonCarriesTheNewestChangeFoundOnIt() = runTest {
        val lesson = ScheduleWidgetTimelineSamples.lesson(1, "08:20", "09:50", "Математический анализ", room = "2202")
        val moved = scheduleChange(
            fields = setOf(ScheduleChangeField.PLACE),
            before = slot(1, wednesday, room = "1506"),
            after = slot(1, wednesday, room = "2202"),
        )
        val gateway = gateway(days = listOf(ScheduleWidgetTimelineSamples.day(wednesday, lesson)), changes = arrayOf(moved))

        val day = gateway.observe(tuesday, wednesday).first().single()

        assertEquals(wednesday, day.date)
        assertEquals(Instant.fromEpochMilliseconds(CACHED_AT), day.cachedAt)
        val change = day.lessons.single().change!!
        assertEquals("1506", change.previousRoom)
        assertEquals(false, change.cancelled)
        assertTrue(day.lessons.single().target is LessonTarget.Lesson)
    }

    @Test
    fun aCancelledLessonStaysOnItsOldDayStruckThrough() = runTest {
        val cancelled = scheduleChange(kind = ScheduleChangeKind.CANCELLED)
        val gateway = gateway(changes = arrayOf(cancelled))

        val day = gateway.observe(tuesday, wednesday).first().single()

        assertEquals(tuesday, day.date)
        assertEquals(true, day.lessons.single().change?.cancelled)
        assertEquals(LocalTime(8, 20), day.lessons.single().start)
    }

    @Test
    fun ownQueuesJoinTheirDayOnlyWhileTheQueueRowsAreOn() = runTest {
        val queued = ScheduleWidgetTimelineSamples.pending(5, tuesday, "15:20")

        val on = gateway(queues = true, bookings = arrayOf(queued)).observe(tuesday, wednesday).first().single()
        assertEquals(SportMark.QUEUED, on.lessons.single().sport)
        assertEquals("Секция 5", on.lessons.single().subject)

        val off = gateway(queues = false, bookings = arrayOf(queued)).observe(tuesday, wednesday).first()
        assertTrue(off.isEmpty())
    }

    @Test
    fun aQueuedLessonCarriesItsPlaceUnlessItIsPredicted() = runTest {
        val real = ScheduleWidgetTimelineSamples.pending(5, tuesday, "15:20").copy(position = 2, total = 5)
        val predicted = ScheduleWidgetTimelineSamples.pending(6, tuesday, "17:00", prediction = true).copy(position = 1, total = 3)
        val unknown = ScheduleWidgetTimelineSamples.pending(7, tuesday, "18:40")

        val lessons = gateway(bookings = arrayOf(real, predicted, unknown)).observe(tuesday, wednesday).first().single().lessons

        assertEquals(listOf(QueuePlace(2, 5), null, null), lessons.map { it.queue })
    }

    @Test
    fun ownRoomBookingsJoinTheirDayWhileTheirRowsAreOnButNotCancelledOrRejectedOnes() = runTest {
        val own = FakeRoomBookingGateway()
        own.own.value = listOf(
            ScheduleWidgetTimelineSamples.roomBooking(1, tuesday, "12:00", "14:00", OwnRoomBooking.AGREED),
            ScheduleWidgetTimelineSamples.roomBooking(2, tuesday, "15:00", "16:30", OwnRoomBooking.SENT),
            ScheduleWidgetTimelineSamples.roomBooking(3, tuesday, "17:00", "18:00", OwnRoomBooking.CANCELLED),
            ScheduleWidgetTimelineSamples.roomBooking(4, tuesday, "18:00", "19:00", OwnRoomBooking.REJECTED),
            ScheduleWidgetTimelineSamples.roomBooking(5, wednesday, "09:00", "10:00", OwnRoomBooking.DONE),
        )

        val on = gateway(rooms = true, roomBookings = own).observe(tuesday, wednesday).first()

        assertEquals(listOf(tuesday, wednesday), on.map { it.date })
        val rows = on.flatMap { it.lessons }
        assertEquals(listOf(RoomBookingMark.AGREED, RoomBookingMark.UNCONFIRMED, RoomBookingMark.AGREED), rows.map { it.roomBooking })
        val first = rows.first()
        assertEquals(LocalTime(12, 0), first.start)
        assertEquals(LocalTime(14, 0), first.end)
        assertEquals("Переговорная", first.subject)
        assertEquals("Встреча 1", first.note)
        assertEquals("1410", first.room)
        assertEquals("Кронверкский пр., 49", first.building)
        assertEquals(ROOM_BOOKING_TYPE_ID, first.typeId)
        assertTrue(rows.none { it.countsAsLesson })
        val place = (first.target as LessonTarget.RoomBooking).place
        assertEquals("1410", place.room)
        assertEquals(tuesday.toString(), place.date)
        assertEquals(-1L, place.pairId)

        assertTrue(gateway(rooms = false, roomBookings = own).observe(tuesday, wednesday).first().isEmpty())
        assertTrue(gateway(rooms = true, roomBookings = own).observe(FRIEND, tuesday, wednesday).first().isEmpty())
    }

    @Test
    fun aRoomBookingMyItmoAlreadyListsAsALessonIsNotRepeated() = runTest {
        val listed = ScheduleWidgetTimelineSamples.lesson(9, "12:00", "14:00", "Переговорная", room = "1410").copy(flowTypeId = 5)
        val own = FakeRoomBookingGateway()
        own.own.value = listOf(ScheduleWidgetTimelineSamples.roomBooking(1, tuesday, "12:00", "14:00", OwnRoomBooking.AGREED))

        val day = gateway(days = listOf(ScheduleWidgetTimelineSamples.day(tuesday, listed)), rooms = true, roomBookings = own)
            .observe(tuesday, wednesday).first().single()

        assertTrue(day.lessons.single().target is LessonTarget.Lesson)
    }

    @Test
    fun aRoomBookingPastMidnightEndsWithItsDay() = runTest {
        val own = FakeRoomBookingGateway()
        own.own.value = listOf(
            ScheduleWidgetTimelineSamples.roomBooking(1, tuesday, "22:00", "23:00", OwnRoomBooking.SENT)
                .copy(end = ScheduleWidgetTimelineSamples.at(wednesday, "01:00")),
            ScheduleWidgetTimelineSamples.roomBooking(2, tuesday, "10:00", "09:00", OwnRoomBooking.SENT),
        )

        val lessons = gateway(rooms = true, roomBookings = own).observe(tuesday, wednesday).first().single().lessons

        assertEquals(listOf(LocalTime(10, 0) to LocalTime(10, 0), LocalTime(22, 0) to LocalTime(23, 59)), lessons.map { it.start to it.end })
    }

    @Test
    fun ownRefreshReadsTheRoomBookingsOnlyWhileTheirRowsAreOn() = runTest {
        val own = FakeRoomBookingGateway()
        gateway(rooms = false, queues = false, roomBookings = own).refresh(null, tuesday, wednesday)
        assertEquals(0, own.ownRefreshes)

        gateway(rooms = true, queues = false, roomBookings = own).refresh(null, tuesday, wednesday)
        assertEquals(1, own.ownRefreshes)

        gateway(rooms = true, roomBookings = own).refresh(FRIEND, tuesday, wednesday)
        assertEquals(1, own.ownRefreshes)
    }

    @Test
    fun aBookedSportLessonIsMarkedBooked() = runTest {
        val sport = ScheduleWidgetTimelineSamples.lesson(7, "17:00", "18:30", "Волейбол").copy(flowTypeId = 3)
        val day = gateway(days = listOf(ScheduleWidgetTimelineSamples.day(tuesday, sport))).observe(tuesday, wednesday).first().single()

        assertEquals(SportMark.BOOKED, day.lessons.single().sport)
        assertNull(day.lessons.single().change)
    }

    @Test
    fun anotherUsersLessonSaysWithYouWhenTheViewerAttendsItToo() = runTest {
        val shared = ScheduleWidgetTimelineSamples.lesson(1, "08:20", "09:50", "Математический анализ")
        val theirs = ScheduleWidgetTimelineSamples.lesson(2, "10:00", "11:30", "История")
        val repository = FakeScheduleRepository(listOf(ScheduleWidgetTimelineSamples.day(tuesday, shared)))
        repository.schedulesFor(FRIEND).value = listOf(ScheduleWidgetTimelineSamples.day(tuesday, shared, theirs))
        val days = gateway(repository = repository)

        val day = days.observe(FRIEND, tuesday, wednesday).first().single()

        assertEquals(listOf(true, false), day.lessons.map { it.withYou })
    }

    @Test
    fun anotherUsersRefreshLeavesTheOwnQueuesAlone() = runTest {
        val repository = FakeScheduleRepository()
        val pending = FakePendingSportBookingsRepository()
        val days = gateway(repository = repository, pending = pending)

        days.refresh(FRIEND, tuesday, wednesday)

        assertEquals(FRIEND, repository.refreshed.single().userIsu)
        assertEquals(0, pending.refreshes)
    }

    @Test
    fun ownRefreshSkipsSportRequestsWhileQueueRowsAreOff() = runTest {
        val pending = FakePendingSportBookingsRepository()
        val repository = FakeScheduleRepository()
        gateway(repository = repository, pending = pending, queues = false).refresh(null, tuesday, wednesday)
        assertEquals(0, pending.refreshes)
        assertEquals(1, repository.refreshed.size)

        gateway(repository = repository, pending = pending, queues = true).refresh(null, tuesday, wednesday)
        assertEquals(1, pending.refreshes)
    }

    private fun gateway(
        days: List<DaySchedule> = emptyList(),
        repository: FakeScheduleRepository = FakeScheduleRepository(days),
        changes: Array<dev.alllexey.itmowidgets.core.schedule.ScheduleChange> = emptyArray(),
        queues: Boolean = true,
        bookings: Array<dev.alllexey.itmowidgets.core.sport.PendingSportBooking> = emptyArray(),
        pending: FakePendingSportBookingsRepository = FakePendingSportBookingsRepository(*bookings),
        rooms: Boolean = false,
        roomBookings: FakeRoomBookingGateway = FakeRoomBookingGateway(),
    ) = ScheduleDaysImpl(
        repository = repository,
        local = CachedAt,
        changes = FakeScheduleChangesRepository(*changes),
        pending = pending,
        bookings = roomBookings,
        preferences = FakeSchedulePreferencesRepository(enabled = queues, roomBookings = rooms),
        time = FixedAcademicTime(tuesday),
        dispatchers = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined),
    )

    /** Every cached day was saved at [CACHED_AT]; nothing else is read. */
    private object CachedAt : ScheduleLocalDataSource {
        override fun observeRange(userIsu: Int?, start: LocalDate, end: LocalDate): Flow<List<DaySchedule>> = flowOf(emptyList())
        override suspend fun save(schedule: DaySchedule, userIsu: Int?) = Unit
        override suspend fun replaceRange(
            userIsu: Int?, start: LocalDate, end: LocalDate, schedules: List<DaySchedule>, excludedDates: Set<LocalDate>,
        ) = Unit
        override fun peekTimestamp(userIsu: Int?, date: LocalDate): Long = CACHED_AT
        override suspend fun get(userIsu: Int?, date: LocalDate): CacheEntry? = error("Day projection must not read disk")
        override suspend fun clearUser(userIsu: Int) = Unit
        override suspend fun clear() = Unit
    }

    private companion object {
        const val CACHED_AT = 1_788_000_000_000L
        const val FRIEND = 300001
    }
}
