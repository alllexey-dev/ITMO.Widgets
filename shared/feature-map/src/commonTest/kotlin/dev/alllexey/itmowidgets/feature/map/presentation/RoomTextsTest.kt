package dev.alllexey.itmowidgets.feature.map.presentation

import dev.alllexey.itmowidgets.core.navigation.RoomBookingFormArgs
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.map.domain.booking.BookableRoom
import dev.alllexey.itmowidgets.feature.map.domain.rooms.MapRoom
import dev.alllexey.itmowidgets.shared.feature.map.MapStrings
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomTextsTest {
    @Test
    fun aBareNumberSaysWhatTheRoomIs() {
        assertEquals(
            UiText.Joined(listOf(UiText.Res(MapStrings.map_kind_education), floor(4)), " · "),
            RoomTexts.subtitle(room(number = "1404", name = "1404", kind = "education")),
        )
    }

    @Test
    fun aNameOfItsOwnIsNotRepeatedByTheKind() {
        assertEquals(
            UiText.Joined(listOf(UiText.Dynamic("Столовая"), floor(1)), " · "),
            RoomTexts.subtitle(room(number = "1110", name = "Столовая", kind = "canteen", level = 0)),
        )
    }

    @Test
    fun aSeatSaysItsRoom() {
        val seat = room(number = "7", name = "7", kind = MapRoom.SEAT, level = 2).copy(inRoom = "1302")
        val form = RoomBookingFormArgs(20727, "1302", "Кронверкский пр., 49", 2, "2026-12-16", seat = "7")

        assertEquals(UiText.Res(MapStrings.map_seat, listOf("7")), RoomTexts.title(seat))
        assertEquals(UiText.Joined(listOf(UiText.Dynamic("1302"), floor(3)), " · "), RoomTexts.subtitle(seat))
        assertEquals(UiText.Res(MapStrings.map_seat_in_room, listOf("1302", "7")), RoomBookingFormTexts.name(form))
        assertEquals(
            UiText.Res(MapStrings.map_book_participants_exact, listOf(1)),
            RoomBookingFormTexts.participants(BookableRoom(20727, 1262, minDays = 0, maxDays = 7, minCapacity = 1, maxCapacity = 1)),
        )
    }

    private fun floor(number: Int) = UiText.Res(MapStrings.map_floor, listOf(number))

    private fun room(number: String?, name: String?, kind: String, level: Int = 3) =
        MapRoom("1", 13, level, "room", kind, name, number, null, 30.0, 59.0)
}
