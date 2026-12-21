package dev.alllexey.itmowidgets.feature.debug.presentation

import dev.alllexey.itmowidgets.core.testing.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.debug.domain.BookingVerdict
import dev.alllexey.itmowidgets.feature.debug.domain.CoachBookingCheck
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoachCheckViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val today = LocalDate(2026, 10, 5)
    private val yesterday = LocalDate(2026, 10, 4)

    @Test
    fun onlyExplicitConsentChecksTheSelectedPastDayOnce() = runTest {
        val calls = mutableListOf<Pair<LocalDate, Long>>()
        val vm = CoachCheckViewModel(today, CoachBookingCheck { day, coach ->
            calls += day to coach
            delay(1175)
            BookingVerdict.Confirmed
        }, testScheduler.timeSource)
        val day = LocalDate(2026, 9, 30)
        vm.confirm()
        vm.coach("0")
        vm.confirm()
        vm.day(today)
        vm.day(LocalDate(2026, 10, 6))
        assertEquals(yesterday, vm.uiState.value.day)
        vm.day(day)
        vm.coach("200002")
        advanceUntilIdle()
        assertTrue(calls.isEmpty())
        vm.confirm()
        vm.confirm()
        vm.day(yesterday)
        vm.coach("200003")
        runCurrent()
        assertTrue(vm.uiState.value.checking)
        advanceUntilIdle()
        vm.confirm()
        assertEquals(listOf(day to 200002L), calls)
        assertEquals(BookingVerdict.Confirmed, vm.uiState.value.verdict)
        assertEquals(1175L, vm.uiState.value.elapsedMillis)
        vm.reset()
        advanceUntilIdle()
        assertEquals(1, calls.size)
        assertEquals(CoachCheckState(today, day, "200002"), vm.uiState.value)
    }

    @Test
    fun cancelledReplyCannotOverwriteTheNextCheck() = runTest {
        var calls = 0
        val vm = CoachCheckViewModel(today, CoachBookingCheck { _, _ ->
            if (++calls == 1) {
                withContext(NonCancellable) { delay(1000) }
                BookingVerdict.Confirmed
            } else {
                BookingVerdict.Unconfirmed
            }
        }, testScheduler.timeSource)
        vm.coach("200002")
        vm.confirm()
        runCurrent()
        vm.reset()
        assertNull(vm.uiState.value.verdict)
        vm.coach("200003")
        vm.confirm()
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals("200003", vm.uiState.value.coach)
        assertEquals(BookingVerdict.Unconfirmed, vm.uiState.value.verdict)
    }

    @Test
    fun timeoutAndFailureDoNotRetryOrShowRawErrors() = runTest {
        var calls = 0
        val vm = CoachCheckViewModel(today, CoachBookingCheck { _, _ ->
            if (++calls == 1) awaitCancellation()
            error("test failure")
        }, testScheduler.timeSource)
        vm.coach("200002")
        vm.confirm()
        advanceUntilIdle()
        assertEquals(BookingVerdict.TimedOut, vm.uiState.value.verdict)
        assertEquals(30000L, vm.uiState.value.elapsedMillis)
        assertFalse(vm.uiState.value.canCheck)
        assertEquals(1, calls)
        vm.reset()
        vm.confirm()
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(BookingVerdict.Failed, vm.uiState.value.verdict)
        assertFalse(vm.uiState.value.toString().contains("test failure"))
    }
}
