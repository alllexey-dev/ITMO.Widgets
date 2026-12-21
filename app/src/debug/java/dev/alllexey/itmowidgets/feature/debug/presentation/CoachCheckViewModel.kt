package dev.alllexey.itmowidgets.feature.debug.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.feature.debug.domain.BookingVerdict
import dev.alllexey.itmowidgets.feature.debug.domain.CoachBookingCheck
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate

/** One consent for one immutable question. No saved state, retries or check on entry. */
internal class CoachCheckViewModel(
    today: LocalDate,
    private val probe: CoachBookingCheck,
    private val timer: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val state = MutableStateFlow(CoachCheckState(today))
    val uiState: StateFlow<CoachCheckState> = state.asStateFlow()
    private var active: Job? = null

    fun day(value: LocalDate) {
        val current = state.value
        if (current.editable && value < current.today) state.value = current.copy(day = value)
    }

    fun coach(input: String) {
        val current = state.value
        val value = input.trim()
        if (current.editable && value.length <= 10 && value.all { it in '0'..'9' }) {
            state.value = current.copy(coach = value)
        }
    }

    fun confirm() {
        val request = state.value
        if (!request.canCheck) return
        state.value = request.copy(checking = true)
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val start = timer.markNow()
            val verdict = try {
                withTimeoutOrNull(30.seconds) { probe.check(request.day, request.coach.toLong()) }
                    ?: BookingVerdict.TimedOut
            } catch (_: CancellationException) {
                ensureActive()
                BookingVerdict.Failed
            } catch (_: Exception) {
                BookingVerdict.Failed
            }
            ensureActive()
            state.value = request.copy(verdict = verdict, elapsedMillis = start.elapsedNow().inWholeMilliseconds)
            active = null
        }
        active = job
        job.start()
    }

    fun reset() {
        active?.cancel()
        active = null
        state.value = state.value.copy(checking = false, verdict = null, elapsedMillis = 0)
    }
}
