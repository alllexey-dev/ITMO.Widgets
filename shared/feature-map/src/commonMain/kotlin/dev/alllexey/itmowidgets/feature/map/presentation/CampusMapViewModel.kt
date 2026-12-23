package dev.alllexey.itmowidgets.feature.map.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.booking.OwnRoomBooking
import dev.alllexey.itmowidgets.core.booking.RoomBookingGateway
import dev.alllexey.itmowidgets.core.booking.RoomBookingTexts
import dev.alllexey.itmowidgets.core.booking.RoomBookingWrite
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.location.BuildingDirectory
import dev.alllexey.itmowidgets.core.location.MapDestination
import dev.alllexey.itmowidgets.core.navigation.CampusMapArgs
import dev.alllexey.itmowidgets.core.navigation.LessonDetailsArgs
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.schedule.DayLessonsGateway
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.map.domain.CampusMapRepository
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookingWindow
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.feature.map.domain.booking.RoomAvailabilityRepository
import dev.alllexey.itmowidgets.feature.map.domain.catalog.LoadedPlan
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapCatalog
import dev.alllexey.itmowidgets.feature.map.domain.catalog.MapPoint
import dev.alllexey.itmowidgets.feature.map.domain.plan.PlanBox
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.feature.map.domain.rooms.PlanBuildingResolver
import dev.alllexey.itmowidgets.feature.map.domain.rooms.RoomMatch
import dev.alllexey.itmowidgets.feature.map.domain.rooms.RoomMatcher
import dev.alllexey.itmowidgets.feature.map.domain.trip.PlanPlace
import dev.alllexey.itmowidgets.feature.map.domain.trip.TripPlanner
import dev.alllexey.itmowidgets.feature.map.domain.trip.TripStart
import dev.alllexey.itmowidgets.feature.map.presentation.RoomTexts.label
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.CameraMove
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.FloorDrawer
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.FloorDrawing
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.OverlayDrawer
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanCameras
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanTap
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.floorNumber
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/**
 * The campus map (docs/features/map.md): opened with a lesson (`ARG`, [CampusMapArgs]) it shows that lesson's room,
 * and with `route` the «Маршрут» to it from the day's previous in-person lesson or the entrance; without one it
 * opens the first building to browse. Search runs over the shown building, then over the others. A route goes
 * between any two rooms, in one building or two: «Сюда» and «Отсюда» on a room, then either end is picked again by
 * the search or a tap on the plan. Routing runs on [AppDispatchers.default]; a building or a route on its way sets
 * [CampusMapUiState.Plan.loading].
 *
 * The building, the floor and the selected room shown are kept in the saved state ([KEY_BUILDING], [KEY_LEVEL],
 * [KEY_ROOM]): a map recreated after process death opens them again instead of the lesson's room or route. The
 * camera is the map view's own (`IndoorMapView`).
 *
 * Booking (docs/features/map.md "Booking"): once a building is shown, [availability] says which of its rooms MyITMO
 * lets the student book (joined by the plan's ISU id); they get the place chip [Place.BOOKABLE], and the card of
 * such a room shows the bookable days and the picked day's busy time, read anew for every room and day. The picked
 * day ([pickBookingDate]) is what `Забронировать` opens the booking form with (`AppRoutes.RoomBookingForm`, for a
 * room of any group). The card also lists the student's own upcoming bookings of the room from [gateway] (read once when the first bookable card shows) with
 * `Отменить бронь` after a question; every write through [gateway] reads the shown day's busy time again.
 */
class CampusMapViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: CampusMapRepository,
    private val directory: BuildingDirectory,
    private val days: DayLessonsGateway,
    private val availability: RoomAvailabilityRepository,
    private val gateway: RoomBookingGateway,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
) : ViewModel() {

    private val args: CampusMapArgs = savedStateHandle.get<String>(ARG)?.let(::decode) ?: CampusMapArgs()
    private val resolver = PlanBuildingResolver(directory)
    private val model = MutableStateFlow(Model())
    private var work: Job? = null
    private var busyWork: Job? = null
    private val askingBookable = HashSet<Int>()
    private var ownAsked = false
    private val views = MutableStateFlow<Map<String, PlanView>>(emptyMap())
    private val effects = EventQueue<CampusMapEvent>()

    /** How a cancellation from the card ended. */
    val events: Flow<CampusMapEvent> = effects.events

    val uiState: StateFlow<CampusMapUiState> = model.map(::present)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CampusMapUiState.Loading)

    init {
        start()
        refreshPlans()
        model.map { state -> state.plan?.let { ShownView(it.building.id, state.level, state.selected) } }
            .filterNotNull()
            .distinctUntilChanged()
            .onEach { view ->
                savedStateHandle[KEY_BUILDING] = view.buildingId
                savedStateHandle[KEY_LEVEL] = view.level
                savedStateHandle[KEY_ROOM] = view.roomId
            }
            .launchIn(viewModelScope)
        // A shown building asks which of its rooms can be booked; after a failure, the next room tapped asks again.
        model.map { state -> state.plan?.building?.id?.let { it to state.selected } }
            .filterNotNull()
            .distinctUntilChanged()
            .onEach { (building, _) -> askBookable(building) }
            .launchIn(viewModelScope)
        // The card of a bookable room reads the picked day's busy time, anew for every room and day.
        model.map(::bookingTarget)
            .distinctUntilChanged()
            .onEach { target -> if (target != null) loadBusy(target) else busyWork?.cancel() }
            .launchIn(viewModelScope)
        // The first bookable card reads the student's own bookings once; the stored ones show meanwhile.
        model.map { bookingTarget(it) != null }
            .distinctUntilChanged()
            .onEach { shown -> if (shown && !ownAsked) refreshOwn() }
            .launchIn(viewModelScope)
        // The shown floor is drawn off the main thread, then the others, so the next switch finds its floor ready.
        viewModelScope.launch {
            model.map { state -> state.plan?.let { it to state.level } }.filterNotNull().distinctUntilChanged().collectLatest { (plan, level) ->
                val drawing = withContext(dispatchers.default) { view(plan).drawer.draw(level) }
                model.update { state -> if (state.plan === plan) state.copy(floor = DrawnFloor(plan, level, drawing)) else state }
                withContext(dispatchers.default) {
                    plan.levels.sortedBy { abs(it - level) }.forEach { other ->
                        view(plan).drawer.draw(other)
                        yield()
                    }
                }
            }
        }
        gateway.observeOwn().onEach { own -> model.update { it.copy(own = own) } }.launchIn(viewModelScope)
        // A booking or a cancellation, from the form or anywhere else, changes the shown day's busy time.
        gateway.changes.onEach { bookingTarget(model.value)?.let(::loadBusy) }.launchIn(viewModelScope)
    }

    fun retry() = start()

    fun selectBuilding(buildingId: Int) {
        if (model.value.plan?.building?.id == buildingId) return
        launchLoad { show(buildingId, room = null) }
    }

    /** Another floor: the camera stays, the same point of the building is under the same finger. */
    fun selectLevel(level: Int) = model.update { it.copy(level = level) }

    /**
     * A tap on the plan at [point] with the map at [zoom]: the place there, or nothing to clear the card. The plan does
     * not move under the finger, only the panel may push it up. While a route end is picked, the tap picks it; over a
     * route it does nothing, so a stray touch does not lose the way.
     */
    fun tap(point: MapPoint, zoom: Double) {
        val state = model.value
        val plan = state.plan ?: return
        val room = PlanTap(plan).roomAt(state.level, point, zoom)
        val end = state.picking
        when {
            end != null -> if (room != null) launchLoad { assign(end, PlanPlace(room.buildingId, room)) }
            state.trip == null -> choose(room)
        }
    }

    private fun choose(room: MapRoom?) = model.update { state ->
        state.copy(selected = room?.id, approximate = state.approximate.takeIf { room?.id == state.target?.room?.id })
            .moved(CameraMove.Kind.TAPPED, room)
    }

    fun search(query: String) {
        // A text field may hand back the text it already shows (iOS commits it when the field loses focus): that
        // is no edit and must not close the route it just opened.
        if (query == model.value.query) return
        model.update { it.copy(query = query, place = null, trip = it.trip.takeIf { _ -> it.picking != null }) }
        if (query.isNotBlank() && model.value.allRooms == null) {
            viewModelScope.launch {
                val rooms = repository.allRooms()
                if (rooms is AppResult.Success) model.update { it.copy(allRooms = rooms.value) }
            }
        }
    }

    /**
     * A place chip, again to clear it. The plan goes to the closest floor that has the
     * place, so the floor shown is never one without it, and the camera takes in every one of them. A chosen place closes the room card (not a route end being
     * picked), so its list shows.
     */
    fun selectPlace(place: Place?) = model.update { state ->
        val chosen = place.takeIf { it != state.place }
        val nearest = chosen?.let { p -> state.plan?.rooms?.filter { matches(p, it, state) } }.orEmpty()
            .minWithOrNull(compareBy<MapRoom>({ abs(it.level - state.level) }, { it.level }))
        state.copy(
            place = chosen,
            selected = state.selected.takeIf { chosen == null || state.picking != null },
            query = "",
            trip = state.trip.takeIf { state.picking != null },
            level = nearest?.level ?: state.level,
        ).let { if (nearest != null) it.movedToBuilding() else it }
    }

    /** «Показать корпус целиком»: the camera back to the whole building. */
    fun fitBuilding() = model.update { it.movedToBuilding() }

    fun openResult(result: SearchResult) = launchLoad {
        model.value.picking?.let { end ->
            val room = loadPlan(result.buildingId)?.plan?.room(result.roomId) ?: return@launchLoad
            return@launchLoad assign(end, PlanPlace(result.buildingId, room))
        }
        if (model.value.plan?.building?.id != result.buildingId) show(result.buildingId, room = null)
        val room = model.value.plan?.plan?.room(result.roomId) ?: return@launchLoad
        // The place stays: the room covers its list, and Back or closing the room shows the list again.
        model.update { it.copy(selected = room.id, level = room.level, query = "").moved(CameraMove.Kind.PLACE, room) }
    }

    /** «Сюда» to the selected room: from the previous lesson for the lesson's own room, else from the entrance. */
    fun route() = launchLoad { routeNow() }

    /** «Отсюда»: the route from the selected room; where to is picked next. */
    fun routeFrom() {
        val state = model.value
        val room = state.selected?.let { id -> state.plan?.plan?.room(id) } ?: return
        model.update { it.copy(trip = Trip(TripStart.Room(PlanPlace(room.buildingId, room)), to = null), picking = RouteEnd.TO, query = "", place = null) }
    }

    /** Picks [end] of the route anew by the search or a tap on the plan; the same end again, or null, stops picking. */
    fun pick(end: RouteEnd?) = model.update { state ->
        state.copy(picking = end.takeIf { state.trip != null && it != state.picking }, query = "", place = null)
    }

    /** Swaps А and Б; the entrance a route starts at becomes its end. */
    fun swap() = launchLoad {
        val trip = model.value.trip ?: return@launchLoad
        val to = when (val from = trip.from) {
            is TripStart.Room -> from.place
            is TripStart.Building -> entrance(from.buildingId)
            null -> trip.to?.let { entrance(it.buildingId) }
        }
        planTrip(trip.to?.let(TripStart::Room), to)
    }

    fun step(index: Int) = launchLoad { stepNow(index) }

    private suspend fun routeNow() {
        val state = model.value
        val plan = state.plan ?: return
        val room = plan.plan.room(state.selected ?: return) ?: return
        val start = if (room.id == state.target?.room?.id) previousStart(plan.building.id) else null
        planTrip(start, PlanPlace(plan.building.id, room))
    }

    private suspend fun assign(end: RouteEnd, place: PlanPlace) {
        val trip = model.value.trip ?: return
        when (end) {
            RouteEnd.FROM -> planTrip(TripStart.Room(place), trip.to)
            RouteEnd.TO -> planTrip(trip.from, place)
        }
    }

    /** The route from [from] (null: the target building's entrance) to [to]; without [to], picking it comes next. */
    private suspend fun planTrip(from: TripStart?, to: PlanPlace?) {
        if (to == null) {
            model.update { it.copy(trip = Trip(from, null), picking = RouteEnd.TO, query = "", place = null) }
            return
        }
        model.update { it.copy(loading = true) }
        val plans = HashMap<Int, LoadedPlan>()
        loadPlan(to.buildingId)?.let { plans[to.buildingId] = it }
        (from as? TripStart.Room)?.let { start -> loadPlan(start.buildingId)?.let { plans[start.buildingId] = it } }
        val now = time.now()
        // Dijkstra over a building's thousands of points, up to nine times for a room without a way in.
        val legs = withContext(dispatchers.default) { TripPlanner.plan(from, to, now) { id -> plans[id]?.plan } }
        val steps = TripSteps.of(legs, ::label, ::destination)
        model.update { it.copy(trip = Trip(from, to, steps, plans), picking = null, query = "", place = null) }
        stepNow(0)
    }

    private suspend fun entrance(buildingId: Int): PlanPlace? =
        loadPlan(buildingId)?.plan?.let { plan -> withContext(dispatchers.default) { plan.entrance } }?.let { PlanPlace(buildingId, it) }

    private suspend fun stepNow(index: Int) {
        val trip = model.value.trip ?: return
        val step = trip.steps.getOrNull(index) ?: return
        val building = step.buildingId
        if (building != null && model.value.plan?.building?.id != building) {
            val plan = trip.plans[building] ?: loadPlan(building) ?: return
            model.update { it.copy(plan = plan) }
        }
        model.update { state ->
            state.copy(
                trip = state.trip?.copy(current = index),
                level = step.level ?: state.level,
                selected = step.leg?.to?.id ?: state.selected,
            ).let { shown ->
                val frame = shown.plan?.building?.frame
                when {
                    frame != null && step.part != null ->
                        shown.moved(CameraMove.Kind.ROUTE, PlanBox.of(step.part.nodes.map { frame.upright(frame.toPlan(MapPoint(it.longitude, it.latitude))) }))
                    else -> shown.moved(CameraMove.Kind.PLACE, step.leg?.to)
                }
            }
        }
    }

    fun closeTrip() = model.update { it.copy(trip = null, picking = null) }

    fun closeRoom() = model.update { it.copy(selected = null, approximate = null) }

    /** A day of the booking picker in the room card; it stays picked for the next bookable room that has it. */
    fun pickBookingDate(date: LocalDate) = model.update { it.copy(bookingDate = date) }

    /** `Повторить` after the busy time of the picked day failed to load. */
    fun retryBooking() {
        bookingTarget(model.value)?.let(::loadBusy)
    }

    /** `Отменить бронь` on an own booking of the card: asks first, while MyITMO still lets it be cancelled. */
    fun askCancel(bookingId: Long) {
        val booking = cancellable(bookingId) ?: return
        val room = model.value.selected?.let { id -> model.value.plan?.plan?.room(id) }
        val text = UiText.Joined(listOfNotNull(room?.let(RoomTexts::title), ownWhen(booking)), ", ")
        model.update { it.copy(cancelQuestion = BookingCancelQuestion(bookingId, text)) }
    }

    /** `Назад` in the question. */
    fun dismissCancel() = model.update { it.copy(cancelQuestion = null) }

    /** `Отменить бронь` in the question: cancels once, then a message says how it ended. */
    fun confirmCancel() {
        val asked = model.value.cancelQuestion ?: return
        model.update { it.copy(cancelQuestion = null) }
        if (cancellable(asked.bookingId) == null || asked.bookingId in model.value.cancelling) return
        model.update { it.copy(cancelling = it.cancelling + asked.bookingId) }
        viewModelScope.launch {
            val text = when (val result = gateway.cancel(asked.bookingId)) {
                RoomBookingWrite.Cancelled -> RoomBookingTexts.cancelled
                is RoomBookingWrite.Refused -> RoomBookingTexts.refusal(result.reason)
                is RoomBookingWrite.Failed -> result.error.toUiText()
                is RoomBookingWrite.Booked, RoomBookingWrite.Unconfirmed -> null
            }
            model.update { it.copy(cancelling = it.cancelling - asked.bookingId) }
            text?.let { effects.send(CampusMapEvent.Message(it)) }
        }
    }

    private fun cancellable(bookingId: Long): OwnRoomBooking? =
        model.value.own.firstOrNull { it.id == bookingId }?.takeIf { it.canCancel(time.now()) }

    private fun refreshOwn() {
        ownAsked = true
        viewModelScope.launch { gateway.refreshOwn() }
    }

    /** Asks once which rooms of [buildingId] can be booked; a failure leaves them unknown, so the card shows nothing. */
    private fun askBookable(buildingId: Int) {
        val rooms = model.value.plan?.takeIf { it.building.id == buildingId }?.rooms ?: return
        if (buildingId in model.value.bookableBuildings || !askingBookable.add(buildingId)) return
        viewModelScope.launch {
            try {
                val result = availability.bookable(rooms)
                if (result is AppResult.Success) {
                    model.update { it.copy(bookable = it.bookable + result.value, bookableBuildings = it.bookableBuildings + buildingId) }
                }
            } finally {
                askingBookable.remove(buildingId)
            }
        }
    }

    /** The busy time of [target]'s room and day; an answer for another room or day than the one shown is dropped. */
    private fun loadBusy(target: BookingTarget) {
        busyWork?.cancel()
        val key = BusyKey(target.room.isuRoomId, target.date)
        model.update { it.copy(busy = Busy(key)) }
        busyWork = viewModelScope.launch {
            val result = availability.busy(target.room, target.date)
            model.update { state ->
                if (state.busy?.key != key) return@update state
                when (result) {
                    is AppResult.Success -> state.copy(busy = Busy(key, intervals = result.value))
                    is AppResult.Failure -> state.copy(busy = Busy(key, failed = true))
                }
            }
        }
    }

    /** The bookable room whose card is shown, its days from today and the day picked (the first when none fits). */
    private fun bookingTarget(state: Model): BookingTarget? {
        if (state.trip != null) return null
        val room = state.selected?.let { id -> state.plan?.plan?.room(id) } ?: return null
        val bookable = room.isuRoomId?.let(state.bookable::get) ?: return null
        val window = bookable.window(time.today()) ?: return null
        return BookingTarget(room, bookable, window, state.bookingDate?.takeIf { it in window } ?: window.first)
    }

    private fun bookingView(state: Model): RoomBookingView? {
        val target = bookingTarget(state) ?: return null
        val busy = state.busy?.takeIf { it.key == BusyKey(target.room.isuRoomId, target.date) }
        val day = when {
            busy?.failed == true -> RoomAvailability.Failed
            busy?.intervals == null -> RoomAvailability.Loading
            else -> BookingTexts.ready(DaySlots.of(target.date, busy.intervals, time.now(), time.timeZone))
        }
        val now = time.now()
        val own = state.own
            .filter { it.roomId == target.room.isuRoomId && it.isUpcoming(now) }
            .sortedBy { it.start }
            .map { OwnBookingRow(it.id, ownRow(it), it.canCancel(now), it.id in state.cancelling) }
        val form = RoomBookingFormArgs(
            isuRoomId = target.room.isuRoomId,
            title = target.mapRoom.inRoom ?: target.mapRoom.label() ?: target.room.isuRoomId.toString(),
            building = label(target.mapRoom.buildingId),
            level = target.mapRoom.level,
            date = target.date.toString(),
            seat = target.mapRoom.takeIf { it.inRoom != null }?.number,
        )
        return BookingTexts.view(target.room, target.window, target.date, time.today(), day, form).copy(own = own)
    }

    /** `Сегодня, 12:00–14:00 · согласована` */
    private fun ownRow(booking: OwnRoomBooking): UiText {
        val start = booking.start.toLocalDateTime(time.timeZone)
        val end = booking.end.toLocalDateTime(time.timeZone)
        return UiText.Res(
            MapStrings.map_booking_own_row,
            listOf(BookingTexts.day(start.date, time.today()), start.time.format(DateTexts.TIME), end.time.format(DateTexts.TIME), status(booking.statusId)),
        )
    }

    /** `Сегодня, 12:00–14:00`, for the question. */
    private fun ownWhen(booking: OwnRoomBooking): UiText {
        val start = booking.start.toLocalDateTime(time.timeZone)
        val end = booking.end.toLocalDateTime(time.timeZone)
        return UiText.Res(
            MapStrings.map_book_when,
            listOf(BookingTexts.day(start.date, time.today()), start.time.format(DateTexts.TIME), end.time.format(DateTexts.TIME)),
        )
    }

    private fun status(id: Int): UiText = UiText.Res(
        when (id) {
            OwnRoomBooking.AGREED -> MapStrings.map_booking_status_agreed
            OwnRoomBooking.SENT -> MapStrings.map_booking_status_sent
            STATUS_DRAFT -> MapStrings.map_booking_status_draft
            STATUS_NEEDS_EDITING -> MapStrings.map_booking_status_needs_editing
            else -> MapStrings.map_booking_status_under_review
        },
    )

    /** Whether [room] is in [place]; `Можно забронировать` holds the rooms with a bookable day ahead. */
    private fun matches(place: Place, room: MapRoom, state: Model): Boolean = if (place == Place.BOOKABLE) {
        room.isuRoomId?.let(state.bookable::get)?.window(time.today()) != null
    } else {
        place.matches(room)
    }

    /** The system Back over the plan ([CampusMapUiState.Plan.canGoBack]): closes the top layer ([popped]). */
    fun back() = model.update { popped(it) ?: it }

    /**
     * What Back leaves, one layer at a time like a back stack: picking a route end, the route, the typed search, the
     * room (back to the place's list), the place; null when nothing is left and Back leaves the map.
     */
    private fun popped(state: Model): Model? = when {
        state.picking != null && state.trip?.to != null -> state.copy(picking = null, query = "", place = null)
        state.trip != null -> state.copy(trip = null, picking = null)
        state.query.isNotBlank() -> state.copy(query = "")
        state.selected != null -> state.copy(selected = null, approximate = null)
        state.place != null -> state.copy(place = null)
        else -> null
    }

    /**
     * The map opens from the plans on the device; newer ones take their place while it is open, the camera, the floor
     * and the card staying (ids of places are permanent). A route keeps the plan it was found on. The refresh may end
     * before [start] has opened the stored plan, so it waits for that one.
     */
    private fun refreshPlans() {
        viewModelScope.launch {
            if ((repository.refresh() as? AppResult.Success)?.value != true) return@launch
            val catalog = (repository.catalog() as? AppResult.Success)?.value ?: return@launch
            model.first { it.plan != null || it.noPlan != null || it.failure != null }
            model.update { it.copy(catalog = catalog, allRooms = null) }
            val id = model.value.plan?.building?.id ?: return@launch
            val plan = (repository.plan(id) as? AppResult.Success)?.value ?: return@launch
            model.update { state ->
                if (state.plan?.building?.id != id || state.trip != null) return@update state
                state.copy(plan = plan, level = state.level.takeIf { it in plan.levels } ?: 0, selected = state.selected?.takeIf { plan.plan.room(it) != null })
            }
        }
    }

    private fun start() = launchLoad {
        // The drawn floor outlives a retry: the same plan is not drawn again.
        model.value = Model(floor = model.value.floor)
        val catalog = when (val result = repository.catalog()) {
            is AppResult.Failure -> return@launchLoad model.update { it.copy(failure = result.error) }
            is AppResult.Success -> result.value
        }
        model.update { it.copy(catalog = catalog) }
        val saved = savedView()?.takeIf { it.buildingId in catalog.ids }
        val lesson = args.lesson
        if (lesson == null) {
            val default = catalog.buildings.firstOrNull { it.id == DEFAULT_BUILDING_ID } ?: catalog.buildings.firstOrNull()
            val building = saved?.buildingId ?: default?.id
            building?.let { show(it, room = null) } ?: model.update { it.copy(failure = AppError.NotFound) }
            saved?.let(::reopen)
            return@launchLoad
        }
        val building = resolver.resolve(lesson.mainBuildingId, lesson.buildingId, lesson.building, catalog.ids)
        if (building == null) {
            val known = directory.find(lesson.buildingId, lesson.mainBuildingId, lesson.building)
            val name = known?.label ?: lesson.building?.trim().orEmpty()
            val destination = known?.toMapDestination() ?: lesson.building?.trim()?.takeIf(String::isNotEmpty)?.let { MapDestination(it, it) }
            model.update { it.copy(noPlan = CampusMapUiState.NoPlan(name, destination)) }
            return@launchLoad
        }
        show(building, lesson.room)
        if (saved != null) {
            // The lesson's target stays (its notice, `Сюда` from the previous lesson); the view is the one left.
            if (saved.buildingId != building) show(saved.buildingId, room = null)
            return@launchLoad reopen(saved)
        }
        if (args.route && model.value.selected != null) routeNow()
    }

    /** The view [savedStateHandle] kept from before process death, or from before a retry. */
    private fun savedView(): ShownView? {
        val building = savedStateHandle.get<Int>(KEY_BUILDING) ?: return null
        return ShownView(building, savedStateHandle.get<Int>(KEY_LEVEL) ?: 0, savedStateHandle.get<String>(KEY_ROOM))
    }

    /** The floor and the room of [view] over its shown plan, with no move: the map view restores its own camera. */
    private fun reopen(view: ShownView) = model.update { state ->
        val plan = state.plan ?: return@update state
        val room = view.roomId?.let(plan.plan::room)
        state.copy(
            level = view.level.takeIf { it in plan.levels } ?: state.level,
            selected = room?.id,
            approximate = state.approximate?.takeIf { it.room.id == room?.id },
            move = null,
        )
    }

    /** Shows [buildingId]'s plan, on the floor of the lesson [room] when it is on it, else on the entrance floor. */
    private suspend fun show(buildingId: Int, room: String?) {
        val plan = loadPlan(buildingId) ?: return
        val match = room?.trim()?.takeIf(String::isNotEmpty)?.let { RoomMatcher.match(it, plan.rooms) }
        val level = match?.room?.level ?: plan.rooms.firstOrNull { it.isEntrance }?.level ?: plan.levels.firstOrNull { it >= 0 } ?: 0
        model.update { state ->
            state.copy(
                plan = plan,
                level = level,
                selected = match?.room?.id,
                target = if (room != null) Target(room, match?.room) else state.target,
                approximate = match?.takeIf(RoomMatch::approximate),
                // Picking a route end may look for it in another building; anything else leaves the route.
                trip = state.trip.takeIf { state.picking != null },
            ).let { shown -> if (match != null) shown.moved(CameraMove.Kind.PLACE, match.room) else shown.movedToBuilding() }
        }
    }

    private suspend fun loadPlan(buildingId: Int): LoadedPlan? {
        model.value.plan?.takeIf { it.building.id == buildingId }?.let { return it }
        model.value.trip?.plans?.get(buildingId)?.let { return it }
        model.update { it.copy(loading = true) }
        return fetchPlan(buildingId)
    }

    private suspend fun fetchPlan(buildingId: Int): LoadedPlan? = when (val result = repository.plan(buildingId)) {
        is AppResult.Success -> result.value
        is AppResult.Failure -> {
            // Over a shown plan a failed switch keeps the plan; without one the screen shows the error.
            model.update { if (it.plan == null) it.copy(failure = result.error) else it }
            null
        }
    }

    /** Where the previous in-person lesson of the target's day was, on a plan when the mirror has one. */
    private suspend fun previousStart(targetBuilding: Int): TripStart? {
        val target = args.lesson ?: return null
        val previous = previousLesson(target) ?: return null
        val catalog = model.value.catalog ?: return null
        val building = resolver.resolve(previous.mainBuildingId, previous.buildingId, previous.building, catalog.ids)
            ?: return (previous.mainBuildingId ?: previous.buildingId)?.takeIf { it != targetBuilding }?.let(TripStart::Building)
        val plan = loadPlan(building) ?: return TripStart.Building(building)
        val room = previous.room?.let { RoomMatcher.match(it, plan.rooms) }?.room ?: return TripStart.Building(building)
        return TripStart.Room(PlanPlace(building, room))
    }

    private suspend fun previousLesson(target: LessonDetailsArgs): LessonDetailsArgs? {
        val date = LocalDate.parse(target.date)
        val start = LocalTime.parse(target.start)
        // The cache may answer before it has read the day: wait for the day that holds the target lesson.
        val day = withTimeoutOrNull(DAY_TIMEOUT) {
            days.observe(date, date).firstOrNull { list -> list.any { day -> day.date == date && day.lessons.isNotEmpty() } }
        }?.firstOrNull { it.date == date } ?: return null
        return day.lessons
            .filter { !it.isOnline && it.end <= start }
            .mapNotNull { (it.target as? LessonTarget.Lesson)?.args }
            .filter { it.pairId != target.pairId && !(it.room.isNullOrBlank() && it.building.isNullOrBlank()) }
            .maxByOrNull { it.end }
    }

    private fun fromText(start: TripStart?): UiText = when (start) {
        is TripStart.Room -> RoomTexts.title(start.place.room)
        is TripStart.Building -> UiText.Dynamic(label(start.buildingId))
        null -> UiText.Res(MapStrings.map_route_entrance)
    }

    /** Runs [block] instead of the previous load; when it ends, the spinner goes unless a newer load has started. */
    private fun launchLoad(block: suspend () -> Unit) {
        work?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) { block() }
        work = job
        job.invokeOnCompletion { if (work === job) model.update { it.copy(loading = false) } }
        job.start()
    }

    private fun label(buildingId: Int): String = directory.all.firstOrNull { it.planBuildingId == buildingId }?.label
        ?: model.value.catalog?.building(buildingId)?.name
        ?: args.lesson?.building.orEmpty()

    private fun destination(buildingId: Int): MapDestination? =
        directory.all.firstOrNull { it.planBuildingId == buildingId }?.toMapDestination()
            ?: model.value.catalog?.building(buildingId)?.let { MapDestination(it.name, it.name, it.center.latitude, it.center.longitude) }

    private fun present(state: Model): CampusMapUiState {
        state.noPlan?.let { return it }
        val plan = state.plan ?: return state.failure?.let(CampusMapUiState::Failed) ?: CampusMapUiState.Loading
        val catalog = state.catalog ?: return CampusMapUiState.Loading
        // The switchers follow the finger at once, the plan as soon as its floor is drawn.
        val floor = state.floor ?: return CampusMapUiState.Loading
        val building = plan.building
        val selected = state.selected?.let(plan.plan::room)
        val step = state.trip?.steps?.getOrNull(state.trip.current)
        val found = state.place?.let { place -> plan.rooms.filter { matches(place, it, state) } }.orEmpty()
        return CampusMapUiState.Plan(
            map = scene(state, floor, selected, found, step),
            // The directory's order (Кронверкский first), not the mirror's ids.
            buildings = catalog.buildings
                .sortedBy { b -> directory.all.indexOfFirst { it.planBuildingId == b.id }.takeIf { it >= 0 } ?: Int.MAX_VALUE }
                .map { BuildingChip(it.id, label(it.id), it.id == building.id) },
            levels = (routeLevels(state, building.id) + found.map { it.level }).let { marked ->
                plan.levels.map { LevelChip(it, UiText.Res(MapStrings.map_floor_short, listOf(floorNumber(it))), it == state.level, it in marked) }
            },
            room = selected?.takeIf { state.trip == null }?.let { room -> roomCard(room, state) },
            trip = state.trip?.let { trip ->
                TripView(
                    from = fromText(trip.from),
                    to = trip.to?.let { RoomTexts.title(it.room) },
                    steps = trip.steps.map(PlannedStep::view),
                    current = trip.current,
                    picking = state.picking,
                    notFound = trip.to != null && trip.steps.isEmpty(),
                )
            },
            search = search(state, plan),
            notice = state.target?.takeIf { it.room == null && state.trip == null }?.let {
                UiText.Res(MapStrings.map_room_missing, listOf(it.text))
            },
            loading = state.loading,
            canGoBack = popped(state) != null,
            cancelQuestion = state.cancelQuestion,
        )
    }

    /** The drawn [floor] with what lies over it; nothing does while another floor or building is still being drawn. */
    private fun scene(state: Model, floor: DrawnFloor, selected: MapRoom?, found: List<MapRoom>, step: PlannedStep?): MapScene {
        val plan = floor.plan
        val isCurrent = plan === state.plan
        val leg = step?.leg?.takeIf { it.buildingId == plan.building.id }
        return MapScene(
            buildingId = plan.building.id,
            drawing = floor.drawing,
            matches = OverlayDrawer.matches(plan, found.takeIf { isCurrent }.orEmpty(), floor.level),
            route = OverlayDrawer.route(leg?.route, floor.level, step?.part),
            // The route has a flag of its own at the target.
            selection = OverlayDrawer.selection(plan, selected?.takeIf { isCurrent && leg?.route == null }, floor.level),
            selectedRoomId = selected?.id,
            cameras = view(plan).cameras,
            move = state.move.takeIf { isCurrent },
        )
    }

    /** The floors the trip's parts in [buildingId] arrive at, (stairs skip the floors between). */
    private fun routeLevels(state: Model, buildingId: Int): Set<Int> = state.trip?.steps.orEmpty()
        .mapNotNull { step -> step.leg?.takeIf { it.buildingId == buildingId }?.route }
        .distinct()
        .flatMapTo(HashSet()) { route -> route.parts.map { it.level } }

    private fun roomCard(room: MapRoom, state: Model) = RoomCard(
        roomId = room.id,
        title = RoomTexts.title(room),
        subtitle = RoomTexts.subtitle(room),
        note = state.approximate?.takeIf { it.room.id == room.id }?.let {
            UiText.Res(MapStrings.map_room_approximate, listOf(state.target?.text.orEmpty(), RoomTexts.title(room)))
        },
        icon = RoomTexts.icon(room),
        booking = bookingView(state),
    )

    private fun search(state: Model, plan: LoadedPlan): SearchView {
        val present = Place.entries.filter { place -> plan.rooms.any { matches(place, it, state) } }
        val chips = present.map { PlaceChip(it, it.text, it == state.place) }
        val results = when {
            state.place != null -> RoomSearch.of(plan.rooms) { matches(state.place, it, state) }
            // Picking a route end before typing: the building's entrances.
            state.picking != null && state.query.isBlank() -> RoomSearch.ofPlace(Place.ENTRANCES, plan.rooms)
            else -> RoomSearch.search(state.query, plan.rooms)
        }.take(MAX_RESULTS).map { SearchResult(it.buildingId, it.id, RoomTexts.title(it), RoomTexts.subtitle(it), RoomTexts.icon(it)) }
        val elsewhere = if (state.query.isBlank()) emptyList() else state.allRooms.orEmpty()
            .filterKeys { it != plan.building.id }
            .flatMap { (id, rooms) -> RoomSearch.search(state.query, rooms).map { it to id } }
            .take(MAX_RESULTS)
            .map { (room, id) -> SearchResult(id, room.id, RoomTexts.title(room), RoomTexts.subtitle(room, label(id)), RoomTexts.icon(room)) }
        val covered = state.place != null && state.selected != null && state.picking == null
        return SearchView(state.query, chips, results, elsewhere, state.picking, covered)
    }

    /** What the saved state keeps of the shown plan: the building, the floor and the selected room. */
    private data class ShownView(val buildingId: Int, val level: Int, val roomId: String?)

    /** A bookable room with its bookable days from today and the [date] its card shows. */
    private data class BookingTarget(val mapRoom: MapRoom, val room: BookableRoom, val window: BookingWindow, val date: LocalDate)

    /** Which room (by ISU id) and day a busy time is for. */
    private data class BusyKey(val isuRoomId: Long, val date: LocalDate)

    /** The busy time of [key]: on its way while neither [intervals] nor [failed]. */
    private data class Busy(val key: BusyKey, val intervals: List<BusyInterval>? = null, val failed: Boolean = false)

    private fun view(plan: LoadedPlan): PlanView = views.value[plan.key] ?: PlanView(plan).also { created -> views.update { it + (plan.key to created) } }

    /** What is drawn from a plan. */
    private class PlanView(plan: LoadedPlan) {
        val drawer = FloorDrawer(plan)
        val cameras = PlanCameras(plan.building.frame, plan.extent)
    }

    /** A floor of [plan] ready to show. */
    private class DrawnFloor(val plan: LoadedPlan, val level: Int, val drawing: FloorDrawing)

    /** The lesson room as typed in the timetable and the plan room it matched, if any. */
    private data class Target(val text: String, val room: MapRoom?)

    /** A route from [from] (null: the target building's entrance) to [to] (null until picked). */
    private data class Trip(
        val from: TripStart?,
        val to: PlanPlace?,
        val steps: List<PlannedStep> = emptyList(),
        val plans: Map<Int, LoadedPlan> = emptyMap(),
        val current: Int = 0,
    )

    private data class Model(
        val catalog: MapCatalog? = null,
        val plan: LoadedPlan? = null,
        val level: Int = 0,
        val selected: String? = null,
        val target: Target? = null,
        val approximate: RoomMatch? = null,
        val trip: Trip? = null,
        val picking: RouteEnd? = null,
        val loading: Boolean = false,
        val query: String = "",
        val place: Place? = null,
        val allRooms: Map<Int, List<MapRoom>>? = null,
        val move: CameraMove? = null,
        /** The floor last drawn: a new one takes its place when it is ready, so the plan never goes blank. */
        val floor: DrawnFloor? = null,
        val failure: AppError? = null,
        val noPlan: CampusMapUiState.NoPlan? = null,
        val bookable: Map<Long, BookableRoom> = emptyMap(),
        val bookableBuildings: Set<Int> = emptySet(),
        val bookingDate: LocalDate? = null,
        val busy: Busy? = null,
        val own: List<OwnRoomBooking> = emptyList(),
        val cancelling: Set<Long> = emptySet(),
        val cancelQuestion: BookingCancelQuestion? = null,
    ) {
        fun moved(kind: CameraMove.Kind, box: PlanBox) = copy(move = CameraMove((move?.id ?: 0) + 1, kind, box))

        fun moved(kind: CameraMove.Kind, room: MapRoom?): Model = room?.let { plan?.box(it.id) }?.let { moved(kind, it) } ?: this

        fun movedToBuilding(): Model = plan?.let { moved(CameraMove.Kind.BUILDING, it.extent) } ?: this
    }

    companion object {
        /** The saved-state key of the [CampusMapArgs] JSON ([argsOf]). */
        const val ARG = "campus_map_args"
        private const val KEY_BUILDING = "campus_map_building"
        private const val KEY_LEVEL = "campus_map_level"
        private const val KEY_ROOM = "campus_map_room"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val MAX_RESULTS = 30
        /** Кронверкский пр., 49 (`kronva` in `itmo_buildings.json`): the plan the map opens without a lesson. */
        private const val DEFAULT_BUILDING_ID = 13
        private val DAY_TIMEOUT = 2.seconds
        private const val STATUS_DRAFT = 4
        private const val STATUS_NEEDS_EDITING = 5
        private val json = Json { ignoreUnknownKeys = true }

        /** The saved-state entries of a map route's [args], for the Android shell and the iOS parameters. */
        fun argsOf(args: CampusMapArgs): Map<String, String> = mapOf(ARG to json.encodeToString(CampusMapArgs.serializer(), args))

        private fun decode(text: String): CampusMapArgs = json.decodeFromString(CampusMapArgs.serializer(), text)
    }
}
