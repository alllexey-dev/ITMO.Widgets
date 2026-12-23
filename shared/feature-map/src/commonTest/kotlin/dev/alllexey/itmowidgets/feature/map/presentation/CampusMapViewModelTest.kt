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
import dev.alllexey.itmowidgets.feature.map.data.plan.PlanReader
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
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanFrame
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.CameraMove
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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

        assertEquals(3, state.level)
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
        assertEquals(3, state.level)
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
        assertEquals(listOf("door"), picking.search.results.map { it.roomId })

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

        vm.tapOn("1124")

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

        vm.tapOn("wc")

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
        assertEquals(0, state.level)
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
        assertEquals(listOf(273 to "1124"), search.elsewhere.map { it.buildingId to it.roomId })

        vm.openResult(search.elsewhere.single())
        assertEquals(273, plan(vm).map.buildingId)
        assertEquals("1124", plan(vm).room?.roomId)
    }

    @Test
    fun placeChipsListOnlyWhatTheBuildingHas() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)

        assertEquals(listOf(Place.RESTROOMS, Place.ENTRANCES), plan(vm).search.places.map { it.place })
        vm.selectPlace(Place.RESTROOMS)
        assertEquals(listOf("wc"), plan(vm).search.results.map { it.roomId })
    }

    @Test
    fun backClosesTheRoomThenThePlaceThenLeavesTheMap() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)
        assertFalse(plan(vm).canGoBack)
        vm.selectPlace(Place.RESTROOMS)
        vm.openResult(plan(vm).search.results.single())

        val room = plan(vm)
        assertEquals("wc", room.room?.roomId)
        assertFalse(room.search.active)
        assertEquals(Place.RESTROOMS, room.search.places.single { it.selected }.place)

        vm.back()
        val list = plan(vm)
        assertNull(list.room)
        assertTrue(list.search.active)
        assertEquals(listOf("wc"), list.search.results.map { it.roomId })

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
        assertEquals("wc", plan(vm).room?.roomId)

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
        assertEquals(3, plan(vm).level)

        vm.selectPlace(Place.RESTROOMS)

        assertEquals(0, plan(vm).level)
        // The camera takes in every one of them.
        assertEquals(CameraMove.Kind.BUILDING, plan(vm).map.move?.kind)
    }

    @Test
    fun theLessonsRoomIsMovedToAndTheWholeBuildingIsAButtonAway() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        collect(vm)
        val room = assertNotNull(plan(vm).map.move)
        assertEquals(CameraMove.Kind.PLACE, room.kind)
        assertEquals(PLANS.getValue(13).box("2403"), room.box)

        vm.fitBuilding()

        val building = assertNotNull(plan(vm).map.move)
        assertEquals(CameraMove.Kind.BUILDING, building.kind)
        assertTrue(building.id > room.id)
    }

    @Test
    fun anotherFloorIsDrawnWithoutMovingTheCamera() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"))
        val before = plan(vm)

        vm.selectLevel(0)

        val after = plan(vm)
        assertEquals(0, after.level)
        assertTrue(after.map.drawing.key != before.map.drawing.key)
        assertEquals(before.map.move, after.map.move)
        assertEquals(before.map.cameras, after.map.cameras)
    }

    @Test
    fun aTapSelectsAndAsksOnlyForRoomUnderThePanel() = runTest(main.dispatcher) {
        val vm = viewModel(null)
        collect(vm)
        vm.tapOn("wc")
        assertEquals("wc", plan(vm).room?.roomId)
        assertEquals(CameraMove.Kind.TAPPED, plan(vm).map.move?.kind)

        // Outside of the building: the card goes, the camera stays.
        val move = plan(vm).map.move
        vm.tap(MapPoint(30.0, 59.0), ZOOM)
        assertNull(plan(vm).room)
        assertEquals(move, plan(vm).map.move)
    }

    @Test
    fun aTapOverARouteDoesNotLoseTheWay() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), route = true)
        collect(vm)

        vm.tapOn("wc")

        assertNotNull(plan(vm).trip)
        assertNull(plan(vm).room)
    }

    @Test
    fun newerPlansTakeTheirPlaceWhileTheMapIsOpen() = runTest(main.dispatcher) {
        val repository = FakeRepository(newer = true)
        val vm = viewModel(handle(lesson(room = "2403")), repository = repository)

        val shown = plan(vm)

        assertTrue(shown.map.drawing.key.startsWith("newer-13/"))
        assertEquals(3, shown.level)
        assertEquals("2403", shown.room?.roomId)
    }

    /** The network can answer before the stored plan is read and opened. */
    @Test
    fun newerPlansThatComeBeforeTheStoredOneOpensStillTakeItsPlace() = runTest(main.dispatcher) {
        val vm = viewModel(handle(lesson(room = "2403")), repository = FakeRepository(newer = true, planDelay = 500))

        val shown = plan(vm)

        assertTrue(shown.map.drawing.key.startsWith("newer-13/"))
        assertEquals("2403", shown.room?.roomId)
    }

    @Test
    fun theFloorAndTheRoomShownComeBackAfterProcessDeath() = runTest(main.dispatcher) {
        val handle = handle(lesson(room = "2403"), route = true)
        val first = viewModel(handle)
        collect(first)
        first.closeTrip()
        first.selectLevel(0)
        first.tapOn("wc")
        collect(first)

        // A new view model over the same saved state, as after process death.
        val again = plan(viewModel(handle))

        assertEquals(13, again.map.buildingId)
        assertEquals(0, again.level)
        assertEquals("wc", again.room?.roomId)
        // Neither the lesson's route again nor a move of the camera the map view restores.
        assertNull(again.trip)
        assertNull(again.map.move)
    }

    @Test
    fun anotherBuildingShownComesBackAfterProcessDeath() = runTest(main.dispatcher) {
        val handle = handle(null)
        val first = viewModel(handle)
        collect(first)
        first.selectBuilding(273)
        collect(first)
        first.tapOn("1124")
        collect(first)

        val again = plan(viewModel(handle))

        assertEquals(273, again.map.buildingId)
        assertEquals("1124", again.room?.roomId)
        assertEquals(0, again.level)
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
        assertEquals(3, again.level)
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
        vm.tapOn("wc")
        assertEquals("wc", plan(vm).room?.roomId)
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
        vm.tapOn("2403")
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
        assertEquals(listOf("2403"), plan(vm).search.results.map { it.roomId })
        assertEquals(3, plan(vm).level)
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
        vm.tapOn("2403")
        assertNull(plan(vm).room?.booking)
        assertEquals(2, availability.catalogCalls)

        availability.failCatalog = false
        vm.tapOn("wc")
        collect(vm)
        vm.tapOn("2403")
        assertNotNull(plan(vm).room?.booking)
        assertEquals(3, availability.catalogCalls)
    }

    @Test
    fun aBookableRoomOffersTheFormForThePickedDay() = runTest(main.dispatcher) {
        val vm = viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to ROOM_2403)))
        collect(vm)
        vm.pickBookingDate(TODAY.plus(DatePeriod(days = 2)))

        val booking = assertNotNull(plan(vm).room?.booking)

        assertEquals(RoomBookingFormArgs(59, "2403", "Кронверкский пр., 49", 3, "2026-10-08"), booking.form)
    }

    @Test
    fun aClassroomTakingCompetingRequestsOffersTheFormFromItsFirstBookableDay() = runTest(main.dispatcher) {
        // A classroom of the classroom pool: competing requests, bookable from tomorrow for two days.
        val classroom = ROOM_2403.copy(minDays = 1, maxDays = 3, competingRequests = true)
        val booking = assertNotNull(plan(viewModel(lesson(room = "2403"), availability = FakeAvailability(rooms = mapOf(59L to classroom)))).room?.booking)

        assertEquals(RoomBookingFormArgs(59, "2403", "Кронверкский пр., 49", 3, TODAY.plus(DatePeriod(days = 1)).toString()), booking.form)
        assertEquals(listOf(TODAY.plus(DatePeriod(days = 1)), TODAY.plus(DatePeriod(days = 2))), booking.days.map { it.date })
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
        vm.tapOn("wc")
        vm.tapOn("2403")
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
        repository: CampusMapRepository = FakeRepository(),
    ): CampusMapViewModel = CampusMapViewModel(handle, repository, DIRECTORY, gateway(), availability, bookings, TIME, dispatchers())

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

    /** [newer]: a refresh brings other plans of the same buildings; a plan read from the device takes [planDelay] ms. */
    private class FakeRepository(
        private val offline: Boolean = false,
        private val newer: Boolean = false,
        private val planDelay: Long = 0,
    ) : CampusMapRepository {
        private var refreshed = false

        override suspend fun catalog(): AppResult<MapCatalog> =
            if (offline) AppResult.Failure(AppError.Network) else AppResult.Success(CATALOG)

        override suspend fun refresh(): AppResult<Boolean> {
            if (offline) return AppResult.Failure(AppError.Network)
            // The stored plans show first.
            delay(100)
            refreshed = newer
            return AppResult.Success(newer)
        }

        override suspend fun plan(buildingId: Int): AppResult<LoadedPlan> {
            val plan = PLANS[buildingId] ?: return AppResult.Failure(AppError.NotFound)
            val found = if (refreshed) LoadedPlan(plan.building, "newer-$buildingId", plan.objects, plan.plan) else plan
            delay(planDelay)
            return AppResult.Success(found)
        }

        override suspend fun allRooms(): AppResult<Map<Int, List<MapRoom>>> = AppResult.Success(PLANS.mapValues { it.value.rooms })
    }

    /** A finger on the middle of the place [id], on its floor. */
    private fun CampusMapViewModel.tapOn(id: String) {
        val room = PLANS.values.firstNotNullOf { it.plan.room(id) }
        selectLevel(room.level)
        tap(MapPoint(room.longitude, room.latitude), ZOOM)
    }

    /** The floor shown: the switcher's, and the drawn one once it is ready. */
    private val CampusMapUiState.Plan.level: Int
        get() = levels.single { it.selected }.level.also { assertTrue(map.drawing.key.endsWith("/$it"), map.drawing.key) }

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
        val ROOM_2403 = BookableRoom(isuRoomId = 59, categoryId = 1, minDays = 0, maxDays = 7)

        fun busy(date: LocalDate, from: LocalTime, to: LocalTime) =
            BusyInterval(LocalDateTime(date, from).toInstant(MOSCOW), LocalDateTime(date, to).toInstant(MOSCOW))

        const val ZOOM = 19.0
        val PLANS = listOf(MapFixtures.KRON, MapFixtures.LOMO).associate { it.number to load(it) }
        val CATALOG = MapCatalog(PLANS.values.map { it.building })

        private fun load(fixture: MapFixtures.Building): LoadedPlan {
            val building = MapBuilding(fixture.number, fixture.name, PlanFrame(MapPoint(fixture.lon, fixture.lat), fixture.bearing))
            val objects = runBlocking { PlanReader.objects(fixture.plan, fixture.objects, fixture.types, TIME.now()) }
            return PlanReader.plan(building, "plan-${fixture.number}", objects, fixture.types, fixture.graph)
        }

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
