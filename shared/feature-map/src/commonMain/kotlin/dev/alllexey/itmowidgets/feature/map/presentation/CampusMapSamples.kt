package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.location.MapDestination
import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.booking.BusyInterval
import dev.alllexey.itmowidgets.feature.map.domain.booking.DaySlots
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.FloorDrawer
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.GeoJson
import dev.alllexey.itmowidgets.feature.map.presentation.drawing.PlanCameras
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toInstant

/** Fictional map states for the previews, the screenshot baselines and the iOS snapshot tests. */
object CampusMapSamples {
    private val kronva = MapDestination("Кронверкский пр., 49", "Кронверкский проспект, 49, Санкт-Петербург", 59.9567751, 30.308711)

    private val scene: MapScene by lazy {
        val plan = PlanSamples.plan
        MapScene(
            buildingId = 13,
            drawing = FloorDrawer(plan).draw(3),
            matches = GeoJson.EMPTY,
            route = GeoJson.EMPTY,
            selection = GeoJson.EMPTY,
            selectedRoomId = null,
            cameras = PlanCameras(plan.building.frame, plan.extent),
        )
    }

    private val buildings = listOf(
        BuildingChip(13, "Кронверкский пр., 49", selected = true),
        BuildingChip(273, "ул. Ломоносова, 9", selected = false),
        BuildingChip(279, "пер. Гривцова, 14-16", selected = false),
    )

    private val levels = (0..4).map { LevelChip(it, UiText.Res(MapStrings.map_floor_short, listOf(it + 1)), it == 3) }

    private val places = listOf(Place.RESTROOMS, Place.FOOD, Place.COWORKING, Place.CLOAKROOM, Place.ENTRANCES)
        .map { PlaceChip(it, it.text, selected = false) }

    private val idle = SearchView("", places, emptyList(), emptyList())

    val Room = CampusMapUiState.Plan(
        map = scene,
        buildings = buildings,
        levels = levels,
        room = RoomCard(
            roomId = "71",
            title = UiText.Dynamic("2403"),
            subtitle = UiText.Joined(listOf(UiText.Res(MapStrings.map_kind_education), UiText.Res(MapStrings.map_floor, listOf(4))), " · "),
            note = null,
            icon = "room",
        ),
        trip = null,
        search = idle,
        notice = null,
    )

    val Approximate = Room.copy(
        room = Room.room!!.copy(
            title = UiText.Dynamic("1224"),
            note = UiText.Res(MapStrings.map_room_approximate, listOf("1224в", UiText.Dynamic("1224"))),
        ),
    )

    val Route = Room.copy(
        room = null,
        levels = levels.map { it.copy(marked = it.level == 0 || it.level == 3) },
        trip = TripView(
            from = UiText.Dynamic("1124"),
            to = UiText.Dynamic("2403"),
            steps = listOf(
                step(TripStepKind.FLOOR, UiText.Res(MapStrings.map_step_floor_title, listOf(1)), UiText.Res(MapStrings.map_step_floor_to_entrance, listOf(1)), 1),
                TripStep(
                    TripStepKind.CITY,
                    UiText.Res(MapStrings.map_step_city_title),
                    UiText.Res(MapStrings.map_step_city, listOf("Кронверкский пр., 49")),
                    UiText.Res(MapStrings.map_route_step, listOf(2, 4)),
                    kronva,
                ),
                step(TripStepKind.STAIRS_UP, UiText.Res(MapStrings.map_step_up_title), UiText.Res(MapStrings.map_step_up, listOf(4)), 3),
                step(TripStepKind.FLOOR, UiText.Res(MapStrings.map_step_floor_title, listOf(4)), UiText.Res(MapStrings.map_step_floor_to_target, listOf(4, UiText.Dynamic("2403"))), 4),
            ),
            current = 2,
        ),
    )

    val City = Route.copy(trip = Route.trip!!.copy(current = 1))

    /** «Отсюда» from 2403: where to is picked by the search, the entrances offered first. */
    val Pick = Route.copy(
        trip = TripView(from = UiText.Dynamic("2403"), to = null, steps = emptyList(), current = 0, picking = RouteEnd.TO),
        search = idle.copy(
            picking = RouteEnd.TO,
            results = listOf(SearchResult(13, "469", UiText.Res(MapStrings.map_kind_entrance), UiText.Res(MapStrings.map_floor, listOf(1)), "entrance")),
        ),
    )

