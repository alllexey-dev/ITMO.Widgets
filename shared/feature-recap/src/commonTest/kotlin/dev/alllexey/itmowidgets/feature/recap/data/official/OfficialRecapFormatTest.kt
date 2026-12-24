package dev.alllexey.itmowidgets.feature.recap.data.official

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json

class OfficialRecapFormatTest {

    private fun addresses(vararg urls: String) = recapAddresses(Json.parseToJsonElement(RecapFixtures.relevant(urls.toList())))

    @Test
    fun theAddressesAreFoundByTheirColumn() {
        val found = addresses(*RecapFixtures.ANIMATIONS.keys.map { RecapFixtures.address(it) }.toTypedArray())

        assertEquals(RecapNumber.entries.toSet(), found?.keys)
        assertEquals("hours_place", found?.get(RecapNumber.PLACE)?.parameters?.get("column"))
    }

    @Test
    fun anAddressOfAnotherHostOrWithoutHttpsIsNotTaken() {
        val found = addresses(
            RecapFixtures.address("hours", host = "functions.yandexcloud.net.example.org"),
            RecapFixtures.address("nights", scheme = "http"),
            RecapFixtures.address("student_bars"),
        )

        assertEquals(setOf(RecapNumber.BARS_TOTAL), found?.keys)
    }

    @Test
    fun anAnswerWithoutTheRecapOrOfAnotherShapeHasNoAddresses() {
        assertNull(recapAddresses(Json.parseToJsonElement(RecapFixtures.relevant(null))))
        for (other in listOf("null", "[]", "{}", """{"result":[]}""", """{"result":{"actual":[1,{"pages":[{"layers":{}}]}]}}""")) {
            assertNull(recapAddresses(Json.parseToJsonElement(other)), other)
        }
    }

    @Test
    fun aCounterReadsWhereItStops() {
        val counter = Json.parseToJsonElement(RecapFixtures.ANIMATIONS.getValue("hours"))

        assertEquals(321.0, recapNumber(RecapNumber.HOURS, counter))
    }

    @Test
    fun aNumberOfAnotherLayerIsNotTaken() {
        val renamed = Json.parseToJsonElement(RecapFixtures.animation("total", "12"))

        assertNull(recapNumber(RecapNumber.NIGHTS, renamed))
        assertNull(recapNumber(RecapNumber.NIGHTS, Json.parseToJsonElement("""{"layers":[{"ty":5,"nm":"count"}]}""")))
        assertNull(recapNumber(RecapNumber.NIGHTS, Json.parseToJsonElement("[]")))
    }

    @Test
    fun numbersAreReadAsItmoWritesThem() {
        assertEquals(1047.0, numberIn("1047"))
        assertEquals(1047.0, numberIn("1 047"))
        assertEquals(12047.0, numberIn("12\u00a0047 часов"))
        assertEquals(1354.5, numberIn("1\u202f354,5"))
        assertEquals(16.0, numberIn("16 раз"))
        assertEquals(16.0, numberIn("Целых 16 1234"))
        assertNull(numberIn("ни разу"))
    }
}
