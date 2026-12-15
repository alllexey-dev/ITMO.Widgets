package dev.alllexey.itmowidgets.feature.booking.presentation

import dev.alllexey.itmowidgets.core.booking.RoomBookingRefusal
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeRoomBookingGateway
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.booking.BookingHarness
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.booking.BookingPlurals
import dev.alllexey.itmowidgets.shared.feature.booking.BookingStrings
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
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/** `Брони аудиторий` over my.itmo. Now is Tuesday 15 December 2026, 12:00 in Moscow; the student is ISU 100001. */
class RoomBookingsViewModelTest {

    private val main = TestMainDispatcher()
    private lateinit var harness: BookingHarness

    @BeforeTest
    fun setUp() {
        main.install()
        harness = BookingHarness(main.dispatcher)
    }

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun upcomingBookingsComeNearestFirstAndThePastLatestFirstWhateverMyItmosOrder() = runTest(main.dispatcher) {
        val shown = shown(viewModel().also { advanceUntilIdle() }.uiState.value)

        assertEquals(listOf(9704L, 9702L, 9705L), shown.upcoming.map { it.id })
        // The cancelled booking of 17 December is past although its day is ahead: it is no longer active.
        assertEquals(listOf(9703L, 9701L, 9706L), shown.past.map { it.id })
        assertFalse(shown.pastExpanded)
        assertEquals(listOf(BookingHarness.MY_BOOKINGS), harness.paths())
    }

    @Test
    fun aBookingTheStudentCoBooksNamesItsOrganizerAndTheOtherCoBookersButNotTheStudent() = runTest(main.dispatcher) {
        val card = shown(viewModel().also { advanceUntilIdle() }.uiState.value).upcoming.first()

        assertEquals(
            RoomBookingCard(
                id = 9704,
                room = UiText.Dynamic("Синтетическая переговорная"),
                place = UiText.Joined(
                    listOf(UiText.Res(BookingStrings.booking_room_number, listOf("0001")), UiText.Dynamic("Синтетический корпус")),
                    ", ",
                ),
                time = UiText.Dynamic("ср, 16 дек., 16:00–18:00"),
                event = UiText.Joined(
                    listOf(UiText.Dynamic("Синтетическая бронь"), UiText.Plural(BookingPlurals.booking_participants, 3, listOf(3))),
                    ", ",
                ),
                people = listOf(
                    UiText.Res(BookingStrings.booking_organizer, listOf("Тестова Т.${NBSP}Т.")),
                    UiText.Res(BookingStrings.booking_co_bookers, listOf("Примеров П.${NBSP}П.")),
                ),
                status = UiText.Res(BookingStrings.booking_status_sent),
                tone = BookingTone.NEUTRAL,
            ),
            card,
        )
    }

    @Test
    fun anOwnAgreedBookingListsItsCoBookersAndReadsAsDone() = runTest(main.dispatcher) {
        val card = shown(viewModel().also { advanceUntilIdle() }.uiState.value).upcoming.single { it.id == 9702L }

        assertEquals(listOf(UiText.Res(BookingStrings.booking_co_bookers, listOf("Примеров П.${NBSP}П."))), card.people)
        assertEquals(UiText.Res(BookingStrings.booking_status_agreed), card.status)
        assertEquals(BookingTone.DONE, card.tone)
    }

    @Test
    fun anEndBeforeTheStartIsLeftOutAndTheBookingCountsFromItsStart() = runTest(main.dispatcher) {
        val card = shown(viewModel().also { advanceUntilIdle() }.uiState.value).upcoming.single { it.id == 9705L }

        assertEquals(UiText.Res(BookingStrings.booking_time_from, listOf("сб, 19 дек.", "15:00")), card.time)
        assertEquals(UiText.Res(BookingStrings.booking_status_under_review), card.status)
    }

