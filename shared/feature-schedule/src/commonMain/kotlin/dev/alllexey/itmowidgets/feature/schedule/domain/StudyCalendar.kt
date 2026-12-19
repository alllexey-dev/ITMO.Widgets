package dev.alllexey.itmowidgets.feature.schedule.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

/** Common dates only, from appendix 1 of ITMO orders 1058-од and 1164-од (docs/features/schedule.md).
 * No graduation-only breaks: a timetable does not tell us whether this is the student's final year.
 */
internal enum class StudyBreak(val vacation: Boolean = false) {
    WINTER(true), SUMMER(true), UNITY, NEW_YEAR, DEFENDER, WOMEN, SPRING, VICTORY, RUSSIA,
}

internal object StudyCalendar {
    private val academicYears = 2025..2026

    data class Period(val kind: StudyBreak, val first: LocalDate, val last: LocalDate = first)

    private val breaks = buildList {
        for (start in academicYears) {
            val spring = start + 1
            add(Period(StudyBreak.UNITY, LocalDate(start, 11, 4)))
            add(Period(StudyBreak.NEW_YEAR, LocalDate(start, 12, 31), LocalDate(spring, 1, 8)))
            add(Period(StudyBreak.WINTER, LocalDate(spring, 1, 29), LocalDate(spring, 2, 3)))
            add(Period(StudyBreak.DEFENDER, LocalDate(spring, 2, 23)))
            add(Period(StudyBreak.SPRING, LocalDate(spring, 5, 1)))
            add(Period(StudyBreak.RUSSIA, LocalDate(spring, 6, 12)))
            add(Period(StudyBreak.SUMMER, LocalDate(spring, 7, 1), LocalDate(spring, 8, 31)))
        }
        add(Period(StudyBreak.WOMEN, LocalDate(2026, 3, 9)))
        add(Period(StudyBreak.VICTORY, LocalDate(2026, 5, 9)))
        add(Period(StudyBreak.WOMEN, LocalDate(2027, 3, 8)))
        add(Period(StudyBreak.VICTORY, LocalDate(2027, 5, 9), LocalDate(2027, 5, 10)))
    }

    fun breakOn(date: LocalDate): Period? = breaks.firstOrNull { it.first <= date && date <= it.last }

    private val terms = academicYears.flatMap { year ->
        listOf(
            firstMonday(LocalDate(year, 9, 1))..LocalDate(year + 1, 1, 28),
            firstMonday(LocalDate(year + 1, 2, 4))..LocalDate(year + 1, 6, 30),
        )
    }

    private fun firstMonday(start: LocalDate) = start.minus(start.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    /** Week one contains the first teaching day. Only correct the observed +1 in My ITMO's week_number;
     * leave missing numbers, other conventions and years without a published calendar alone.
     */
    fun displayWeek(date: LocalDate, reported: Int): Int {
        val first = terms.firstOrNull { date in it }?.start ?: return reported
        val expected = first.daysUntil(date) / 7 + 1
        return if (reported == expected + 1) expected else reported
    }
}
