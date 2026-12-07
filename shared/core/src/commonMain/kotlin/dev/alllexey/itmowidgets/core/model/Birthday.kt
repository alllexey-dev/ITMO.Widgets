package dev.alllexey.itmowidgets.core.model

import dev.alllexey.itmowidgets.core.text.DateTexts
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.format

/**
 * A day of the year someone was born on, without the year: the app and Backend never keep the year. Backend sends it
 * as `MM-DD` in `UserData.birthday`; the own one also comes from the id token's `birthdate` (`YYYY-MM-DD`).
 */
data class Birthday(val month: Int, val day: Int) {

    /** The next day it is celebrated, [today] included. 29 February falls on 28 February in a year without it. */
    fun next(today: LocalDate): LocalDate {
        val thisYear = inYear(today.year)
        return if (thisYear >= today) thisYear else inYear(today.year + 1)
    }

    /** Days from [today] to [next]: 0 on the day itself. */
    fun daysUntil(today: LocalDate): Int = today.daysUntil(next(today))

    /** `12 марта`. */
    fun dayMonth(): String = LocalDate(LEAP_YEAR, month, day).format(DateTexts.DAY_MONTH)

    private fun inYear(year: Int): LocalDate =
        if (month == FEBRUARY && day == LEAP_DAY && !isLeap(year)) LocalDate(year, FEBRUARY, LEAP_DAY - 1) else LocalDate(year, month, day)

    companion object {
        private const val FEBRUARY = 2
        private const val LEAP_DAY = 29

        /** Any leap year: every `MM-DD` that exists at all is a date in it. */
        private const val LEAP_YEAR = 2024
        private val WIRE = Regex("""(\d{2})-(\d{2})""")
        private val BIRTHDATE = Regex("""\d{4}-(\d{2})-(\d{2})""")

        /** Backend's `MM-DD`; null for anything that is not a calendar day. */
        fun fromWire(value: String?): Birthday? = of(WIRE.matchEntire(value?.trim() ?: return null))

        /** The id token's `birthdate`, `YYYY-MM-DD`: the year is dropped here. */
        fun fromBirthdate(value: String?): Birthday? = of(BIRTHDATE.matchEntire(value?.trim() ?: return null))

        private fun of(match: MatchResult?): Birthday? {
            val (month, day) = match?.destructured ?: return null
            return try {
                // A date that exists in a leap year exists as a birthday; 02-30 and month 13 throw.
                LocalDate(LEAP_YEAR, month.toInt(), day.toInt())
                Birthday(month.toInt(), day.toInt())
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private fun isLeap(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    }
}
