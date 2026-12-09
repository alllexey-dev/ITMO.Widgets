package dev.alllexey.itmowidgets.feature.seaccount.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountAccess
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeAccountRepository
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SeAccountViewModelTest {

    private val main = TestMainDispatcher()
    private val repository = FakeSeAccountRepository()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun showsLoadingUntilThePageAnswersThenTheCredentials() = runTest(main.dispatcher) {
        val viewModel = SeAccountViewModel(repository)

        viewModel.start()
        runCurrent()
        assertEquals(SeAccountUiState(status = SeAccountStatus.Loading), viewModel.uiState.value)

        repository.answer(AppResult.Success(SeAccountAccess.Ready(NEW)))
        advanceUntilIdle()
        assertEquals(SeAccountUiState(status = SeAccountStatus.Ready(NEW)), viewModel.uiState.value)
        assertEquals(NEW, viewModel.uiState.value.credentials)
    }

    @Test
    fun everyStartReadsThePageAgainAndHidesTheEarlierAnswerMeanwhile() = runTest(main.dispatcher) {
        val viewModel = SeAccountViewModel(repository)
        viewModel.start()
        repository.answer(AppResult.Success(SeAccountAccess.Ready(OLD)))
        advanceUntilIdle()

        viewModel.start()
        runCurrent()

        assertEquals(2, repository.loads)
        assertEquals(SeAccountUiState(status = SeAccountStatus.Loading), viewModel.uiState.value)
        assertNull(viewModel.uiState.value.credentials)
    }

    @Test
    fun aFailedReadShowsTheErrorAndNoEarlierPassword() = runTest(main.dispatcher) {
        val viewModel = SeAccountViewModel(repository)
        viewModel.start()
        repository.answer(AppResult.Success(SeAccountAccess.Ready(OLD)))
        advanceUntilIdle()

        viewModel.start()
        repository.answer(AppResult.Failure(AppError.Network))
        advanceUntilIdle()

        assertEquals(SeAccountUiState(status = SeAccountStatus.Failed(AppError.Network)), viewModel.uiState.value)
        assertNull(viewModel.uiState.value.credentials)
    }

    @Test
    fun theSheetShowsWhatThePageSaid() = runTest(main.dispatcher) {
        val cases = listOf(
            AppResult.Success(SeAccountAccess.NoAccount) to SeAccountStatus.NoAccount,
            AppResult.Success(SeAccountAccess.SignInRequired) to SeAccountStatus.SignInRequired,
            AppResult.Failure(AppError.Network) to SeAccountStatus.Failed(AppError.Network),
        )
        cases.forEach { (result, status) ->
            val repository = FakeSeAccountRepository().apply { answer(result) }
            val viewModel = SeAccountViewModel(repository)

            viewModel.start()
            advanceUntilIdle()

            assertEquals(SeAccountUiState(status = status), viewModel.uiState.value)
        }
    }

    @Test
    fun thePasswordIsHiddenUntilShownAndAStartInProgressIsJoined() = runTest(main.dispatcher) {
        val viewModel = SeAccountViewModel(repository)
        assertFalse(viewModel.uiState.value.passwordShown)

        viewModel.togglePassword()
        assertTrue(viewModel.uiState.value.passwordShown)

        viewModel.start()
        viewModel.start()
        runCurrent()
        assertEquals(1, repository.loads)
    }

    /** A load waits for [answer]; an answer given before it is the next load's. */
    private class FakeSeAccountRepository : SeAccountRepository {
        private val queued = ArrayDeque<AppResult<SeAccountAccess>>()
        private var waiting: CompletableDeferred<AppResult<SeAccountAccess>>? = null
        var loads = 0

        fun answer(result: AppResult<SeAccountAccess>) {
            waiting?.takeIf { it.isActive }?.complete(result) ?: queued.addLast(result)
        }

        override suspend fun load(): AppResult<SeAccountAccess> {
            loads++
            queued.removeFirstOrNull()?.let { return it }
            return CompletableDeferred<AppResult<SeAccountAccess>>().also { waiting = it }.await()
        }
    }

    private companion object {
        val OLD = SeCredentials("s123456", "Abcd(1111")
        val NEW = SeCredentials("s123456", "Abcd(2222")
    }
}
