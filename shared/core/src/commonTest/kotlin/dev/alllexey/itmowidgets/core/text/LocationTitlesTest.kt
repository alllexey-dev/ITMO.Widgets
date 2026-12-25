package dev.alllexey.itmowidgets.core.text

import dev.alllexey.itmowidgets.shared.core.CoreStrings
import kotlin.test.Test
import kotlin.test.assertEquals

class LocationTitlesTest {

    @Test
    fun knownBuildingsTakeTheirCampusName() {
        mapOf(
            "Кронверкский проспект, 49" to CoreStrings.schedule_building_kronva,
            "ул. Ломоносова, 9" to CoreStrings.schedule_building_lomo,
            "Гривцова пер., 14" to CoreStrings.schedule_building_griva,
            "Биржевая линия, 14" to CoreStrings.schedule_building_birzha,
            "ул. Песочная, 14" to CoreStrings.schedule_building_pesochka,
            "ул. Чайковского, 11" to CoreStrings.schedule_building_chaika,
            "Вяземский пер., 5-7" to CoreStrings.schedule_building_vyazma
        ).forEach { (raw, title) -> assertEquals(UiText.Res(title), buildingShortTitle(raw, maxLength = 3)) }
    }

    @Test
    fun anUnknownBuildingStaysAsItIsOrCut() {
        assertEquals(UiText.Dynamic("Невский проспект, 1"), buildingShortTitle("Невский проспект, 1"))
        assertEquals(UiText.Dynamic("Невский пр"), buildingShortTitle("Невский проспект, 1", maxLength = 10))
    }

    @Test
    fun aRoomKeepsItsNumber() {
        assertEquals(UiText.Dynamic("1506"), roomShortTitle("Ауд. 1506"))
        assertEquals(UiText.Dynamic("2304/1"), roomShortTitle("2304/1 (лаб.)"))
        assertEquals(UiText.Res(CoreStrings.schedule_room_assembly_hall), roomShortTitle("Актовый зал"))
        assertEquals(UiText.Dynamic("Спортзал"), roomShortTitle("Спортзал"))
    }

    @Test
    fun aRoomKeepsTheLetterAndThePartThatTellItFromItsNeighbours() {
        mapOf(
            "1122а" to "1122а",
            "Ауд. 1122а" to "1122а",
            "1003А (усл)" to "1003А",
            "1016a" to "1016a",
            "1120б/3" to "1120б/3",
            "1220/12" to "1220/12",
            "1215-1" to "1215-1",
            "Lemon Classroom (1419)" to "1419",
        ).forEach { (raw, title) -> assertEquals(UiText.Dynamic(title), roomShortTitle(raw), raw) }
    }

    @Test
    fun aWordOrAnotherRoomAfterTheNumberIsNotPartOfIt() {
        listOf("1506ауд", "1506 а", "1506-1508", "1506/1508", "1506, 1508").forEach {
            assertEquals(UiText.Dynamic("1506"), roomShortTitle(it), it)
        }
        assertEquals(null, roomNumber("Спортзал"))
    }
}
