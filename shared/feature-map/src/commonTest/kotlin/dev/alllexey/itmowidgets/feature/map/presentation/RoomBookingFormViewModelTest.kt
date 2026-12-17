package dev.alllexey.itmowidgets.feature.map.presentation

import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingRequest
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** The booking form over fakes: nothing is sent anywhere. Now is Tuesday 15 December 2026, 12:10 in Moscow. */
class RoomBookingFormViewModelTest {
    private val main = TestMainDispatcher()
    private val gateway = FakeRoomBookingGateway()
    private val availability = FakeAvailability(mapOf(262L to COWORKING))

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theFormOpensOnThePickedDayAtItsFirstFreeHourWithMyItmosPhone() = runTest(main.dispatcher) {
        availability.busy[TOMORROW] = listOf(busy(TOMORROW, 8, 0, 9, 30))
        val vm = viewModel()

        val form = edit(vm)

        assertEquals(UiText.Res(MapStrings.map_book_title, listOf("1419")), vm.uiState.value.title)
        assertEquals(TOMORROW, form.days.single { it.selected }.date)
        assertEquals(LocalTime(9, 30), form.start)
        assertEquals(LocalTime(10, 30), form.end)
        assertEquals("+7 (900) 000-00-00", form.phone)
        assertEquals("2", form.participants)
        assertEquals(UiText.Res(MapStrings.map_book_participants_range, listOf(2, 6)), form.participantsHint)
        // Staff decide every booking: the form says so for every room it is offered for.
        assertEquals(UiText.Res(MapStrings.map_book_approval), form.approval)
        assertNull(form.timeError)
        assertFalse(form.starts.first { it.time == LocalTime(8, 30) }.enabled)
        assertTrue(form.starts.first { it.time == LocalTime(9, 30) }.enabled)
        assertEquals(listOf(TOMORROW), availability.days)
    }

    @Test
    fun todayOffersOnlyTheHalfHoursAheadAndTheHourEndsAtTheNextBusyTime() = runTest(main.dispatcher) {
        availability.busy[TODAY] = listOf(busy(TODAY, 13, 0, 14, 0))
        val vm = viewModel(date = TODAY)

        val form = edit(vm)

        // 12:00 has begun; 12:30 is the first start, and 13:00 is taken.
        assertFalse(form.starts.first { it.time == LocalTime(12, 0) }.enabled)
        assertEquals(LocalTime(12, 30), form.start)
        assertEquals(LocalTime(13, 0), form.end)
        assertFalse(form.ends.first { it.time == LocalTime(13, 30) }.enabled)
    }

    @Test
    fun aNewStartTakesTheEndAlong() = runTest(main.dispatcher) {
        val vm = viewModel()
        edit(vm)

        vm.pickStart(LocalTime(15, 0))
        collect(vm)
        assertEquals(LocalTime(16, 0), edit(vm).end)
        vm.pickEnd(LocalTime(18, 0))
        collect(vm)
        assertEquals(LocalTime(18, 0), edit(vm).end)
    }

    @Test
    fun nextShowsTheErrorsOfTheFieldsAndSendsNothing() = runTest(main.dispatcher) {
        val vm = viewModel()
        edit(vm)
        vm.setParticipants("9")
        vm.setPhone("12345")

        vm.next()
        val form = edit(vm)

        assertEquals(UiText.Res(MapStrings.map_book_error_name), form.nameError)
        assertEquals(UiText.Res(MapStrings.map_book_error_participants, listOf(2, 6)), form.participantsError)
        assertEquals(UiText.Res(MapStrings.map_book_error_phone), form.phoneError)
        assertEquals(emptyList(), gateway.booked)
    }

    @Test
    fun theConfirmationNamesWhatWillBeSentAndBookingSendsItOnce() = runTest(main.dispatcher) {
        val vm = viewModel()
        fill(vm)

        vm.next()
        collect(vm)
        val confirm = assertIs<RoomBookingFormContent.Confirm>(vm.uiState.value.content)
        assertEquals(
            listOf(
                UiText.Res(MapStrings.map_book_room),
                UiText.Res(MapStrings.map_book_when_label),
                UiText.Res(MapStrings.map_book_name),
                UiText.Res(MapStrings.map_book_participants),
                UiText.Res(MapStrings.map_book_phone),
            ),
            confirm.rows.map { it.label },
        )
        assertEquals(UiText.Res(MapStrings.map_book_when, listOf("ср, 16 декабря", "09:00", "10:00")), confirm.rows[1].value)
        assertEquals(UiText.Dynamic("+7 (912) 345-67-89"), confirm.rows[4].value)
        assertEquals(emptyList(), gateway.booked)

        vm.send()
        vm.send()
        collect(vm)

        assertEquals(
            listOf(RoomBookingRequest(262, LocalDateTime(TOMORROW, LocalTime(9, 0)), LocalDateTime(TOMORROW, LocalTime(10, 0)), "Семинар", 4, "+7 (912) 345-67-89")),
            gateway.booked,
        )
        // The day was read once for the form and once more right before sending.
        assertEquals(listOf(TOMORROW, TOMORROW), availability.days)
        val result = assertIs<RoomBookingFormContent.Result>(vm.uiState.value.content)
        assertEquals(FormOutcome.BOOKED, result.outcome)
        assertEquals(UiText.Res(MapStrings.map_book_done), result.title)
        assertFalse(vm.hasChanges())
    }

