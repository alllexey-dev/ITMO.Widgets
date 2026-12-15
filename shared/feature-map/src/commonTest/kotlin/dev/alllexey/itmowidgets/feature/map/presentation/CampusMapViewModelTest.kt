package dev.alllexey.itmowidgets.feature.map.presentation

import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.lesson.DayLesson
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.location.BuildingDirectory
import dev.alllexey.itmowidgets.core.location.KnownBuilding
import dev.alllexey.itmowidgets.core.navigation.CampusMapArgs
import dev.alllexey.itmowidgets.core.navigation.LessonDetailsArgs
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.schedule.DayLessonsGateway
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.MapFixtures
import dev.alllexey.itmowidgets.feature.map.data.graph.TransitionJson
import dev.alllexey.itmowidgets.feature.map.data.rooms.RoomsJson
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.domain.CampusMapRepository
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.domain.booking.SlotState
import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapBuilding
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapCatalog
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.domain.trip.BuildingPlan
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.time.Instant

class CampusMapViewModelTest {
    private val main = TestMainDispatcher()
    private var lessonsOfTheDay = emptyList<DayLesson>()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun aLessonRoomOpensOnItsFloorSelected() = runTest(main.dispatcher) {
        val state = plan(viewModel(lesson(room = "2403")))

        assertEquals(3, state.map.level)
        assertEquals(UiText.Dynamic("2403"), state.room?.title)
        assertNull(state.notice)
        assertTrue(state.levels.single { it.selected }.level == 3)
    }

    @Test
    fun theRouteWithoutAnEarlierLessonStartsAtTheEntrance() = runTest(main.dispatcher) {
        val state = plan(viewModel(lesson(room = "2403"), route = true))

        val trip = assertNotNull(state.trip)
        assertEquals(UiText.Res(MapStrings.map_route_entrance), trip.from)
        assertEquals(UiText.Dynamic("2403"), trip.to)
        // The walk inside the entrance is trimmed, so the trip starts on the stairs.
        assertEquals(listOf(TripStepKind.STAIRS_UP, TripStepKind.FLOOR), trip.steps.map { it.kind })
        assertEquals(3, state.map.level)
        assertTrue("LineString" in state.map.route)
    }

    @Test
    fun anEarlierLessonInAnotherBuildingGoesThroughTheCity() = runTest(main.dispatcher) {
        lessonsOfTheDay = listOf(dayLesson(lesson(room = "1124", main = 273, pair = 1, start = "08:20", end = "09:50")))

        val vm = viewModel(lesson(room = "2403"), route = true)
        val trip = assertNotNull(plan(vm).trip)

        assertEquals(UiText.Dynamic("1124"), trip.from)
        assertTrue(TripStepKind.CITY in trip.steps.map { it.kind })
        assertEquals(273, plan(vm).map.buildingId)
        val city = trip.steps.indexOfFirst { it.kind == TripStepKind.CITY }
        assertEquals("Кронверкский пр., 49", trip.steps[city].destination?.label)
        vm.step(trip.steps.lastIndex)
        assertEquals(13, plan(vm).map.buildingId)
    }

    @Test
    fun fromARoomTheDestinationIsPickedBySearchInAnotherBuilding() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        vm.routeFrom()

        val picking = plan(vm)
        assertEquals(RouteEnd.TO, picking.trip?.picking)
        assertEquals(UiText.Dynamic("2403"), picking.trip?.from)
        assertNull(picking.trip?.to)
        assertTrue(picking.search.active)
        // Before anything is typed, the building's entrances.
        assertEquals(listOf(469L), picking.search.results.map { it.roomId })

        vm.search("1124")
        vm.openResult(plan(vm).search.elsewhere.single())

