package dev.alllexey.itmowidgets.feature.recap.data.page

import dev.alllexey.itmowidgets.feature.recap.data.year.YearGrade
import dev.alllexey.itmowidgets.feature.recap.data.year.YearLesson
import dev.alllexey.itmowidgets.feature.recap.data.year.YearSport
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** The object the page reads (docs/features/recap.md): the names of the fields are the page's. */
@Serializable
internal class PageData(val student: PageStudent, val all: PageTotals?) {
    /** Only the first and the last page would be left: no lessons, hours, disciplines or sport. */
    val isEmpty: Boolean
        get() = student.lessons.isEmpty() && student.hours == null && student.grades.isEmpty() && student.sport == null

    fun toJson(): String = PageJson.encodeToString(this)

    override fun toString(): String = "PageData"
}

/**
 * [start] is the first day of the student's year, 0 for the whole year. A lesson is a row: day, building, room, index
 * in [subjects], index in [teachers] or -1, kind. An absent number leaves its page out.
 */
@Serializable
internal class PageStudent(
    val start: Int,
    val people: Int?,
    val hours: PageHours?,
    val bars: Double?,
    val subjects: List<String>,
    val teachers: List<String>,
    val lessons: List<JsonArray>,
    val grades: List<PageGrade>,
    val sport: PageSport?,
    val friends: List<PageFriend>,
    val widgets: PageWidgets?,
)

@Serializable
internal class PageHours(val n: Int, val place: Int?, val nights: Int?)

@Serializable
internal class PageGrade(val name: String, val points: Double, val sem: Int)

/** [visits] are rows of a sport and its number of visits. */
@Serializable
internal class PageSport(val points: Int, val visits: List<JsonArray>, val contests: Int)

@Serializable
internal class PageFriend(val first: String, val last: String, val n: Int)

/** The student in ITMO.Widgets: the number, the students of the faculty, sign-ups by section (auto and by queue). */
@Serializable
internal class PageWidgets(val rank: Long?, val faculty: Long?, val auto: Map<String, Int>, val line: Map<String, Int>)

@Serializable
internal class PageTotals(val students: Long, val sportSignUps: Long)

/** What of the student's year ITMO answered; [friends] and [widgets] are Backend's part. */
internal fun pageStudent(
    official: OfficialRecap,
    lessons: List<YearLesson>,
    grades: List<YearGrade>,
    sport: YearSport?,
    friends: List<PageFriend>,
    widgets: PageWidgets?,
): PageStudent {
    val subjects = lessons.map { it.subject }.distinct()
    val teachers = lessons.mapNotNull { it.teacher }.distinct()
    val subjectAt = subjects.withIndex().associate { (i, name) -> name to i }
    val teacherAt = teachers.withIndex().associate { (i, name) -> name to i }
    return PageStudent(
        start = startDay(lessons),
        people = official.streamStudents,
        hours = official.hours?.let { PageHours(it, official.place, official.nights) },
        bars = official.barsTotal,
        subjects = subjects,
        teachers = teachers,
        lessons = lessons.map {
            JsonArray(
                listOf(
                    JsonPrimitive(it.day),
                    JsonPrimitive(it.building),
                    JsonPrimitive(it.room),
                    JsonPrimitive(subjectAt.getValue(it.subject)),
                    JsonPrimitive(it.teacher?.let(teacherAt::getValue) ?: -1),
                    JsonPrimitive(it.kind),
                ),
            )
        },
        grades = grades.map { PageGrade(it.name, it.points, it.semester) },
        sport = sport?.let { s ->
            PageSport(s.points, s.visits.map { (name, n) -> JsonArray(listOf(JsonPrimitive(name), JsonPrimitive(n))) }, s.contests)
        },
        friends = friends.sortedByDescending { it.n },
        widgets = widgets,
    )
}

/** A student who came in autumn has a year that starts with the first pair. */
private fun startDay(lessons: List<YearLesson>): Int =
    lessons.minOfOrNull { it.day }?.takeIf { it >= FIRST_AUTUMN_DAY } ?: 0

/** August 1 as a day of the year from 0. */
private const val FIRST_AUTUMN_DAY = 212

@OptIn(ExperimentalSerializationApi::class)
private val PageJson = Json { explicitNulls = false }
