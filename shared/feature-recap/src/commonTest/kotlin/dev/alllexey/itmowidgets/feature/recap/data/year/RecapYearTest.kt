package dev.alllexey.itmowidgets.feature.recap.data.year

import dev.alllexey.itmoapi.myitmo.recordbook.RecordBookEntry
import dev.alllexey.itmoapi.myitmo.schedule.Lesson
import dev.alllexey.itmoapi.myitmo.schedule.Schedule
import dev.alllexey.itmoapi.myitmo.sport.SportAttendance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class RecapYearTest {

    private fun lesson(type: Int, room: String? = "1229", building: String? = "Кронверкский пр., д.49, лит.А", subject: String? = "Физика") =
        Lesson(subject = subject, workTypeId = type, room = room, building = building, teacherName = "Образцов Иван Игоревич")

    private fun on(date: String, vararg lessons: Lesson) = Schedule(date = LocalDate.parse(date), lessons = lessons.toList())

    @Test
    fun onlyPairsOfTheYearAreCounted() {
        val lessons = yearLessons(
            listOf(
                on("2025-12-31", lesson(1)),
                on("2026-01-01", lesson(1)),
                // An exam, a test, a consultation and sport.
                on("2026-02-02", lesson(5), lesson(6), lesson(10), lesson(11), lesson(2)),
                on("2026-12-23", lesson(3)),
                on("2026-12-24", lesson(1)),
            ),
        )

        assertEquals(listOf(0 to 0, 32 to 2, 356 to 1), lessons.map { it.day to it.kind })
    }

    @Test
    fun aPlaceIsAsThePageKnowsIt() {
        fun place(room: String?, building: String?) =
            yearLessons(listOf(on("2026-03-02", lesson(1, room, building)))).single().let { it.building to it.room }

        assertEquals(13 to "1229", place("1229", "Кронверкский пр., д.49, лит.А"))
        assertEquals(273 to "2433/1", place("ауд. 2433/1", "ул.Ломоносова, д.9, лит. М"))
        assertEquals(13 to "1122а", place("1122а", "Кронверкский пр., д.49, лит.А"))
        assertEquals(0 to "", place("Актовый зал", "Вяземский пер., д.5-7, лит.А"))
        assertEquals(-1 to "", place(null, null))
    }

    @Test
    fun aPairWithoutASubjectIsLeftOut() {
        assertEquals(emptyList(), yearLessons(listOf(on("2026-03-02", lesson(1, subject = " "), lesson(1, subject = null)))))
    }

    @Test
    fun onlyDisciplinesClosedInTheYearAreCounted() {
        fun entry(name: String, points: Double?, at: String?) =
            RecordBookEntry(name = name, currentScore = points, examDate = at?.let(Instant::parse))

        val grades = yearGrades(
            listOf(
                entry(" Физика ", 74.46, "2026-01-20T07:00:00Z"),
                entry("История", 59.9, "2026-01-20T07:00:00Z"),
                entry("Алгебра", 90.0, "2025-12-30T07:00:00Z"),
                // New Year's Eve in UTC is already January in Moscow.
                entry("Анализ", 60.0, "2025-12-31T21:30:00Z"),
                entry("Экономика", 80.0, null),
                entry("Базы данных", null, "2026-12-20T07:00:00Z"),
            ),
            semester = 3,
        )

        assertEquals(listOf(YearGrade("Физика", 74.5, 3), YearGrade("Анализ", 60.0, 3)), grades)
    }

    @Test
    fun sportCountsVisitsBySectionAndAllPoints() {
        fun award(name: String, score: Int, at: String = "2026-10-01T10:00:00Z", kind: String = "Посещение (10 б)") =
            SportAttendance(name = name, score = score, date = Instant.parse(at), evaluationName = kind, isCompetition = kind == "Соревнование")

        val sport = yearSport(
            listOf(
                award("Йога", 10),
                award("Волейбол (мужчины)", 10),
                award("Волейбол (начинающие)", 5, kind = "Посещение"),
                award("Волейбол", 10, at = "2025-12-20T10:00:00Z"),
                award("Норматив", 7, kind = "Сдача норматива"),
                award("Кубок", 20, kind = "Соревнование"),
            ),
        )

        assertEquals(YearSport(points = 52, visits = listOf("Волейбол" to 2, "Йога" to 1), contests = 1), sport)
        assertNull(yearSport(emptyList()))
    }
}
