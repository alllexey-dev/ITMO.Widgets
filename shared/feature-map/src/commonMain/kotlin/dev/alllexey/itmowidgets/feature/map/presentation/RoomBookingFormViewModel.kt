package dev.alllexey.itmowidgets.feature.map.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.booking.RoomBookingPhone
import dev.alllexey.itmowidgets.core.booking.RoomBookingRequest
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.friend.FriendRepository
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingDraft
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingRules
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlot
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.domain.booking.SlotState
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.Json

/**
 * The booking form of a room of the campus map (docs/features/map.md "Booking"), opened from the room card with the
 * picked day ([RoomBookingFormArgs]).
 *
 * The room's rules (horizon, capacity, competing requests) come from [availability]'s catalog, the day's busy time is read anew
 * for every day picked and once more right before sending. The phone starts from MyITMO's (`users/status`, through
 * [gateway]) and may be changed. `Далее` checks [BookingRules] and shows what will be sent; `Забронировать` there sends
 * it once through [gateway], which never retries: a lost answer is looked for in `bookings/my`
 * ([FormOutcome.UNCONFIRMED], [check]). The picked day, the times, the name and the participants survive process
 * death in [savedStateHandle]; the phone and co-bookers stay in memory only.
 */
class RoomBookingFormViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val availability: RoomAvailabilityRepository,
    private val gateway: RoomBookingGateway,
    private val time: AcademicTimeProvider,
    private val friends: FriendRepository,
    private val backend: BackendGate,
    private val sessions: SessionRepository,
) : ViewModel() {

    private val session = sessions.state.value
    private val owner = (session as? SessionState.SignedIn)?.takeUnless { it.demo }?.user?.isu?.takeIf { it > 0 }
    private val args: RoomBookingFormArgs = requireNotNull(savedStateHandle.get<String>(ARG)?.let(::decode)) { "No form arguments" }
    private val model = MutableStateFlow(
        Model(
            date = savedStateHandle.get<String>(KEY_DATE)?.let(LocalDate::parse) ?: LocalDate.parse(args.date),
            start = savedStateHandle.get<String>(KEY_START)?.let(LocalTime::parse),
            end = savedStateHandle.get<String>(KEY_END)?.let(LocalTime::parse),
            name = savedStateHandle.get<String>(KEY_NAME).orEmpty(),
            participants = savedStateHandle.get<String>(KEY_PARTICIPANTS).orEmpty(),
        ),
    )
    private var busyWork: Job? = null
    private var friendWork: Job? = null

    val uiState: StateFlow<RoomBookingFormUiState> = model.map(::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, present(model.value))

    init {
        viewModelScope.launch {
            sessions.state.collectLatest { current ->
                if (current !== session) {
                    friendWork?.cancel()
                    model.update { Model(date = it.date, expired = true) }
                } else if (owner != null) {
                    observeCoBookers(owner)
                }
            }
        }
        load()
        viewModelScope.launch {
            val phone = (gateway.contactPhone() as? AppResult.Success)?.value ?: return@launch
            model.update { if (it.phoneEdited || it.expired) it else it.copy(phone = phone) }
        }
    }

    /** Observe the existing friend list. Opening a booking and searching it must not trigger a social request. */
    private suspend fun observeCoBookers(isu: Int) {
        backend.observeConnected().distinctUntilChanged().collectLatest { connected ->
            if (!connected) {
                friendWork?.cancel()
                model.update { it.withCoBookers(null) }
                return@collectLatest
            }
            friends.observeFriendList().collect { state ->
                val field = when (state) {
                    LoadState.Disabled -> null
                    LoadState.Loading -> BookingCoBookers(loading = true)
                    is LoadState.Error -> BookingCoBookers(failed = true)
                    is LoadState.Content -> BookingCoBookers.from(state.value, isu)
                }
                model.update { it.withCoBookers(field) }
            }
        }
    }

    /** The user opened the picker before the list had loaded, or asked to retry. No room details leave the form. */
    fun loadCoBookers() {
        val state = model.value
        val picker = state.coBookers ?: return
        if (state.step != Step.EDIT || (!picker.loading && !picker.failed) || friendWork?.isActive == true) return
        friendWork = viewModelScope.launch {
            if (backend.isConnected() && sessions.state.value === session) friends.refreshFriendList()
        }
    }

    /** Only the current list can supply a co-booker. The participant count is a separate, manual field. */
    fun setCoBookers(keys: List<String>) {
        val requested = keys.toSet()
        model.update { state ->
            val field = state.coBookers ?: return@update state
            if (state.step != Step.EDIT || field.loading || field.failed || sessions.state.value !== session) return@update state
            val chosen = field.choices.filter { it.key in requested }
            state.copy(coBookers = field.copy(selected = chosen), coBookersChanged = chosen.size != requested.size)
        }
    }

    private fun Model.withCoBookers(field: BookingCoBookers?): Model {
        if (expired) return this
        val keys = coBookers?.selectedKeys.orEmpty().toSet()
        val retained = field?.choices.orEmpty().filter { it.key in keys }
        val changed = retained != chosen
        return copy(
            coBookers = field?.copy(selected = retained),
            coBookersChanged = coBookersChanged || changed,
            step = if (changed && step == Step.CONFIRM && !sending) Step.EDIT else step,
        )
    }

    /** `Повторить` after the room's rules failed to load. */
    fun retry() = load()

    /** `Повторить` after the day's busy time failed to load. */
    fun retryDay() = loadBusy()

    fun pickDate(date: LocalDate) {
        if (date == model.value.date) return
        edit { it.copy(date = date, busy = null, busyFailed = false) }
        loadBusy()
    }

    /** A start: the end follows to an hour later, within the free time from it. */
    fun pickStart(start: LocalTime) = edit { state ->
        val slots = state.slots() ?: return@edit state.copy(start = start)
        val end = state.end?.takeIf { it > start && freeBetween(slots, start, it) } ?: defaultEnd(slots, start)
        state.copy(start = start, end = end)
    }

    fun pickEnd(end: LocalTime) = edit { it.copy(end = end) }

    fun setName(name: String) = edit { it.copy(name = name) }

    fun setParticipants(text: String) = edit { it.copy(participants = text.filter(Char::isDigit).take(MAX_PARTICIPANT_DIGITS), participantsEdited = true) }

    fun setPhone(phone: String) = edit { it.copy(phone = phone, phoneEdited = true) }

    /** Whether closing the form would drop something the student typed or picked. */
    fun hasChanges(): Boolean {
        val state = model.value
        return !state.expired && state.step != Step.RESULT &&
            (state.name.isNotBlank() || state.participantsEdited || state.phoneEdited || state.chosen.isNotEmpty())
    }

    /** `Далее`: the rules, then the confirmation; with a broken rule the errors show. */
    fun next() {
        val state = model.value
        if (state.step != Step.EDIT || state.busy == null || state.expired || sessions.state.value !== session) return
        val problems = problems(state) ?: return
        model.update { if (problems.isEmpty()) it.copy(step = Step.CONFIRM, coBookersChanged = false) else it.copy(attempted = true) }
    }

    /** The back arrow of the confirmation, and `К форме` after a refusal or a failure. */
    fun back() = model.update { state ->
        when {
            state.step == Step.CONFIRM && !state.sending -> state.copy(step = Step.EDIT)
            state.step == Step.RESULT && (state.outcome == FormOutcome.REFUSED || state.outcome == FormOutcome.FAILED) ->
                state.copy(step = Step.EDIT, write = null)
            else -> state
        }
    }

    /**
     * `Забронировать` in the confirmation: reads the day's busy time once more, then sends the booking once. A new
     * overlap goes back to the form with its error, nothing sent.
     */
    fun send() {
        val state = model.value
        val room = state.room ?: return
        if (state.step != Step.CONFIRM || state.sending || sessions.state.value !== session) return
        val confirmed = request(state) ?: return
        model.update { it.copy(sending = true) }
        viewModelScope.launch {
            val busy = availability.busy(room, state.date)
            // Read only the local cache after the busy-time check, including changes not yet observed by this form.
            if (state.chosen.isNotEmpty() && owner != null && sessions.state.value === session) {
                val latest = if (backend.isConnected()) {
                    friends.currentFriends?.let { BookingCoBookers.from(it, owner) } ?: BookingCoBookers(failed = true)
                } else null
                model.update { it.withCoBookers(latest) }
            }
            if (sessions.state.value !== session || model.value.expired) return@launch
            if (model.value.chosen != state.chosen) {
                model.update { it.copy(sending = false, step = Step.EDIT, coBookersChanged = true) }
                return@launch
            }
            if (busy is AppResult.Failure) {
                model.update { it.copy(sending = false, step = Step.RESULT, write = RoomBookingWrite.Failed(busy.error)) }
                return@launch
            }
            val fresh = (busy as AppResult.Success).value
            model.update { it.copy(busy = fresh) }
            val problems = problems(model.value).orEmpty()
            if (problems.isNotEmpty() || request(model.value) != confirmed) {
                model.update { it.copy(sending = false, step = Step.EDIT, attempted = true) }
                return@launch
            }
            val write = gateway.book(confirmed)
            if (sessions.state.value !== session) return@launch
            model.update { it.copy(sending = false, step = Step.RESULT, write = write, sent = confirmed) }
        }
    }

    /** `Проверить ещё раз` after a lost answer: reads `bookings/my`, sends nothing. */
    fun check() {
        val state = model.value
        val request = state.sent ?: return
        if (state.outcome != FormOutcome.UNCONFIRMED || state.checking) return
        model.update { it.copy(checking = true) }
        viewModelScope.launch {
            val write = gateway.check(request)
            model.update { it.copy(checking = false, write = write) }
        }
    }

    private fun load() {
        model.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            when (val result = availability.room(args.isuRoomId)) {
                is AppResult.Failure -> model.update { it.copy(loading = false, loadError = result.error) }
                is AppResult.Success -> {
                    val room = result.value
                    model.update { state ->
                        val window = room?.window(time.today())
                        val date = state.date.takeIf { window != null && it in window } ?: window?.first ?: state.date
                        val participants = state.participants.ifEmpty { room?.fewestParticipants?.toString().orEmpty() }
                        state.copy(loading = false, room = room, missing = room == null, date = date, participants = participants)
                    }
                    if (room != null) loadBusy()
                }
            }
        }
    }

    private fun loadBusy() {
        val state = model.value
        val room = state.room ?: return
        val date = state.date
        busyWork?.cancel()
        model.update { it.copy(busy = null, busyFailed = false) }
        busyWork = viewModelScope.launch {
            val result = availability.busy(room, date)
            model.update { current ->
                if (current.date != date) return@update current
                when (result) {
                    is AppResult.Failure -> current.copy(busyFailed = true)
                    is AppResult.Success -> current.copy(busy = result.value).withDefaultTimes()
                }
            }
        }
    }

    /** Picks the first free half hour and an hour from it when no valid time is picked for the day. */
    private fun Model.withDefaultTimes(): Model {
        val slots = slots() ?: return this
        val start = start?.takeIf { s -> slots.any { it.start == s && startable(date, it) } }
            ?: slots.firstOrNull { startable(date, it) }?.start
            ?: return copy(start = null, end = null)
        val end = end?.takeIf { it > start && freeBetween(slots, start, it) } ?: defaultEnd(slots, start)
        return copy(start = start, end = end).also(::save)
    }

    /** Changes the form and keeps it in the saved state. */
    private fun edit(change: (Model) -> Model) {
        model.update { state -> if (state.step == Step.EDIT) change(state) else state }
        save(model.value)
    }

    private fun save(state: Model) {
        savedStateHandle[KEY_DATE] = state.date.toString()
        savedStateHandle[KEY_START] = state.start?.toString()
        savedStateHandle[KEY_END] = state.end?.toString()
        savedStateHandle[KEY_NAME] = state.name
        savedStateHandle[KEY_PARTICIPANTS] = state.participants
    }

    /** The rules the form breaks now, null without a room or a picked time. */
    private fun problems(state: Model) = draft(state)?.let { draft ->
        state.room?.let { BookingRules.check(draft, it, state.busy, time.now(), time.timeZone) }
    }

    private fun draft(state: Model): BookingDraft? {
        val start = state.start ?: return null
        val end = state.end ?: return null
        return BookingDraft(state.date, start, end, state.name.trim(), state.participants.toIntOrNull(), state.phone)
    }

    private fun request(state: Model): RoomBookingRequest? {
        val draft = draft(state) ?: return null
        val phone = RoomBookingPhone.format(draft.phone) ?: return null
        val participants = draft.participants ?: return null
        return RoomBookingRequest(
            roomId = args.isuRoomId,
            start = LocalDateTime(draft.date, draft.start),
            end = LocalDateTime(draft.date, draft.end),
            title = draft.title,
            participants = participants,
            phone = phone,
            coBookers = state.chosen.map { it.key.toLong() },
        )
    }

    private fun Model.slots(): List<DaySlot>? = busy?.let { DaySlots.of(date, it, time.now(), time.timeZone) }

    private fun present(state: Model): RoomBookingFormUiState {
        val texts = RoomBookingFormTexts
        val header = RoomBookingFormUiState(texts.title(args), texts.place(args))
        val room = state.room
        val content = when {
            state.expired -> RoomBookingFormContent.Unavailable(UiText.Res(MapStrings.map_book_session_changed))
            state.loading && room == null -> RoomBookingFormContent.Loading
            state.loadError != null && room == null -> RoomBookingFormContent.Failed(texts.error(state.loadError))
            room == null || room.window(time.today()) == null -> RoomBookingFormContent.Unavailable(texts.unavailable())
            state.step == Step.EDIT -> edit(state, room)
            state.step == Step.CONFIRM -> RoomBookingFormContent.Confirm(confirmRows(state), texts.approval(), state.sending)
            else -> result(state)
        }
        return header.copy(content = content)
    }

    private fun edit(state: Model, room: BookableRoom): RoomBookingFormContent.Edit {
        val today = time.today()
        val window = requireNotNull(room.window(today))
        val slots = state.slots()
        val problems = problems(state).orEmpty()
        val shown = problems.filter { state.attempted || RoomBookingFormTexts.isTimeProblem(it) }
        return RoomBookingFormContent.Edit(
            days = window.days.map { BookingDayChip(it, BookingTexts.day(it, today), it == state.date) },
            day = when {
                state.busyFailed -> RoomAvailability.Failed
                slots == null -> RoomAvailability.Loading
                else -> BookingTexts.ready(slots)
            },
            starts = slots.orEmpty().filter { it.start < DaySlots.CLOSES }.map { slot ->
                TimeChoice(slot.start, RoomBookingFormTexts.time(slot.start), startable(state.date, slot))
            },
            ends = slots.orEmpty().map { slot ->
                val start = state.start
                TimeChoice(slot.end, RoomBookingFormTexts.time(slot.end), start != null && slot.end > start && freeBetween(slots.orEmpty(), start, slot.end))
            },
            start = state.start,
            end = state.end,
            name = state.name,
            participants = state.participants,
            phone = state.phone,
            participantsHint = RoomBookingFormTexts.participants(room),
            approval = RoomBookingFormTexts.approval(),
            timeError = RoomBookingFormTexts.timeError(shown),
            nameError = RoomBookingFormTexts.nameError(shown),
            participantsError = RoomBookingFormTexts.participantsError(shown),
            phoneError = RoomBookingFormTexts.phoneError(shown),
            canContinue = slots != null && state.start != null && state.end != null,
            coBookers = state.coBookers,
            coBookersNotice = when {
                !state.coBookersChanged -> null
                state.coBookers == null -> UiText.Res(MapStrings.map_book_co_bookers_cleared)
                else -> UiText.Res(MapStrings.map_book_co_bookers_changed)
            },
        )
    }

    private fun confirmRows(state: Model): List<ConfirmRow> {
        val draft = draft(state) ?: return emptyList()
        return RoomBookingFormTexts.confirmRows(args, draft, RoomBookingPhone.format(draft.phone).orEmpty(), state.chosen)
    }

    private fun result(state: Model): RoomBookingFormContent.Result {
        val write = state.write ?: RoomBookingWrite.Failed(AppError.Unknown())
        val sent = state.sent
        return RoomBookingFormTexts.result(write, sent?.let { RoomBookingFormTexts.period(sent.start.date, sent.start.time, sent.end.time) }, RoomBookingFormTexts.name(args))
            .copy(checking = state.checking)
    }

    /** A free half hour that has not begun: a booking may start at it. */
    private fun startable(date: LocalDate, slot: DaySlot): Boolean =
        slot.state == SlotState.FREE && LocalDateTime(date, slot.start).toInstant(time.timeZone) > time.now()

    /** Whether every half hour from [start] to [end] is free. */
    private fun freeBetween(slots: List<DaySlot>, start: LocalTime, end: LocalTime): Boolean {
        val inside = slots.filter { it.start >= start && it.end <= end }
        return inside.isNotEmpty() && inside.all { it.state == SlotState.FREE } && inside.first().start == start && inside.last().end == end
    }

    /** An hour from [start], or less when the free time ends sooner; at least a half hour. */
    private fun defaultEnd(slots: List<DaySlot>, start: LocalTime): LocalTime {
        val from = slots.indexOfFirst { it.start == start }.takeIf { it >= 0 } ?: return start
        val run = slots.drop(from).takeWhile { it.state == SlotState.FREE }.take(DEFAULT_SLOTS)
        return run.lastOrNull()?.end ?: slots[from].end
    }

    private enum class Step { EDIT, CONFIRM, RESULT }

    private data class Model(
        val date: LocalDate,
        val start: LocalTime? = null,
        val end: LocalTime? = null,
        val name: String = "",
        val participants: String = "",
        val phone: String = "",
        val phoneEdited: Boolean = false,
        val participantsEdited: Boolean = false,
        val coBookers: BookingCoBookers? = null,
        val coBookersChanged: Boolean = false,
        val expired: Boolean = false,
        val loading: Boolean = false,
        val loadError: AppError? = null,
        val room: BookableRoom? = null,
        val missing: Boolean = false,
        val busy: List<BusyInterval>? = null,
        val busyFailed: Boolean = false,
        val attempted: Boolean = false,
        val step: Step = Step.EDIT,
        val sending: Boolean = false,
        val checking: Boolean = false,
        val write: RoomBookingWrite? = null,
        val sent: RoomBookingRequest? = null,
    ) {
        val outcome: FormOutcome? get() = write?.let(RoomBookingFormTexts::outcome)
        val chosen: List<BookingCoBooker> get() = coBookers?.selected.orEmpty()

        /** The phone and the name stay out of logs. */
        override fun toString(): String = "Model(date=$date, start=$start, end=$end, step=$step)"
    }

    companion object {
        /** The saved-state key of the [RoomBookingFormArgs] JSON ([argsOf]). */
        const val ARG = "room_booking_form_args"
        private const val KEY_DATE = "room_booking_form_date"
        private const val KEY_START = "room_booking_form_start"
        private const val KEY_END = "room_booking_form_end"
        private const val KEY_NAME = "room_booking_form_name"
        private const val KEY_PARTICIPANTS = "room_booking_form_participants"

        /** Two half hours: the hour a picked start offers first. */
        private const val DEFAULT_SLOTS = 2
        private const val MAX_PARTICIPANT_DIGITS = 4
        private val json = Json { ignoreUnknownKeys = true }

        /** The saved-state entries of a form route's [args], for the Android shell and the iOS parameters. */
        fun argsOf(args: RoomBookingFormArgs): Map<String, String> = mapOf(ARG to json.encodeToString(RoomBookingFormArgs.serializer(), args))

        private fun decode(text: String): RoomBookingFormArgs = json.decodeFromString(RoomBookingFormArgs.serializer(), text)
    }
}