    @Test
    fun aNewOverlapFoundBeforeSendingGoesBackToTheForm() = runTest(main.dispatcher) {
        val vm = viewModel()
        fill(vm)
        vm.next()
        collect(vm)
        availability.busy[TOMORROW] = listOf(busy(TOMORROW, 9, 30, 11, 0))

        vm.send()
        collect(vm)

        val form = edit(vm)
        assertEquals(UiText.Res(MapStrings.map_book_error_overlap, listOf("09:30", "11:00")), form.timeError)
        assertEquals(emptyList(), gateway.booked)
    }

    @Test
    fun aBookingWaitingForApprovalSaysItIsSent() = runTest(main.dispatcher) {
        gateway.bookAnswer = RoomBookingWrite.Booked(7, OwnRoomBooking.SENT)
        // A seat of the quiet coworking, a category of group 4.
        availability.rooms[262L] = COWORKING.copy(categoryId = 1262)
        val vm = viewModel()

        val result = book(vm)
        assertEquals(FormOutcome.BOOKED, result.outcome)
        assertEquals(UiText.Res(MapStrings.map_book_sent), result.title)
    }

    @Test
    fun myItmosRefusalIsShownAndTheFormComesBackAsItWas() = runTest(main.dispatcher) {
        gateway.bookAnswer = RoomBookingWrite.Refused(RoomBookingRefusal.Said("Аудитория закрыта"))
        val vm = viewModel()

        val result = book(vm)
        assertEquals(FormOutcome.REFUSED, result.outcome)
        assertEquals(RoomBookingTexts.refusal(RoomBookingRefusal.Said("Аудитория закрыта")), result.text)

        vm.back()
        collect(vm)
        assertEquals("Семинар", edit(vm).name)
        assertEquals(1, gateway.booked.size)
    }

    @Test
    fun aLostAnswerIsCheckedNeverSentAgain() = runTest(main.dispatcher) {
        gateway.bookAnswer = RoomBookingWrite.Unconfirmed
        val vm = viewModel()

        val result = book(vm)
        assertEquals(FormOutcome.UNCONFIRMED, result.outcome)
        vm.send()
        vm.check()
        collect(vm)
        assertEquals(1, gateway.checked.size)
        assertEquals(FormOutcome.UNCONFIRMED, assertIs<RoomBookingFormContent.Result>(vm.uiState.value.content).outcome)

        gateway.checkAnswer = RoomBookingWrite.Booked(9, OwnRoomBooking.AGREED)
        vm.check()
        collect(vm)
        assertEquals(FormOutcome.BOOKED, assertIs<RoomBookingFormContent.Result>(vm.uiState.value.content).outcome)
        assertEquals(1, gateway.booked.size)
    }

    @Test
    fun theSheetDoesNotCloseWhileABookingIsOnItsWay() = runTest(main.dispatcher) {
        val hold = CompletableDeferred<Unit>()
        gateway.hold = hold
        val vm = viewModel()
        fill(vm)
        vm.next()
        vm.send()
        collect(vm)

        assertTrue(assertIs<RoomBookingFormContent.Confirm>(vm.uiState.value.content).sending)
        assertFalse(vm.uiState.value.canClose)
        hold.complete(Unit)
        collect(vm)
        assertTrue(vm.uiState.value.canClose)
    }

    @Test
    fun theDemoSaysBookingIsUnavailable() = runTest(main.dispatcher) {
        gateway.bookAnswer = RoomBookingWrite.Failed(AppError.DemoUnavailable)

        val result = book(viewModel())

        assertEquals(FormOutcome.FAILED, result.outcome)
        assertEquals(AppError.DemoUnavailable.toUiText(), result.text)
    }

    @Test
    fun aClassroomAndAHallAreBookedThroughTheSameForm() = runTest(main.dispatcher) {
        // A classroom of the classroom pool (competing requests, from tomorrow for two days) and an assembly hall
        // (five days ahead, 10 to 300 people): the form and the request are the same as a coworking's.
        val rooms = listOf(
            BookableRoom(262, 2, minDays = 1, maxDays = 3, competingRequests = true, maxCapacity = 40),
            BookableRoom(262, 3, minDays = 0, maxDays = 5, minCapacity = 10, maxCapacity = 300),
        )
        for (room in rooms) {
            availability.rooms[262L] = room
            gateway.booked.clear()
            val vm = viewModel()
            assertEquals(room.window(TODAY)!!.days, edit(vm).days.map { it.date })
            fill(vm)
            vm.setParticipants("${room.fewestParticipants + 2}")
            vm.next()
            collect(vm)
            assertIs<RoomBookingFormContent.Confirm>(vm.uiState.value.content)
            vm.send()
            collect(vm)

            val request = gateway.booked.single()
            assertEquals(RoomBookingRequest(262, LocalDateTime(TOMORROW, LocalTime(9, 0)), LocalDateTime(TOMORROW, LocalTime(10, 0)), "Семинар", room.fewestParticipants + 2, "+7 (912) 345-67-89"), request)
            assertEquals(FormOutcome.BOOKED, assertIs<RoomBookingFormContent.Result>(vm.uiState.value.content).outcome)
        }
    }

