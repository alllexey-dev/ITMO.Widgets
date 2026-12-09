package dev.alllexey.itmowidgets.feature.mycontacts.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ISU's phone mask: what a number typed in any usual way becomes, and what ISU's mask does not take. */
class IsuPhoneMaskTest {

    @Test
    fun aMobileNumberInAnyUsualWritingTakesTheMobileMask() {
        listOf("89211234567", "+7 921 123-45-67", "7 (921) 123 45 67", "9211234567", "+7(921)123-45-67").forEach {
            assertEquals("+7(921)123-45-67", IsuPhoneMask.format(it), it)
        }
    }

    @Test
    fun aCityNumberTakesTheMaskOfItsCode() {
        assertEquals("+7(812)123-45-67", IsuPhoneMask.format("8 812 123-45-67"))
        assertEquals("+7(495)500-12-34", IsuPhoneMask.format("+7 495 500 12 34"))
        // A five-digit area code: the most specific mask wins over the three-digit one.
        assertEquals("+7(81439)451-23", IsuPhoneMask.format("8 81439 45123"))
    }

    @Test
    fun anIncompleteForeignOrUnknownNumberIsNotTaken() {
        listOf("", "8921123456", "892112345678", "+380 44 123 45 67", "71234567890", "телефон").forEach {
            assertNull(IsuPhoneMask.format(it), it)
        }
    }
}
