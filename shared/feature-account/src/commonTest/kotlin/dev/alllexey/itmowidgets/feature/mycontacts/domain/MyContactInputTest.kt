package dev.alllexey.itmowidgets.feature.mycontacts.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** The checks of ISU's page before a value is sent. */
class MyContactInputTest {

    @Test
    fun anEmailPassesIsusOwnPattern() {
        assertEquals(MyContactCheck.Valid("anna@example.com"), MyContactInput.check(MyContactKind.EMAIL, "  anna@example.com "))
        listOf("anna", "anna@", "anna@example", "an na@example.com", "anna@пример.рф").forEach {
            assertEquals(MyContactCheck.Invalid(MyContactProblem.EMAIL), MyContactInput.check(MyContactKind.EMAIL, it), it)
        }
    }

    @Test
    fun aPhoneIsSentInIsusFormat() {
        assertEquals(MyContactCheck.Valid("+7(921)123-45-67"), MyContactInput.check(MyContactKind.PHONE, "8 921 123 45 67"))
        assertEquals(MyContactCheck.Invalid(MyContactProblem.PHONE), MyContactInput.check(MyContactKind.PHONE, "+380 44 123 45 67"))
    }

    @Test
    fun aSiteOrASocialNetworkIsAnyTextThatFits() {
        assertEquals(MyContactCheck.Valid("example.com/anna"), MyContactInput.check(MyContactKind.SITE, "example.com/anna"))
        assertEquals(MyContactCheck.Valid("@anna"), MyContactInput.check(MyContactKind.TELEGRAM, "@anna"))
        assertEquals(MyContactCheck.Invalid(MyContactProblem.EMPTY), MyContactInput.check(MyContactKind.VK, "   "))
        assertEquals(
            MyContactCheck.Invalid(MyContactProblem.TOO_LONG),
            MyContactInput.check(MyContactKind.SITE, "a".repeat(MyContactInput.MAX_LENGTH + 1)),
        )
    }
}
