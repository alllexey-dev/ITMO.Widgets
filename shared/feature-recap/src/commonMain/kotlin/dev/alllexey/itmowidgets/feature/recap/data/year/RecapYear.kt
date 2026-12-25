package dev.alllexey.itmowidgets.feature.recap.data.year

import dev.alllexey.itmoapi.core.MOSCOW
import dev.alllexey.itmoapi.myitmo.recordbook.RecordBookEntry
import dev.alllexey.itmoapi.myitmo.schedule.Lesson
import dev.alllexey.itmoapi.myitmo.schedule.Schedule
import dev.alllexey.itmoapi.myitmo.sport.SportAttendance
import dev.alllexey.itmowidgets.core.text.roomNumber
import kotlin.math.round
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/** The year the recap is about, and the days it counts: January 1 to December 23. */
internal const val RECAP_YEAR = 2026
internal val RECAP_START = LocalDate(RECAP_YEAR, 1, 1)
internal val RECAP_END = LocalDate(RECAP_YEAR, 12, 23)

/** One pair the student had: [day] of the year from 0, [building] and [room] as the page knows them. */
internal data class YearLesson(
    val day: Int,
    val building: Int,
    val room: String,
    val subject: String,
    val teacher: String?,
    val kind: Int,
)

/** A discipline closed in the year, in the [semester] of the study plan. */
internal data class YearGrade(val name: String, val points: Double, val semester: Int)

/** The sport of the year: all [points], the [visits] of each section, the most visited first, and the [contests]. */
internal data class YearSport(val points: Int, val visits: List<Pair<String, Int>>, val contests: Int)

/** Lectures, practices and labs; exams, consultations and sport are not pairs. */
internal fun yearLessons(days: List<Schedule>): List<YearLesson> = days
    .filter { it.date in RECAP_START..RECAP_END }
    .sortedBy { it.date }
    .flatMap { day -> day.lessons.mapNotNull { it.toYearLesson(day.date.dayOfYear - 1) } }

private fun Lesson.toYearLesson(day: Int): YearLesson? {
    val kind = KINDS[workTypeId] ?: return null
    val subject = subject?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val room = room.orEmpty()
    return YearLesson(
        day = day,
        building = if (room.isEmpty()) NO_BUILDING else buildingOf(building.orEmpty()),
        room = roomNumber(room).orEmpty(),
        subject = subject,
        teacher = teacherName?.trim()?.takeIf(String::isNotEmpty),
        kind = kind,
    )
}

/** Closed in the year, with a passing number of points. */
internal fun yearGrades(entries: List<RecordBookEntry>, semester: Int): List<YearGrade> = entries.mapNotNull { entry ->
    val points = entry.currentScore?.takeIf { it >= PASSING_POINTS } ?: return@mapNotNull null
    val closed = entry.examDate?.toLocalDateTime(MOSCOW)?.date ?: return@mapNotNull null
    if (closed !in RECAP_START..RECAP_END) null else YearGrade(entry.name.trim(), round(points * 10) / 10, semester)
}

/** Null without a single award in the year. */
internal fun yearSport(awards: List<SportAttendance>): YearSport? {
    val year = awards.filter { it.date.toLocalDateTime(MOSCOW).date in RECAP_START..RECAP_END }
    if (year.isEmpty()) return null
    val visits = year
        .filter { !it.isCompetition && it.evaluationName.startsWith(VISIT, ignoreCase = true) }
        // `Волейбол (мужчины)` and `Волейбол (женщины)` are one sport.
        .groupingBy { it.name.substringBefore('(').trim() }
        .eachCount()
    return YearSport(
        points = year.sumOf { it.score },
        visits = visits.entries.sortedByDescending { it.value }.map { it.key to it.value },
        contests = year.count { it.isCompetition },
    )
}

/** The page draws five buildings by these ids; any other place is [OTHER_BUILDING]. */
private fun buildingOf(address: String): Int = BUILDINGS.firstOrNull { (street, _) -> street in address }?.second ?: OTHER_BUILDING

private val BUILDINGS = listOf("Кронв" to 13, "Ломон" to 273, "Биржев" to 275, "Гривц" to 279, "Песоч" to 15)
private const val OTHER_BUILDING = 0
private const val NO_BUILDING = -1

/** My ITMO's `work_type_id`: lecture, lab, practice, as the page numbers them. */
private val KINDS = mapOf(1 to 0, 3 to 1, 2 to 2)
private const val PASSING_POINTS = 60.0
private const val VISIT = "Посещение"