    @Test
    fun aStatusTheAppDoesNotKnowShowsMyItmosNameAndThePastFoldsOut() = runTest(main.dispatcher) {
        val viewModel = viewModel().also { advanceUntilIdle() }
        viewModel.togglePast()
        advanceUntilIdle()

        val shown = shown(viewModel.uiState.value)
        assertTrue(shown.pastExpanded)
        val unknown = shown.past.single { it.id == 9706L }
        assertEquals(UiText.Dynamic("архивная"), unknown.status)
        assertEquals(BookingTone.NEUTRAL, unknown.tone)
        assertEquals(UiText.Res(BookingStrings.booking_status_cancelled), shown.past.first().status)
        assertEquals(UiText.Res(BookingStrings.booking_status_done), shown.past[1].status)
    }

    @Test
    fun noBookingAndANullListBothReadAsNone() = runTest(main.dispatcher) {
        for (answer in listOf("my-empty.json", "my-null.json")) {
            harness.answer = answer
            assertEquals(RoomBookingsContent.NoBookings, viewModel().also { advanceUntilIdle() }.uiState.value.content, answer)
        }
    }

    @Test
    fun offlineAfterARestartTheStoredAnswerShowsWithItsAge() = runTest(main.dispatcher) {
        viewModel().also { advanceUntilIdle() }

        harness.offline = true
        harness.clock.advanceBy(2.hours)
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(3, shown(state).upcoming.size)
        assertEquals(UiText.Res(CoreStrings.common_updated_hours, listOf(2)), state.stale)
    }

