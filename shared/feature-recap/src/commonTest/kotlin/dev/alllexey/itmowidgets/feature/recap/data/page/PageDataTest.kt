package dev.alllexey.itmowidgets.feature.recap.data.page

import dev.alllexey.itmowidgets.feature.recap.data.year.YearGrade
import dev.alllexey.itmowidgets.feature.recap.data.year.YearLesson
import dev.alllexey.itmowidgets.feature.recap.data.year.YearSport
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import kotlin.test.Test
import kotlin.test.assertEquals

class PageDataTest {

    private fun lesson(day: Int, subject: String, teacher: String?) = YearLesson(day, 13, "1229", subject, teacher, 1)

    @Test
    fun aWholeYearIsWrittenAsThePageReadsIt() {
        val student = pageStudent(
            OfficialRecap(hours = 321, place = 4567, nights = 7, streamStudents = 123, barsTotal = 987.5),
            listOf(lesson(40, "Физика", "Образцов Иван"), lesson(41, "История", null), lesson(42, "Физика", "Образцов Иван")),
            listOf(YearGrade("Физика", 90.0, 2)),
            YearSport(30, listOf("Йога" to 3), 0),
            listOf(PageFriend("Анна", "Условная", 2), PageFriend("Лев", "Абзацев", 9)),
            PageWidgets(rank = 5, faculty = 12, auto = mapOf("Йога" to 2), line = emptyMap()),
        )

        assertEquals(
            """{"student":{"start":0,"people":123,"hours":{"n":321,"place":4567,"nights":7},"bars":987.5,""" +
                """"subjects":["Физика","История"],"teachers":["Образцов Иван"],""" +
                """"lessons":[[40,13,"1229",0,0,1],[41,13,"1229",1,-1,1],[42,13,"1229",0,0,1]],""" +
                """"grades":[{"name":"Физика","points":90.0,"sem":2}],"sport":{"points":30,"visits":[["Йога",3]],"contests":0},""" +
                """"friends":[{"first":"Лев","last":"Абзацев","n":9},{"first":"Анна","last":"Условная","n":2}],""" +
                """"widgets":{"rank":5,"faculty":12,"auto":{"Йога":2},"line":{}}},"all":{"students":700,"sportSignUps":80}}""",
            PageData(student, PageTotals(700, 80)).toJson(),
        )
    }

    @Test
    fun whatIsMissingIsNotWritten() {
        val student = pageStudent(OfficialRecap(place = 9, nights = 4), emptyList(), emptyList(), null, emptyList(), null)

        assertEquals(
            """{"student":{"start":0,"subjects":[],"teachers":[],"lessons":[],"grades":[],"friends":[]}}""",
            PageData(student, null).toJson(),
        )
    }

    @Test
    fun aStudentWhoCameInAutumnStartsWithTheFirstPair() {
        fun start(vararg days: Int) =
            pageStudent(OfficialRecap(), days.map { lesson(it, "Физика", null) }, emptyList(), null, emptyList(), null).start

        assertEquals(243, start(250, 243))
        assertEquals(0, start(11, 243))
    }
}
