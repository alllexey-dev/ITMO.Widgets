package dev.alllexey.itmowidgets.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.presentation.RefreshTracker
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBooking
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingRepository
import dev.alllexey.itmowidgets.feature.booking.domain.RoomBookingsAnswer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The `Брони аудиторий` screen: the stored answer at once, a refresh from my.itmo on creation, and the stored answer
 * with its age when that refresh fails; [time] gives the moment the bookings are split into upcoming and past and the
 * Moscow dates they are shown in. An own booking that my.itmo still lets the student cancel offers `Отменить бронь`
 * after a question; the cancellation goes through [gateway] (the same write as the campus map's), which reads the
 * bookings again, and a snackbar says how it ended.
 */
class RoomBookingsViewModel(
    private val repository: RoomBookingRepository,
    private val gateway: RoomBookingGateway,
    private val time: AcademicTimeProvider,
) : ViewModel() {

    private val refreshes = RefreshTracker(viewModelScope)

    /** The last refresh's failure; null while none failed or after one succeeded. */
    private val failure = MutableStateFlow<AppError?>(null)

    private val pastExpanded = MutableStateFlow(false)

    /** The answer on screen, for the question and the cancellation. */
    private var shown: RoomBookingsAnswer? = null

    /** The bookings being cancelled now, and the question on screen. */
    private val cancelling = MutableStateFlow(emptySet<Long>())
    private val question = MutableStateFlow<CancelQuestion?>(null)

    private val effects = EventQueue<RoomBookingsEvent>()
    val events: Flow<RoomBookingsEvent> = effects.events

    val uiState: StateFlow<RoomBookingsUiState> = combine(
        combine(repository.observe().onEach { shown = it }.onStart { emit(null) }, failure, ::Pair),
        refreshes.refreshing,
        pastExpanded,
        cancelling,
        question,
    ) { (answer, error), refreshing, expanded, busy, asked ->
        RoomBookingsPresenter.present(answer, error, refreshing, time, expanded, busy).copy(cancelQuestion = asked)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RoomBookingsUiState())

    init {
        refresh(RefreshMode.Silent)
    }

    /** Lists or folds `Прошедшие и отменённые`. */
    fun togglePast() {
        pastExpanded.update { !it }
    }

    /** `Отменить бронь` on the row of [bookingId]: asks first, while the booking still offers it. */
    fun askCancel(bookingId: Long) {
        val booking = cancellable(bookingId) ?: return
        question.value = CancelQuestion(bookingId, RoomBookingsPresenter.cancelText(booking, time.timeZone, time.today()))
    }

    /** `Назад` in the question. */
    fun dismissCancel() {
        question.value = null
    }

    /** `Отменить бронь` in the question: cancels once, only while the booking still offers it now. */
    fun confirmCancel() {
        val asked = question.value ?: return
        question.value = null
        if (cancellable(asked.bookingId) == null || asked.bookingId in cancelling.value) return
        cancelling.update { it + asked.bookingId }
        viewModelScope.launch {
            val text = when (val result = gateway.cancel(asked.bookingId)) {
                RoomBookingWrite.Cancelled -> RoomBookingTexts.cancelled
                is RoomBookingWrite.Refused -> RoomBookingTexts.refusal(result.reason)
                is RoomBookingWrite.Failed -> result.error.toUiText()
                is RoomBookingWrite.Booked, RoomBookingWrite.Unconfirmed -> null
            }
            cancelling.update { it - asked.bookingId }
            text?.let { effects.send(RoomBookingsEvent.Message(it)) }
        }
    }

    /** A pull, or `Повторить` with [RefreshMode.Force]. */
    fun refresh(mode: RefreshMode = RefreshMode.Pull) {
        refreshes.launch(mode) {
            failure.value = (repository.refresh() as? AppResult.Failure)?.error
        }
    }

    /** The stored booking [bookingId] while my.itmo still lets the student cancel it now. */
    private fun cancellable(bookingId: Long): RoomBooking? = shown?.bookings
        ?.firstOrNull { it.id == bookingId }
        ?.takeIf { RoomBookingsPresenter.canCancel(it, time.now()) }
}