        val trip = assertNotNull(plan(vm).trip)
        assertNull(trip.picking)
        assertEquals(UiText.Dynamic("1124"), trip.to)
        assertTrue(TripStepKind.CITY in trip.steps.map { it.kind })
        assertEquals(13, plan(vm).map.buildingId)
        assertFalse(plan(vm).loading)
        // The field hands back the empty text the route left in it: the route stays.
        vm.search("")
        assertNotNull(plan(vm).trip)
    }

    @Test
    fun swappingTurnsTheEntranceStartIntoTheEnd() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), route = true)
        collect(vm)
        vm.swap()

        val trip = assertNotNull(plan(vm).trip)
        assertEquals(UiText.Dynamic("2403"), trip.from)
        assertEquals(UiText.Dynamic("Вход"), trip.to)
        assertEquals(listOf(TripStepKind.STAIRS_DOWN, TripStepKind.FLOOR), trip.steps.map { it.kind })
    }

    @Test
    fun theDestinationCanBeTappedOnAnotherBuildingsPlan() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        vm.routeFrom()
        vm.selectBuilding(273)
        assertEquals(RouteEnd.TO, plan(vm).trip?.picking)

        vm.selectRoom(1124)

        val trip = assertNotNull(plan(vm).trip)
        assertEquals(UiText.Dynamic("1124"), trip.to)
        assertTrue(TripStepKind.CITY in trip.steps.map { it.kind })
    }

    @Test
    fun aTapOnThePlanPicksTheStart() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), route = true)
        collect(vm)
        vm.pick(RouteEnd.FROM)
        assertEquals(RouteEnd.FROM, plan(vm).search.picking)

        vm.selectRoom(77)

        val trip = assertNotNull(plan(vm).trip)
        assertNull(trip.picking)
        assertEquals(UiText.Res(MapStrings.map_kind_restroom), trip.from)
        assertEquals(UiText.Dynamic("2403"), trip.to)
    }

    @Test
    fun aRoomMissingFromThePlanSaysSo() = runTest(main.dispatcher) {
        val state = plan(viewModel(lesson(room = "9999")))

        assertNull(state.room)
        assertEquals(UiText.Res(MapStrings.map_room_missing, listOf("9999")), state.notice)
        assertEquals(0, state.map.level)
    }

    @Test
    fun aBuildingWithoutAPlanOffersMaps() = runTest(main.dispatcher) {
        val state = viewModel(lesson(room = "1784", main = 5)).let { vm -> collect(vm); vm.uiState.value }

        val noPlan = assertIs<CampusMapUiState.NoPlan>(state)
        assertEquals("Вяземский пер., 5-7", noPlan.building)
        assertEquals(59.97, noPlan.destination?.latitude)
    }

    @Test
    fun searchFindsTheShownBuildingFirstThenTheOthers() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)
        vm.search("11")

        val search = plan(vm).search
        assertTrue(search.results.isEmpty())
        assertEquals(listOf(273 to 1124L), search.elsewhere.map { it.buildingId to it.roomId })

        vm.openResult(search.elsewhere.single())
        assertEquals(273, plan(vm).map.buildingId)
        assertEquals(1124L, plan(vm).room?.roomId)
    }

    @Test
    fun placeChipsListOnlyWhatTheBuildingHas() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)

        assertEquals(listOf(Place.RESTROOMS, Place.ENTRANCES), plan(vm).search.places.map { it.place })
        vm.selectPlace(Place.RESTROOMS)
        assertEquals(listOf(77L), plan(vm).search.results.map { it.roomId })
    }

    @Test
    fun backClosesTheRoomThenThePlaceThenLeavesTheMap() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)
        assertFalse(plan(vm).canGoBack)
        vm.selectPlace(Place.RESTROOMS)
        vm.openResult(plan(vm).search.results.single())

        val room = plan(vm)
        assertEquals(77L, room.room?.roomId)
        assertFalse(room.search.active)
        assertEquals(Place.RESTROOMS, room.search.places.single { it.selected }.place)

        vm.back()
        val list = plan(vm)
        assertNull(list.room)
        assertTrue(list.search.active)
        assertEquals(listOf(77L), list.search.results.map { it.roomId })

        vm.back()
        assertFalse(plan(vm).search.active)
        assertFalse(plan(vm).canGoBack)
    }

    @Test
    fun closingARoomOpenedFromAPlaceShowsThePlaceAgain() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        vm.selectPlace(Place.RESTROOMS)
        assertNull(plan(vm).room)
        vm.openResult(plan(vm).search.results.single())
        assertEquals(77L, plan(vm).room?.roomId)

        vm.closeRoom()

        assertTrue(plan(vm).search.active)
        assertEquals(Place.RESTROOMS, plan(vm).search.places.single { it.selected }.place)
    }

    @Test
    fun backClosesTheRouteBeforeItsRoom() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), route = true)
        collect(vm)
        assertNotNull(plan(vm).trip)

        vm.back()
        assertNull(plan(vm).trip)
        assertEquals(UiText.Dynamic("2403"), plan(vm).room?.title)

        vm.back()
        assertNull(plan(vm).room)
        assertFalse(plan(vm).canGoBack)
    }

    @Test
    fun aPlaceChipGoesToTheClosestFloorThatHasThePlace() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        assertEquals(3, plan(vm).map.level)

        vm.selectPlace(Place.RESTROOMS)

        assertEquals(0, plan(vm).map.level)
        assertEquals(MapPoint(30.3093, 59.9563), plan(vm).map.focus)
    }

    @Test
    fun fittingTheBuildingDropsTheFocus() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        assertNotNull(plan(vm).map.focus)

        vm.fitBuilding()

        assertNull(plan(vm).map.focus)
        assertEquals(1, plan(vm).map.fit)
    }

    @Test
    fun theFloorAndTheRoomShownComeBackAfterProcessDeath() = runTest(main.dispatcher) {
        val handle = handle(lesson(room = "2403"), route = true)
        val first = viewModel(handle)
        collect(first)
        first.closeTrip()
        first.selectLevel(0)
        first.selectRoom(77)
        collect(first)

        // A new view model over the same saved state, as after process death.
        val again = plan(viewModel(handle))

        assertEquals(13, again.map.buildingId)
        assertEquals(0, again.map.level)
        assertEquals(77L, again.room?.roomId)
        // Neither the lesson's route again nor a focus that would move the camera the map view restores.
        assertNull(again.trip)
        assertNull(again.map.focus)
        assertEquals(0, again.map.fit)
    }

    @Test
    fun anotherBuildingShownComesBackAfterProcessDeath() = runTest(main.dispatcher) {
        val handle = handle(null)
        val first = viewModel(handle)
        collect(first)
        first.selectBuilding(273)
        collect(first)
        first.selectRoom(1124)
        collect(first)

        val again = plan(viewModel(handle))

        assertEquals(273, again.map.buildingId)
        assertEquals(1124L, again.room?.roomId)
        assertEquals(again.levels.single { it.selected }.level, again.map.level)
    }

    @Test
    fun aClosedRoomStaysClosedAfterProcessDeath() = runTest(main.dispatcher) {
        val handle = handle(lesson(room = "2403"))
        val first = viewModel(handle)
        collect(first)
        first.closeRoom()
        collect(first)

        val again = plan(viewModel(handle))

        assertNull(again.room)
        assertEquals(3, again.map.level)
    }

    @Test
    fun noMirrorIsAnError() = runTest(main.dispatcher) {
        val vm = CampusMapViewModel(SavedStateHandle(), FakeRepository(offline = true), DIRECTORY, gateway(), FakeAvailability(), FakeRoomBookingGateway(), TIME, dispatchers())
        collect(vm)

        assertEquals(CampusMapUiState.Failed(AppError.Network), vm.uiState.value)
    }

    @Test
    fun aBookableRoomShowsItsDaysAndTodaysBusyTime() = runTest(main.dispatcher) {
        val availability = FakeAvailability(
            rooms = mapOf(59L to ROOM_2403),
            busyByDate = mapOf(TODAY to listOf(busy(TODAY, LocalTime(14, 0), LocalTime(15, 30)))),
        )
        val booking = assertNotNull(plan(viewModel(lesson(room = "2403"), availability = availability)).room?.booking)

        // The horizon is exclusive: 7 days are today to today + 6.
        assertEquals((0..6).map { TODAY.plus(DatePeriod(days = it)) }, booking.days.map { it.date })
        assertEquals(TODAY, booking.date)
        assertEquals(UiText.Res(MapStrings.map_booking_today), booking.days[0].label)
        assertEquals(UiText.Res(MapStrings.map_booking_tomorrow), booking.days[1].label)
        val day = assertIs<RoomAvailability.Ready>(booking.availability)
        assertEquals(30, day.slots.size)
        // 08:00-12:00 has gone by; 12:00-12:30 is still on.
        assertEquals(SlotState.PAST, day.slots.first { it.start == LocalTime(11, 30) }.state)
        assertEquals(SlotState.FREE, day.slots.first { it.start == LocalTime(12, 0) }.state)
        assertEquals(listOf(SlotState.BUSY, SlotState.BUSY, SlotState.BUSY), day.slots.filter { it.start in LocalTime(14, 0)..LocalTime(15, 0) }.map { it.state })
        assertEquals(listOf(TODAY), availability.days)
    }

    @Test
    fun aRoomTheServiceDoesNotOfferShowsNothingNew() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(1L to ROOM_2403.copy(isuRoomId = 1))))
        assertNull(plan(vm).room?.booking)
        assertTrue(Place.BOOKABLE !in plan(vm).search.places.map { it.place })
        // A room without an ISU id at all.
        vm.selectRoom(77)
        assertEquals(77L, plan(vm).room?.roomId)
        assertNull(plan(vm).room?.booking)
    }

    @Test
    fun aPickedDayIsReadAndStaysPicked() = runTest(main.dispatcher) {
        val later = TODAY.plus(DatePeriod(days = 2))
        val availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403), busyByDate = mapOf(later to listOf(busy(later, LocalTime(8, 0), LocalTime(23, 0)))))
        val vm = viewModel(lesson(room = "2403"), availability = availability)
        collect(vm)

        vm.pickBookingDate(later)
        val booking = assertNotNull(plan(vm).room?.booking)

        assertEquals(later, booking.date)
        assertEquals(listOf(TODAY, later), availability.days)
        val day = assertIs<RoomAvailability.Ready>(booking.availability)
        assertTrue(day.slots.all { it.state == SlotState.BUSY })
        assertEquals(UiText.Res(MapStrings.map_booking_no_free), day.summary)
        // Closing and opening the room reads the day again: nothing of it is kept.
        vm.closeRoom()
        collect(vm)
        vm.selectRoom(71)
        collect(vm)
        assertEquals(listOf(TODAY, later, later), availability.days)
    }

    @Test
    fun aDayThatFailedOffersARetry() = runTest(main.dispatcher) {
        val availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403)).apply { failBusy = true }
        val vm = viewModel(lesson(room = "2403"), availability = availability)

        assertEquals(RoomAvailability.Failed, plan(vm).room?.booking?.availability)
        availability.failBusy = false
        vm.retryBooking()
        val day = assertIs<RoomAvailability.Ready>(plan(vm).room?.booking?.availability)
        assertEquals(UiText.Res(MapStrings.map_booking_free, listOf(UiText.Joined(listOf(UiText.Res(MapStrings.map_booking_range, listOf("12:00", "23:00"))), ", "))), day.summary)
    }

    @Test
    fun theBookableChipListsTheRoomsThatCanBeBooked() = runTest(main.dispatcher) {
        val vm = viewModel(null, availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403)))
        collect(vm)

        assertEquals(listOf(Place.BOOKABLE, Place.RESTROOMS, Place.ENTRANCES), plan(vm).search.places.map { it.place })
        vm.selectPlace(Place.BOOKABLE)
        assertEquals(listOf(71L), plan(vm).search.results.map { it.roomId })
        assertEquals(3, plan(vm).map.level)
    }

    @Test
    fun aRoomWhoseHorizonHasNoDayCannotBeBooked() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403.copy(minDays = 3, maxDays = 3))))

        assertNull(plan(vm).room?.booking)
        assertTrue(Place.BOOKABLE !in plan(vm).search.places.map { it.place })
    }

    @Test
    fun aCatalogThatFailedShowsNothingAndIsAskedAgainOnTheNextRoom() = runTest(main.dispatcher) {
        val availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403)).apply { failCatalog = true }
        val vm = viewModel(null, availability = availability)
        collect(vm)
        vm.selectRoom(71)
        assertNull(plan(vm).room?.booking)
        assertEquals(2, availability.catalogCalls)

        availability.failCatalog = false
        vm.selectRoom(77)
        collect(vm)
        vm.selectRoom(71)
        assertNotNull(plan(vm).room?.booking)
        assertEquals(3, availability.catalogCalls)
    }

    @Test
    fun aRoomOfTheGroupOfCoworkingsOffersTheFormForThePickedDay() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403)))
        collect(vm)
        vm.pickBookingDate(TODAY.plus(DatePeriod(days = 2)))

        val booking = assertNotNull(plan(vm).room?.booking)

        assertEquals(RoomBookingFormArgs(59, "2403", "Кронверкский пр., 49", 3, "2026-10-08"), booking.form)
        assertNull(booking.onSite)
    }

    @Test
    fun aRoomOfAnotherGroupIsBookedOnTheSite() = runTest(main.dispatcher) {
        // A general classroom: group 6 takes competing requests, and still the app does not book it.
        val hall = ROOM_2403.copy(groupId = 6, competingRequests = true)
        val booking = assertNotNull(plan(viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to hall)))).room?.booking)

        assertNull(booking.form)
        assertEquals(UiText.Res(MapStrings.map_booking_on_site), booking.onSite)
        // The quiet coworking is a category of group 4: the form offers it.
        val quiet = assertNotNull(
            plan(viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403.copy(categoryId = 1262))))).room?.booking,
        )
        assertNotNull(quiet.form)
    }

    @Test
    fun theCardListsTheStudentsUpcomingBookingsOfTheRoomAndReadsThemOnce() = runTest(main.dispatcher) {
        val bookings = FakeRoomBookingGateway()
        bookings.own.value = listOf(
            own(1, roomId = 59, day = TODAY.plus(DatePeriod(days = 1)), from = 10, status = OwnRoomBooking.AGREED),
            own(2, roomId = 59, day = TODAY, from = 9, status = OwnRoomBooking.AGREED),
            own(3, roomId = 60, day = TODAY.plus(DatePeriod(days = 1)), from = 10, status = OwnRoomBooking.SENT),
            own(4, roomId = 59, day = TODAY.plus(DatePeriod(days = 2)), from = 10, status = 7),
            own(5, roomId = 59, day = TODAY, from = 18, status = 6),
        )
        val vm = viewModel(handle(lesson(room = "2403")), FakeAvailability(rooms = mapOf(59L to ROOM_2403)), bookings)

        val own = assertNotNull(plan(vm).room?.booking).own

        // 2 is over, 3 is another room's, 4 is cancelled; 5 comes first, today.
        assertEquals(listOf(5L, 1L), own.map { it.id })
        assertTrue(own.all { it.cancellable })
        assertEquals(
            UiText.Res(
                MapStrings.map_booking_own_row,
                listOf(UiText.Res(MapStrings.map_booking_today), "18:00", "19:00", UiText.Res(MapStrings.map_booking_status_under_review)),
            ),
            own[0].text,
        )
        vm.selectRoom(77)
        vm.selectRoom(71)
        collect(vm)
        assertEquals(1, bookings.ownRefreshes)
    }

    @Test
    fun cancellingFromTheCardAsksFirstAndSaysHowItEnded() = runTest(main.dispatcher) {
        val bookings = FakeRoomBookingGateway()
        bookings.own.value = listOf(own(1, roomId = 59, day = TODAY.plus(DatePeriod(days = 1)), from = 10, status = OwnRoomBooking.AGREED))
        val vm = viewModel(handle(lesson(room = "2403")), FakeAvailability(rooms = mapOf(59L to ROOM_2403)), bookings)
        collect(vm)
        val events = mutableListOf<CampusMapEvent>()
        backgroundScope.launch { vm.events.collect { events += it } }

        vm.askCancel(1)
        val question = assertNotNull(plan(vm).cancelQuestion)
        assertEquals(1L, question.bookingId)
        vm.dismissCancel()
        assertNull(plan(vm).cancelQuestion)
        assertEquals(emptyList(), bookings.cancelled)

        vm.askCancel(1)
        vm.confirmCancel()
        collect(vm)

        assertEquals(listOf(1L), bookings.cancelled)
        assertEquals(listOf<CampusMapEvent>(CampusMapEvent.Message(RoomBookingTexts.cancelled)), events)
    }

    @Test
    fun aBookingStartedOrNotTheStudentsCannotBeCancelled() = runTest(main.dispatcher) {
        val bookings = FakeRoomBookingGateway()
        bookings.own.value = listOf(own(1, roomId = 59, day = TODAY, from = 12, status = OwnRoomBooking.AGREED))
        val vm = viewModel(handle(lesson(room = "2403")), FakeAvailability(rooms = mapOf(59L to ROOM_2403)), bookings)

        // 12:00-13:00 started at 12:00; now is 12:10.
        assertFalse(assertNotNull(plan(vm).room?.booking).own.single().cancellable)
        vm.askCancel(1)
        vm.askCancel(99)
        assertNull(plan(vm).cancelQuestion)
    }

    @Test
    fun aWriteReadsTheShownDaysBusyTimeAgain() = runTest(main.dispatcher) {
        val bookings = FakeRoomBookingGateway()
        val availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403))
        val vm = viewModel(handle(lesson(room = "2403")), availability, bookings)
        collect(vm)
        assertEquals(listOf(TODAY), availability.days)

        bookings.change()
        collect(vm)

        assertEquals(listOf(TODAY, TODAY), availability.days)
    }

    private fun own(id: Long, roomId: Long, day: LocalDate, from: Int, status: Int) = OwnRoomBooking(
        id = id,
        roomId = roomId,
        start = LocalDateTime(day, LocalTime(from, 0)).toInstant(MOSCOW),
        end = LocalDateTime(day, LocalTime(from + 1, 0)).toInstant(MOSCOW),
        statusId = status,
        title = "Семинар",
    )

    private fun kotlinx.coroutines.test.TestScope.collect(vm: CampusMapViewModel) {
        backgroundScope.launch { vm.uiState.collect {} }
        testScheduler.advanceUntilIdle()
    }

    private fun kotlinx.coroutines.test.TestScope.plan(vm: CampusMapViewModel): CampusMapUiState.Plan {
        collect(vm)
        return assertIs<CampusMapUiState.Plan>(vm.uiState.value)
    }

    private fun viewModel(lesson: LessonDetailsArgs?, route: Boolean = false, availability: FakeAvailability = FakeAvailability()): CampusMapViewModel =
        viewModel(handle(lesson, route), availability)

    private fun viewModel(
        handle: SavedStateHandle,
        availability: FakeAvailability = FakeAvailability(),
        bookings: FakeRoomBookingGateway = FakeRoomBookingGateway(),
    ): CampusMapViewModel = CampusMapViewModel(handle, FakeRepository(), DIRECTORY, gateway(), availability, bookings, TIME, dispatchers())

    private fun handle(lesson: LessonDetailsArgs?, route: Boolean = false): SavedStateHandle =
        SavedStateHandle(if (lesson == null) emptyMap() else CampusMapViewModel.argsOf(CampusMapArgs(lesson, route)))

    private fun dispatchers() = AppDispatchers(main.dispatcher, main.dispatcher, main.dispatcher)

    private fun gateway() = object : DayLessonsGateway {
        override fun observe(from: LocalDate, to: LocalDate): Flow<List<LessonDay>> =
            flowOf(listOf(LessonDay(from, lessonsOfTheDay, cachedAt = null)))

        override suspend fun refresh(from: LocalDate, to: LocalDate) = AppResult.Success(Unit)
    }

    /**
     * The booking service: [rooms] by ISU id can be booked, [busyByDate] is each day's busy time; [failCatalog] and
     * [failBusy] fail the next calls while set. [days] records every day read.
     */
    private class FakeAvailability(
        val rooms: Map<Long, BookableRoom> = emptyMap(),
        val busyByDate: Map<LocalDate, List<BusyInterval>> = emptyMap(),
    ) : RoomAvailabilityRepository {
        var failCatalog = false
        var failBusy = false
        var catalogCalls = 0
        val days = mutableListOf<LocalDate>()

        override suspend fun bookable(rooms: List<MapRoom>): AppResult<Map<Long, BookableRoom>> {
            catalogCalls++
            if (failCatalog) return AppResult.Failure(AppError.Network)
            val ids = rooms.mapNotNull { it.isuRoomId }.toSet()
            return AppResult.Success(this.rooms.filterKeys { it in ids })
        }

        override suspend fun room(isuRoomId: Long): AppResult<BookableRoom?> =
            if (failCatalog) AppResult.Failure(AppError.Network) else AppResult.Success(rooms[isuRoomId])

        override suspend fun busy(room: BookableRoom, date: LocalDate): AppResult<List<BusyInterval>> {
            days += date
            if (failBusy) return AppResult.Failure(AppError.Network)
            return AppResult.Success(busyByDate[date].orEmpty())
        }
    }

    private class FakeRepository(private val offline: Boolean = false) : CampusMapRepository {
        override suspend fun catalog(): AppResult<MapCatalog> =
            if (offline) AppResult.Failure(AppError.Network) else AppResult.Success(CATALOG)

        override suspend fun plan(buildingId: Int): AppResult<LoadedPlan> {
            val building = CATALOG.building(buildingId) ?: return AppResult.Failure(AppError.NotFound)
            return AppResult.Success(LoadedPlan(building, "/tiles/$buildingId.mbtiles", PLANS.getValue(buildingId)))
        }

        override suspend fun allRooms(): AppResult<Map<Int, List<MapRoom>>> = AppResult.Success(PLANS.mapValues { it.value.rooms })
    }

    private companion object {
        val MOSCOW = TimeZone.of("Europe/Moscow")
        val TODAY = LocalDate(2026, 10, 6)

        /** Tuesday 6 October 2026, 12:10 in Moscow: the lessons' day. */
        val TIME = object : AcademicTimeProvider {
            override val timeZone: TimeZone = MOSCOW

            override fun today(): LocalDate = TODAY

            override fun now(): Instant = LocalDateTime(TODAY, LocalTime(12, 10)).toInstant(MOSCOW)
        }

        /** 2403 (ISU 59), bookable a week ahead. */
        val ROOM_2403 = BookableRoom(isuRoomId = 59, categoryId = 1, minDays = 0, maxDays = 7, groupId = 4)

        fun busy(date: LocalDate, from: LocalTime, to: LocalTime) =
            BusyInterval(LocalDateTime(date, from).toInstant(MOSCOW), LocalDateTime(date, to).toInstant(MOSCOW))

        val CATALOG = MapCatalog(
            listOf(
                MapBuilding(13, "Кронверкский пр., 49", listOf(30.307, 59.955, 30.311, 59.957), MapPoint(30.3095, 59.9567), 160.0, listOf(0, 1, 2, 3, 4)),
                MapBuilding(273, "Ломоносова ул., 9", listOf(30.336, 59.925, 30.339, 59.927), MapPoint(30.338, 59.9266), 216.0, listOf(0, 1)),
            ),
            attribution = "План: Университет ИТМО",
            glyphsUrl = "https://map.example/glyphs/{fontstack}/{range}.pbf",
        )
        val PLANS = mapOf(
            13 to BuildingPlan(13, RoomsJson.decode(13, MapFixtures.ROOMS_13), TransitionJson.decode(MapFixtures.GRAPH_13)),
            273 to BuildingPlan(273, RoomsJson.decode(273, MapFixtures.ROOMS_273), TransitionJson.decode(MapFixtures.GRAPH_273)),
        )
        val DIRECTORY = BuildingDirectory(
            listOf(
                KnownBuilding("kronva", listOf(13), listOf("кронв"), "Кронверкский пр., 49", "Кронверкский проспект, 49", 59.9567, 30.3087, planBuildingId = 13),
                KnownBuilding("lomo", listOf(273), listOf("ломо"), "ул. Ломоносова, 9", "улица Ломоносова, 9", 59.9267, 30.3380, planBuildingId = 273),
                KnownBuilding("vyazma", listOf(5), listOf("вязем"), "Вяземский пер., 5-7", "Вяземский переулок, 5-7", 59.97, 30.30),
            ),
        )

        fun lesson(room: String, main: Int = 13, pair: Long = 9, start: String = "10:00", end: String = "11:30") = LessonDetailsArgs(
            pairId = pair, date = "2026-10-06", subjectName = "Физика", typeId = 1, format = "Очно",
            start = start, end = end, teacherFio = null, teacherIsu = null, room = room,
            building = null, buildingId = main, mainBuildingId = main, note = null,
            zoomUrl = null, zoomPassword = null, zoomInfo = null,
        )

        fun dayLesson(args: LessonDetailsArgs) = DayLesson(
            start = LocalTime.parse(args.start), end = LocalTime.parse(args.end), subject = args.subjectName, typeId = args.typeId,
            teacher = null, room = args.room, building = args.building, online = false, target = LessonTarget.Lesson(args),
        )
    }
}