    @Test
    fun aRoomNoLongerListedHasNoForm() = runTest(main.dispatcher) {
        availability.rooms.clear()
        assertEquals(RoomBookingFormContent.Unavailable(UiText.Res(MapStrings.map_book_unavailable)), content(viewModel()))

        availability.fail = true
        assertEquals(RoomBookingFormContent.Failed(AppError.Network.toUiText()), content(viewModel()))
    }

    @Test
    fun theFormSurvivesProcessDeathButThePhoneIsNotKept() = runTest(main.dispatcher) {
        val handle = handle()
        val vm = viewModel(handle)
        fill(vm)
        vm.pickDate(LocalDate(2026, 12, 17))
        collect(vm)
        vm.pickStart(LocalTime(11, 0))
        collect(vm)

        gateway.phone = null
        val again = edit(viewModel(handle))

        assertEquals(LocalDate(2026, 12, 17), again.days.single { it.selected }.date)
        assertEquals(LocalTime(11, 0), again.start)
        assertEquals("Семинар", again.name)
        assertEquals("4", again.participants)
        assertEquals("", again.phone)
        assertTrue(handle.keys().none { key -> handle.get<Any>(key).toString().contains("912") })
    }

    @Test
    fun typedDetailsAskBeforeTheFormCloses() = runTest(main.dispatcher) {
        val vm = viewModel()
        edit(vm)
        assertFalse(vm.hasChanges())

        vm.setName("С")
        assertTrue(vm.hasChanges())
    }

    private fun TestScope.fill(vm: RoomBookingFormViewModel) {
        edit(vm)
        vm.pickStart(LocalTime(9, 0))
        vm.setName("Семинар")
        vm.setParticipants("4")
        vm.setPhone("8 912 345 67 89")
        collect(vm)
    }

    private fun TestScope.book(vm: RoomBookingFormViewModel): RoomBookingFormContent.Result {
        fill(vm)
        vm.next()
        collect(vm)
        vm.send()
        collect(vm)
        return assertIs(vm.uiState.value.content)
    }

    private fun TestScope.edit(vm: RoomBookingFormViewModel): RoomBookingFormContent.Edit = assertIs(content(vm))

    private fun TestScope.content(vm: RoomBookingFormViewModel): RoomBookingFormContent {
        collect(vm)
        return vm.uiState.value.content
    }

    private fun TestScope.collect(vm: RoomBookingFormViewModel) {
        backgroundScope.launch { vm.uiState.collect {} }
        testScheduler.advanceUntilIdle()
    }

    private fun handle(date: LocalDate = TOMORROW) =
        SavedStateHandle(RoomBookingFormViewModel.argsOf(RoomBookingFormArgs(262, "1419", "Кронверкский пр., 49", 3, date.toString())))

    private fun viewModel(date: LocalDate = TOMORROW) = viewModel(handle(date))

    private fun viewModel(handle: SavedStateHandle) = RoomBookingFormViewModel(handle, availability, gateway, TIME)

    private class FakeAvailability(rooms: Map<Long, BookableRoom>) : RoomAvailabilityRepository {
        val rooms = rooms.toMutableMap()
        val busy = mutableMapOf<LocalDate, List<BusyInterval>>()
        val days = mutableListOf<LocalDate>()
        var fail = false

        override suspend fun bookable(rooms: List<MapRoom>): AppResult<Map<Long, BookableRoom>> = AppResult.Success(this.rooms)

        override suspend fun room(isuRoomId: Long): AppResult<BookableRoom?> =
            if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(rooms[isuRoomId])

        override suspend fun busy(room: BookableRoom, date: LocalDate): AppResult<List<BusyInterval>> {
            days += date
            return AppResult.Success(busy[date].orEmpty())
        }
    }

    private companion object {
        val MOSCOW = TimeZone.of("Europe/Moscow")
        val TODAY = LocalDate(2026, 12, 15)
        val TOMORROW = LocalDate(2026, 12, 16)
        val COWORKING = BookableRoom(262, 1, minDays = 0, maxDays = 7, minCapacity = 2, maxCapacity = 6)

        val TIME = object : AcademicTimeProvider {
            override val timeZone: TimeZone = MOSCOW

            override fun today(): LocalDate = TODAY

            override fun now(): Instant = LocalDateTime(TODAY, LocalTime(12, 10)).toInstant(MOSCOW)
        }

        fun busy(date: LocalDate, fromHour: Int, fromMinute: Int, toHour: Int, toMinute: Int) = BusyInterval(
            LocalDateTime(date, LocalTime(fromHour, fromMinute)).toInstant(MOSCOW),
            LocalDateTime(date, LocalTime(toHour, toMinute)).toInstant(MOSCOW),
        )
    }
}
