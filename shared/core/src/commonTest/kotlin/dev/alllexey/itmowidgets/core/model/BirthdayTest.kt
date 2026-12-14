package dev.alllexey.itmowidgets.core.model

import dev.alllexey.itmowidgets.core.text.AppLanguage
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BirthdayTest {
    private val selected = AppLanguage.current

    @AfterTest
    fun restore() = AppLanguage.select(selected.tag)

    @Test
    fun readsBackendsMonthAndDayAndTheTokensBirthdateWithoutItsYear() {
        assertEquals(Birthday(3, 12), Birthday.fromWire("03-12"))
        assertEquals(Birthday(2, 29), Birthday.fromWire(" 02-29 "))
        assertEquals(Birthday(3, 12), Birthday.fromBirthdate("2005-03-12"))
        assertEquals(Birthday(2, 29), Birthday.fromBirthdate("2005-02-29"))
    }

    @Test
    fun anythingThatIsNotACalendarDayIsNoBirthday() {
        for (value in listOf(null, "", "3-12", "13-01", "00-10", "02-30", "04-31", "2005-03-12", "03-12-2005")) {
            assertNull(Birthday.fromWire(value), "wire $value")
        }
        for (value in listOf(null, "", "03-12", "12.03.2005", "2005-13-01", "2005-02-30", "2005-03-12T00:00:00Z")) {
            assertNull(Birthday.fromBirthdate(value), "birthdate $value")
        }
    }

    @Test
    fun countsTheDaysToTheNextOneAcrossTheNewYear() {
        val birthday = Birthday(1, 1)
        assertEquals(0, birthday.daysUntil(LocalDate(2026, 1, 1)))
        assertEquals(1, birthday.daysUntil(LocalDate(2026, 12, 31)))
        assertEquals(364, birthday.daysUntil(LocalDate(2026, 1, 2)))
        assertEquals(LocalDate(2027, 1, 1), birthday.next(LocalDate(2026, 12, 7)))
        assertEquals(1, Birthday(12, 8).daysUntil(LocalDate(2026, 12, 7)))
    }

    @Test
    fun the29thOfFebruaryIsThe28thInAYearWithoutIt() {
        val birthday = Birthday(2, 29)
        assertEquals(LocalDate(2028, 2, 29), birthday.next(LocalDate(2028, 2, 1)))
        assertEquals(LocalDate(2027, 2, 28), birthday.next(LocalDate(2027, 2, 1)))
        assertEquals(0, birthday.daysUntil(LocalDate(2027, 2, 28)))
        assertEquals(1, birthday.daysUntil(LocalDate(2027, 2, 27)))
        // The day after it in 2027, the next one is the real 29th of 2028.
        assertEquals(LocalDate(2028, 2, 29), birthday.next(LocalDate(2027, 3, 1)))
    }

    @Test
    fun saysTheDayAndTheMonthInRussian() {
        AppLanguage.select("ru")
        assertEquals("12 марта", Birthday(3, 12).dayMonth())
        assertEquals("29 февраля", Birthday(2, 29).dayMonth())
        assertEquals("1 января", Birthday(1, 1).dayMonth())
    }

    @Test
    fun saysTheDayAndTheMonthInTheAppLanguage() {
        AppLanguage.select("en")
        assertEquals("7 September", Birthday(9, 7).dayMonth())
        assertEquals("29 February", Birthday(2, 29).dayMonth())
        AppLanguage.select("ru-Cyrs")
        assertEquals("7 сентября", Birthday(9, 7).dayMonth())
        assertEquals("12 апрѣля", Birthday(4, 12).dayMonth())
        assertEquals("1 іюня", Birthday(6, 1).dayMonth())
    }
}
