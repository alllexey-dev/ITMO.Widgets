package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.location.MapDestination
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlot
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.CameraMove
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.FloorDrawing
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanCameras
import kotlinx.datetime.LocalDate

/** The campus map (`Карта`, docs/features/map.md): a building's plan with a room, a route or search over it. */
sealed interface CampusMapUiState {
    data object Loading : CampusMapUiState

    /** «Не удалось загрузить» with «Повторить». */
    data class Failed(val error: AppError) : CampusMapUiState

    /** «У корпуса нет плана»: the lesson's [building] and «Открыть в Картах» when its place is known. */
    data class NoPlan(val building: String, val destination: MapDestination?) : CampusMapUiState

    /**
     * The plan: what the native [map] view draws, the [buildings] and [levels] to switch, the selected [room] or the
     * [trip], the [search] panel and a [notice] about a lesson room that is not on the plan. [loading] while a building
     * or a route is on its way: the plan stays and a spinner says so. [canGoBack] while Back has a layer to close
     * (`CampusMapViewModel.back`) before it leaves the map. [cancelQuestion] while `Отменить бронь?` is asked.
     */
    data class Plan(
        val map: MapScene,
        val buildings: List<BuildingChip>,
        val levels: List<LevelChip>,
        val room: RoomCard?,
        val trip: TripView?,
        val search: SearchView,
        val notice: UiText?,
        val loading: Boolean = false,
        val canGoBack: Boolean = false,
        val cancelQuestion: BookingCancelQuestion? = null,
    ) : CampusMapUiState
}

/**
 * What the platform map view draws: one floor of a building ([drawing]) with what lies over it, each a GeoJSON text for
 * the source of [CampusMapStyle] of the same name, and where the camera goes. [cameras] answers where that is for the
 * view's size; a [move] is served once. [selectedRoomId] is null when nothing is chosen on the shown building.
 */
data class MapScene(
    val buildingId: Int,
    val drawing: FloorDrawing,
    val matches: String,
    val route: String,
    val selection: String,
    val selectedRoomId: String?,
    val cameras: PlanCameras,
    val move: CameraMove? = null,
)

/** A building of the switcher: the directory's short [label]. */
data class BuildingChip(val id: Int, val label: String, val selected: Boolean)

/** A floor of the switcher: "1" for level 0; [marked] when the shown route passes it or a chosen kind of place is there. */
data class LevelChip(val level: Int, val label: UiText, val selected: Boolean, val marked: Boolean = false)

/**
 * The selected room: «2403», «4 этаж, Кронверкский пр., 49», a [note] when the lesson room only nearly matched; [icon]
 * is the mark of its kind (`CampusMapStyle.IMAGES`). [booking] when MyITMO lets the student book the room.
 */
data class RoomCard(
    val roomId: String,
    val title: UiText,
    val subtitle: UiText,
    val note: UiText?,
    val icon: String,
    val booking: RoomBookingView? = null,
)

/**
 * The booking part of the room card: `Бронь до 21 декабря` ([title]), the bookable [days] with the picked one
 * selected, and the picked day's [availability]. [form] opens the booking form for the picked day
 * (`Забронировать`). [own] lists the student's own upcoming bookings of the room.
 */
data class RoomBookingView(
    val title: UiText,
    val days: List<BookingDayChip>,
    val availability: RoomAvailability,
    val form: RoomBookingFormArgs,
    val own: List<OwnBookingRow> = emptyList(),
) {
    /** The picked day: what a booking from the card starts from. */
    val date: LocalDate? get() = days.firstOrNull { it.selected }?.date
}

/**
 * The student's own booking of the room: [text] `Сегодня, 12:00–14:00 · согласована`; [cancellable] while MyITMO
 * still lets it be cancelled (`Отменить бронь`), [cancelling] while that is on its way.
 */
data class OwnBookingRow(val id: Long, val text: UiText, val cancellable: Boolean, val cancelling: Boolean = false)

/** `Отменить бронь?` over the map for the own booking [bookingId], [text] naming the room and the time. */
data class BookingCancelQuestion(val bookingId: Long, val text: UiText)

/** One-shot messages of the map: how a cancellation ended. */
sealed interface CampusMapEvent {
    data class Message(val text: UiText) : CampusMapEvent
}

/** A day of the booking picker: `Сегодня`, `Завтра`, `чт, 17`. */
data class BookingDayChip(val date: LocalDate, val label: UiText, val selected: Boolean)

/** The picked day of a bookable room: on its way, failed (`Повторить`), or its half hours. */
sealed interface RoomAvailability {
    data object Loading : RoomAvailability

    data object Failed : RoomAvailability

    /**
     * The day from `DaySlots.OPENS` to `DaySlots.CLOSES` in half hours ([slots], each with its times), the [ticks]
     * under the strip (`08:00`, `13:00`, ...) spread evenly from its start to its end, and the free time in words
     * ([summary]).
     */
    data class Ready(val slots: List<DaySlot>, val ticks: List<String>, val summary: UiText) : RoomAvailability
}

/** An end of the route: А, where it starts, or Б, where it goes. */
enum class RouteEnd { FROM, TO }

/**
 * «Маршрут» from [from] (А) to [to] (Б, null until chosen), its [steps] and the one shown. While [picking] an end, the
 * search and a tap on the plan choose it. [steps] is empty without [to]; [notFound] when the plan has no way at all.
 */
data class TripView(
    val from: UiText,
    val to: UiText?,
    val steps: List<TripStep>,
    val current: Int,
    val picking: RouteEnd? = null,
    val notFound: Boolean = false,
) {
    val step: TripStep? get() = steps.getOrNull(current)
}

/** One step: a floor, a stair, the yard, or «По городу» with the system Maps [destination]. */
data class TripStep(val kind: TripStepKind, val title: UiText, val text: UiText, val counter: UiText, val destination: MapDestination?)

/** What a step is, with its mark. */
enum class TripStepKind(val icon: String) {
    FLOOR("walk"),
    STAIRS_UP("stairs_up"),
    STAIRS_DOWN("stairs_down"),
    LIFT("lift"),
    YARD("yard"),
    CITY("entrance"),
    ARRIVED("default"),
}

/**
 * Search over the shown building, then [elsewhere] in the others; [places] filter by kind when the query is empty.
 * While [picking] a route end it is open from the start, with the building's entrances before anything is typed.
 * [covered] while a room opened from the place's list is shown over it: the place stays selected, the list closed.
 */
data class SearchView(
    val query: String,
    val places: List<PlaceChip>,
    val results: List<SearchResult>,
    val elsewhere: List<SearchResult>,
    val picking: RouteEnd? = null,
    val covered: Boolean = false,
) {
    val active: Boolean get() = !covered && (query.isNotBlank() || places.any { it.selected } || picking != null)
    val empty: Boolean get() = active && results.isEmpty() && elsewhere.isEmpty()
}

data class PlaceChip(val place: Place, val label: UiText, val selected: Boolean) {
    val icon: String get() = place.icon
}

/**
 * A room found: «1124», «1 этаж, Ломоносова» (the building only in [CampusMapUiState.Plan.search]'s elsewhere), with
 * the mark of its kind.
 */
data class SearchResult(val buildingId: Int, val roomId: String, val title: UiText, val subtitle: UiText, val icon: String = "default")