    @Test
    fun anItmoErrorKeepsTheLastAnswerAndAPullThatWorksDropsTheAge() = runTest(main.dispatcher) {
        viewModel().also { advanceUntilIdle() }
        harness.answer = "error.json"

        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(UiText.Res(CoreStrings.common_updated_now), viewModel.uiState.value.stale)

        harness.answer = "my.json"
        viewModel.refresh(RefreshMode.Pull)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.stale)
    }

    @Test
    fun withNothingStoredAFailureIsTheScreenAndRetryLoads() = runTest(main.dispatcher) {
        harness.offline = true
        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(RoomBookingsContent.Failed(AppError.Network.toUiText()), viewModel.uiState.value.content)

        harness.offline = false
        viewModel.refresh(RefreshMode.Force)
        advanceUntilIdle()
        assertIs<RoomBookingsContent.Shown>(viewModel.uiState.value.content)
    }

    @Test
    fun anUndecodableAnswerIsARetriableErrorThatStoresNothing() = runTest(main.dispatcher) {
        harness.answer = "my-garbled.json"

        val result = harness.repository().refresh()

        assertIs<AppError.Unknown>((result as AppResult.Failure).error)
        assertFalse(harness.files.exists("${BookingHarness.DIRECTORY}/bookings.json".toPath()))
    }

    @Test
    fun theStoredFileKeepsNoPhoneIsuNumberOrRoomPassword() = runTest(main.dispatcher) {
        harness.repository().refresh()

        val stored = harness.files.read("${BookingHarness.DIRECTORY}/bookings.json".toPath()) { readUtf8() }
        for (secret in listOf("+7", "100002", "100003", "synthetic-secret", "Тестов Тест")) {
            assertFalse(secret in stored, secret)
        }
    }

    @Test
    fun signOutRemovesTheAnswerAndOneThatLandsAfterItIsDropped() = runTest(main.dispatcher) {
        val repository = harness.repository()
        repository.refresh()

        harness.beforeAnswer = { repository.clearSessionData() }
        repository.refresh()

        assertFalse(harness.files.exists(BookingHarness.DIRECTORY.toPath()))
        assertEquals(
            RoomBookingsContent.Loading,
            RoomBookingsViewModel(repository, FakeRoomBookingGateway(), harness.time).uiState.value.content,
        )
    }

    @Test
    fun anotherAccountsFileAndACorruptFileAreRemoved() = runTest(main.dispatcher) {
        harness.repository().refresh()
        harness.isu = 100009
        harness.offline = true

        assertEquals(
            RoomBookingsContent.Failed(AppError.Network.toUiText()),
            viewModel().also { advanceUntilIdle() }.uiState.value.content,
        )
        assertFalse(harness.files.exists("${BookingHarness.DIRECTORY}/bookings.json".toPath()))

        harness.files.createDirectories(BookingHarness.DIRECTORY.toPath())
        harness.files.write("${BookingHarness.DIRECTORY}/bookings.json".toPath()) { writeUtf8("{not json") }
        assertEquals(
            RoomBookingsContent.Failed(AppError.Network.toUiText()),
            viewModel().also { advanceUntilIdle() }.uiState.value.content,
        )
        assertFalse(harness.files.exists("${BookingHarness.DIRECTORY}/bookings.json".toPath()))
    }

    @Test
    fun onlyTheStudentsOwnBookingsBeforeTheirStartOfferCancelling() = runTest(main.dispatcher) {
        val shown = shown(viewModel().also { advanceUntilIdle() }.uiState.value)

        // 9702 agreed and 9705 under review are the student's; 9704 is co-booked; the past offer nothing.
        assertEquals(listOf(9702L, 9705L), (shown.upcoming + shown.past).filter { it.cancellable }.map { it.id })
    }

    @Test
    fun cancellingAsksFirstAndSaysHowItEnded() = runTest(main.dispatcher) {
        val gateway = FakeRoomBookingGateway()
        val vm = viewModel(gateway).also { advanceUntilIdle() }
        val events = mutableListOf<RoomBookingsEvent>()
        backgroundScope.launch { vm.events.collect { events += it } }

        vm.askCancel(9704)
        advanceUntilIdle()
        assertNull(vm.uiState.value.cancelQuestion)

        vm.askCancel(9702)
        advanceUntilIdle()
        val question = assertNotNull(vm.uiState.value.cancelQuestion)
        assertEquals(9702L, question.bookingId)
        assertTrue("12:00" in question.text.toString() && "Синтетическая переговорная" in question.text.toString())
        vm.dismissCancel()
        advanceUntilIdle()
        assertNull(vm.uiState.value.cancelQuestion)
        assertEquals(emptyList(), gateway.cancelled)

        vm.askCancel(9702)
        vm.confirmCancel()
        advanceUntilIdle()

        assertEquals(listOf(9702L), gateway.cancelled)
        assertEquals(listOf<RoomBookingsEvent>(RoomBookingsEvent.Message(UiText.Res(CoreStrings.room_booking_cancelled))), events)
        assertNull(vm.uiState.value.cancelQuestion)
    }

    @Test
    fun aRowShowsItsCancellationOnItsWayAndARefusalAsMyItmoWroteIt() = runTest(main.dispatcher) {
        val hold = CompletableDeferred<Unit>()
        val gateway = FakeRoomBookingGateway(cancelAnswer = RoomBookingWrite.Refused(RoomBookingRefusal.Said("Нельзя")))
        gateway.hold = hold
        val vm = viewModel(gateway).also { advanceUntilIdle() }
        val events = mutableListOf<RoomBookingsEvent>()
        backgroundScope.launch { vm.events.collect { events += it } }

        vm.askCancel(9702)
        vm.confirmCancel()
        advanceUntilIdle()
        assertTrue(shown(vm.uiState.value).upcoming.first { it.id == 9702L }.cancelling)
        // A second tap while it is on its way sends nothing.
        vm.askCancel(9702)
        vm.confirmCancel()

        hold.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(9702L), gateway.cancelled)
        assertFalse(shown(vm.uiState.value).upcoming.first { it.id == 9702L }.cancelling)
        assertEquals(listOf<RoomBookingsEvent>(RoomBookingsEvent.Message(UiText.Res(CoreStrings.room_booking_said, listOf("Нельзя")))), events)
    }

    private fun viewModel(gateway: FakeRoomBookingGateway = FakeRoomBookingGateway()) =
        RoomBookingsViewModel(harness.repository(), gateway, harness.time)

    private fun shown(state: RoomBookingsUiState): RoomBookingsContent.Shown = assertIs(state.content)

    private companion object {
        const val NBSP = '\u00A0'
    }
}
