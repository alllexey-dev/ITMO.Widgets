package dev.alllexey.itmowidgets.feature.mycontacts.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContacts
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactsRead
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.FakeMyContactsRepository.Companion.EMAIL
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.FakeMyContactsRepository.Companion.LIST
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.FakeMyContactsRepository.Companion.TELEGRAM
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class MyContactsViewModelTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun loadsThenShowsTheRowsWithTheirEditors() = runTest(main.dispatcher) {
        val repository = FakeMyContactsRepository()
        val viewModel = MyContactsViewModel(repository)

        viewModel.start()
        runCurrent()
        assertEquals(MyContactsStatus.Loading, viewModel.uiState.value.status)
        assertNull(viewModel.uiState.value.addRoute, "nothing to add to before ISU answered")

        repository.answer(AppResult.Success(MyContactsRead.Ready(LIST)))
        advanceUntilIdle()

        val ready = viewModel.uiState.value.status as MyContactsStatus.Ready
        assertEquals(LIST.contacts.map(MyContactRow::of), ready.rows)
        assertEquals(AppRoutes.MyContactEditor("9100001"), ready.rows.first().route)
        assertEquals(AppRoutes.MyContactEditor(), viewModel.uiState.value.addRoute)
        assertEquals(AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE), viewModel.uiState.value.isuRoute)
    }

    @Test
    fun aListAlreadyReadStaysWhileTheScreenReadsAgain() = runTest(main.dispatcher) {
        val repository = FakeMyContactsRepository(MyContacts(listOf(EMAIL)))
        val viewModel = MyContactsViewModel(repository)

        viewModel.start()
        runCurrent()
        assertEquals(MyContactsStatus.Ready(listOf(MyContactRow.of(EMAIL)), true), viewModel.uiState.value.status)

        viewModel.start()
        runCurrent()
        assertEquals(listOf("load"), repository.calls, "a read in progress is joined")
    }

    @Test
    fun aChangeInTheEditorReachesTheList() = runTest(main.dispatcher) {
        val repository = FakeMyContactsRepository()
        val viewModel = MyContactsViewModel(repository)
        viewModel.start()
        repository.answer(AppResult.Success(MyContactsRead.Ready(LIST)))
        advanceUntilIdle()

        repository.contacts.value = MyContacts(listOf(TELEGRAM), socialEditable = true)
        advanceUntilIdle()

        assertEquals(MyContactsStatus.Ready(listOf(MyContactRow.of(TELEGRAM)), true), viewModel.uiState.value.status)
    }

    @Test
    fun everyOutcomeOfAReadHasItsState() = runTest(main.dispatcher) {
        val outcomes = listOf(
            AppResult.Success(MyContactsRead.SignInRequired) to MyContactsStatus.SignInRequired,
            AppResult.Success(MyContactsRead.Unreadable) to MyContactsStatus.Unreadable,
            AppResult.Failure(AppError.Network) to MyContactsStatus.Failed(AppError.Network),
            AppResult.Success(MyContactsRead.Ready(MyContacts(emptyList(), socialEditable = false))) to
                MyContactsStatus.Ready(emptyList(), socialEditable = false),
        )
        outcomes.forEach { (result, status) ->
            val repository = FakeMyContactsRepository()
            val viewModel = MyContactsViewModel(repository)
            viewModel.start()
            repository.answer(result)
            advanceUntilIdle()
            assertEquals(status, viewModel.uiState.value.status)
        }
    }

    @Test
    fun aFailedReadIsNotHiddenByAnEarlierList() = runTest(main.dispatcher) {
        val repository = FakeMyContactsRepository(LIST)
        val viewModel = MyContactsViewModel(repository)

        viewModel.start()
        repository.answer(AppResult.Failure(AppError.Network))
        advanceUntilIdle()

        assertEquals(MyContactsStatus.Failed(AppError.Network), viewModel.uiState.value.status)
    }
}