    /** Another building on its way: the shown plan stays under the spinner. */
    val Switching = Room.copy(room = null, loading = true)

    val Search = Room.copy(
        room = null,
        search = SearchView(
            query = "14",
            places = places,
            results = listOf(
                SearchResult(13, "18", UiText.Dynamic("1404"), subtitle(UiText.Res(MapStrings.map_kind_education), UiText.Res(MapStrings.map_floor, listOf(4))), "room"),
                SearchResult(13, "262", UiText.Dynamic("1419"), subtitle(UiText.Dynamic("Lemon Classroom"), UiText.Res(MapStrings.map_floor, listOf(4))), "coworking"),
            ) + (1405..1410).map { number ->
                // More rows than the sheet holds: it stops at its height and scrolls.
                SearchResult(13, "$number", UiText.Dynamic("$number"), subtitle(UiText.Res(MapStrings.map_kind_education), UiText.Res(MapStrings.map_floor, listOf(4))), "room")
            },
            elsewhere = listOf(
                SearchResult(273, "1", UiText.Dynamic("1410"), subtitle(UiText.Res(MapStrings.map_kind_education), UiText.Res(MapStrings.map_floor, listOf(1)), UiText.Dynamic("ул. Ломоносова, 9")), "room"),
            ),
        ),
    )

    val Missing = Room.copy(room = null, notice = UiText.Res(MapStrings.map_room_missing, listOf("9999")))

    val NoPlan = CampusMapUiState.NoPlan("Вяземский пер., 5-7", MapDestination("Вяземский пер., 5-7", "Вяземский переулок, 5-7", 59.97, 30.30))

    val Failed = CampusMapUiState.Failed(AppError.Network)

    // Booking: Tuesday 15 December 2026 at 12:10 in Moscow; the coworking 1419 can be booked a week ahead, the
    // classroom 2403 from tomorrow to the day after, the hall 1216 five days ahead. The states are built on each read,
    // so their dates are formatted in the language of the capture that reads them.
    private val moscow = TimeZone.of("Europe/Moscow")
    private val today = LocalDate(2026, 12, 15)
    private val now = LocalDateTime(today, LocalTime(12, 10)).toInstant(moscow)
    private val coworking = BookableRoom(isuRoomId = 262, categoryId = 1, minDays = 0, maxDays = 7)
    private val classroom = BookableRoom(isuRoomId = 59, categoryId = 2, minDays = 1, maxDays = 3, competingRequests = true)
    private val hall = BookableRoom(isuRoomId = 77, categoryId = 3, minDays = 0, maxDays = 5)
    private val bookablePlaces = listOf(PlaceChip(Place.BOOKABLE, Place.BOOKABLE.text, selected = false)) + places

    private val coworkingCard = RoomCard(
        roomId = "262",
        title = UiText.Dynamic("1419"),
        subtitle = subtitle(UiText.Dynamic("Lemon Classroom"), UiText.Res(MapStrings.map_floor, listOf(4))),
        note = null,
        icon = "coworking",
    )

    private val classroomCard = RoomCard(
        roomId = "59",
        title = UiText.Dynamic("2403"),
        subtitle = subtitle(UiText.Res(MapStrings.map_kind_education), UiText.Res(MapStrings.map_floor, listOf(4))),
        note = null,
        icon = "room",
    )

    private val hallCard = RoomCard(
        roomId = "77",
        title = UiText.Dynamic("1216"),
        subtitle = subtitle(UiText.Dynamic("Актовый зал"), UiText.Res(MapStrings.map_floor, listOf(2))),
        note = null,
        icon = "hall",
    )

    private fun bookable(
        day: Int,
        availability: RoomAvailability,
        own: List<OwnBookingRow> = emptyList(),
        room: BookableRoom = coworking,
        card: RoomCard = coworkingCard,
        title: String = "1419",
    ) = Room.copy(
        room = card.copy(
            booking = BookingTexts.view(
                room, room.window(today)!!, LocalDate(2026, 12, day), today, availability,
                RoomBookingFormArgs(room.isuRoomId, title, "Кронверкский пр., 49", 3, LocalDate(2026, 12, day).toString()),
            ).copy(own = own),
        ),
        search = idle.copy(places = bookablePlaces),
    )

