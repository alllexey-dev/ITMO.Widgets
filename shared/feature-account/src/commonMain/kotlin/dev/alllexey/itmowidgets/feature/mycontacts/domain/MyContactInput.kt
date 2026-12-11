package dev.alllexey.itmowidgets.feature.mycontacts.domain


/** Why a typed value is not sent. */
enum class MyContactProblem {
    /** Nothing typed. */
    EMPTY,

    /** Not an e-mail address by ISU's own check. */
    EMAIL,

    /** Not a complete Russian number in a format ISU's mask knows. */
    PHONE,

    /** Longer than ISU's fields take. */
    TOO_LONG,
}

/** A typed value checked as ISU's page checks it before it sends anything. */
sealed interface MyContactCheck {
    /** [value] is what is sent: trimmed, a phone in ISU's format `+7(XXX)XXX-XX-XX`. */
    data class Valid(val value: String) : MyContactCheck {
        override fun toString(): String = "Valid(redacted)"
    }

    data class Invalid(val problem: MyContactProblem) : MyContactCheck
}

/**
 * The checks of ISU's page 26 (`saveCont()`: its e-mail pattern, a phone without the mask's blanks, a site that is not
 * empty) and the length of its fields; social networks are any text, as ISU's page 7 takes them.
 */
object MyContactInput {
    /** `maxlength` of every contact field of ISU. */
    const val MAX_LENGTH = 4000

    /** The pattern of ISU's `saveCont()`, unchanged. */
    private val EMAIL = Regex(
        """^(([^<>()\[\]\\.,;:\s@"]+(\.[^<>()\[\]\\.,;:\s@"]+)*)|(".+"))@((\[[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}])|(([a-zA-Z\-0-9]+\.)+[a-zA-Z]{2,}))$""",
    )

    fun check(kind: MyContactKind, text: String): MyContactCheck {
        val value = text.trim()
        if (value.isEmpty()) return MyContactCheck.Invalid(MyContactProblem.EMPTY)
        if (value.length > MAX_LENGTH) return MyContactCheck.Invalid(MyContactProblem.TOO_LONG)
        return when (kind) {
            MyContactKind.EMAIL ->
                if (EMAIL.matches(value)) MyContactCheck.Valid(value) else MyContactCheck.Invalid(MyContactProblem.EMAIL)
            MyContactKind.PHONE ->
                IsuPhoneMask.format(value)?.let(MyContactCheck::Valid) ?: MyContactCheck.Invalid(MyContactProblem.PHONE)
            else -> MyContactCheck.Valid(value)
        }
    }
}