    private fun ownRow(id: Long, day: Int, from: LocalTime, to: LocalTime, status: String, cancellable: Boolean = true, cancelling: Boolean = false) =
        OwnBookingRow(
            id = id,
            text = UiText.Res(
                MapStrings.map_booking_own_row,
                listOf(BookingTexts.day(LocalDate(2026, 12, day), today), from.format(DateTexts.TIME), to.format(DateTexts.TIME), UiText.Res(status)),
            ),
            cancellable = cancellable,
            cancelling = cancelling,
        )

    private fun day(day: Int, vararg busy: Pair<LocalTime, LocalTime>): RoomAvailability {
        val date = LocalDate(2026, 12, day)
        val intervals = busy.map { (from, to) -> BusyInterval(LocalDateTime(date, from).toInstant(moscow), LocalDateTime(date, to).toInstant(moscow)) }
        return BookingTexts.ready(DaySlots.of(date, intervals, now, moscow))
    }

    /** Today after noon: the morning gone by, two bookings, the rest free. */
    val BookingToday: CampusMapUiState.Plan get() = bookable(15, day(15, LocalTime(13, 0) to LocalTime(14, 30), LocalTime(17, 0) to LocalTime(19, 0)))

    /** Tomorrow with nothing booked. */
    val BookingFree: CampusMapUiState.Plan get() = bookable(16, day(16))

    /** A day booked from opening to closing. */
    val BookingFull: CampusMapUiState.Plan get() = bookable(17, day(17, LocalTime(8, 0) to LocalTime(12, 0), LocalTime(12, 0) to LocalTime(18, 30), LocalTime(18, 30) to LocalTime(23, 0)))

    val BookingLoading: CampusMapUiState.Plan get() = bookable(15, RoomAvailability.Loading)

    val BookingFailed: CampusMapUiState.Plan get() = bookable(15, RoomAvailability.Failed)

    /** The student's own bookings of the room under the day: one today, one being cancelled. */
    val BookingOwn: CampusMapUiState.Plan
        get() = bookable(
            15,
            day(15, LocalTime(13, 0) to LocalTime(14, 30), LocalTime(17, 0) to LocalTime(19, 0)),
            own = listOf(
                ownRow(9702, 15, LocalTime(17, 0), LocalTime(19, 0), MapStrings.map_booking_status_agreed),
                ownRow(9705, 17, LocalTime(10, 0), LocalTime(12, 0), MapStrings.map_booking_status_sent, cancelling = true),
            ),
        )

    /** `Отменить бронь?` over the map. */
    val BookingCancel: CampusMapUiState.Plan
        get() = BookingOwn.copy(
            cancelQuestion = BookingCancelQuestion(
                9702,
                UiText.Joined(
                    listOf(
                        UiText.Dynamic("1419"),
                        UiText.Res(MapStrings.map_book_when, listOf(BookingTexts.day(today, today), "17:00", "19:00")),
                    ),
                    ", ",
                ),
            ),
        )

    /** A classroom of MyITMO's classroom pool: tomorrow and the day after, a class in the morning. */
    val BookingClassroom: CampusMapUiState.Plan
        get() = bookable(16, day(16, LocalTime(8, 20) to LocalTime(11, 30)), room = classroom, card = classroomCard, title = "2403")

    /** An assembly hall booked five days ahead, an event in the evening. */
    val BookingHall: CampusMapUiState.Plan
        get() = bookable(18, day(18, LocalTime(17, 0) to LocalTime(21, 0)), room = hall, card = hallCard, title = "1216")

    /** `Можно забронировать` chosen: the building's bookable rooms. */
    val BookablePlace = Room.copy(
        room = null,
        search = idle.copy(
            places = bookablePlaces.map { it.copy(selected = it.place == Place.BOOKABLE) },
            results = listOf(
                SearchResult(13, "262", UiText.Dynamic("1419"), subtitle(UiText.Dynamic("Lemon Classroom"), UiText.Res(MapStrings.map_floor, listOf(4))), "coworking"),
                SearchResult(13, "301", UiText.Dynamic("2202"), subtitle(UiText.Res(MapStrings.map_kind_meetingroom), UiText.Res(MapStrings.map_floor, listOf(2))), "meeting"),
            ),
        ),
    )

    private fun subtitle(vararg parts: UiText) = UiText.Joined(parts.toList(), " · ")

    private fun step(kind: TripStepKind, title: UiText, text: UiText, index: Int) =
        TripStep(kind, title, text, UiText.Res(MapStrings.map_route_step, listOf(index, 4)), null)
}
