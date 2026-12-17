package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.lesson.LessonTarget
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.core.schedule.lessonTypeName
import dev.alllexey.itmowidgets.core.testing.subjectLesson
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubject
import dev.alllexey.itmowidgets.feature.recordbook.recordbookSubject
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionExamsPresentationTest {
    private val today = LocalDate(2027, 1, 12)
    private val kronva = UiText.Joined(listOf(UiText.Dynamic("1506"), UiText.Res(CoreStrings.schedule_building_kronva)), ", ")

    private fun at(day: UiText, time: String) = UiText.Joined(listOf(day, UiText.Dynamic(time)), ", ")

    // --- the line

    @Test fun `a lesson's line says the day, the time and the room with its building`() {
        val exam = subjectLesson(1, "2027-01-15", typeId = 5, start = "10:00")
        assertEquals(
            UiText.Res(RecordbookStrings.recordbook_exam_place, listOf(at(UiText.Dynamic("пт, 15 января"), "10:00"), kronva)),
            SessionExamTexts.line(exam, today),
        )
    }

    @Test fun `today and tomorrow are said in words`() {
        val todays = subjectLesson(1, "2027-01-12", typeId = 5, start = "15:20")
        val tomorrows = subjectLesson(2, "2027-01-13", typeId = 5, start = "08:20")
        assertEquals(
            UiText.Res(RecordbookStrings.recordbook_exam_place, listOf(at(UiText.Res(RecordbookStrings.recordbook_exam_today), "15:20"), kronva)),
            SessionExamTexts.line(todays, today),
        )
        assertEquals(
            UiText.Res(RecordbookStrings.recordbook_exam_place, listOf(at(UiText.Res(RecordbookStrings.recordbook_exam_tomorrow), "08:20"), kronva)),
            SessionExamTexts.line(tomorrows, today),
        )
    }

    @Test fun `an online exam without a room says online`() {
        val remote = subjectLesson(1, "2027-01-15", typeId = 5, start = "10:00").copy(room = null, building = null, formatId = 3)
        val placeholder = subjectLesson(2, "2027-01-15", typeId = 5, start = "10:00").copy(room = "Дистант", building = null)
        val online = UiText.Res(
            RecordbookStrings.recordbook_exam_place,
            listOf(at(UiText.Dynamic("пт, 15 января"), "10:00"), UiText.Res(CoreStrings.lesson_pill_online)),
        )
        assertEquals(online, SessionExamTexts.line(remote, today))
        assertEquals(online, SessionExamTexts.line(placeholder, today))
    }

    @Test fun `an exam without a place has only its time`() {
        val nowhere = subjectLesson(1, "2027-01-15", typeId = 5, start = "10:00").copy(room = " ", building = null)
        assertEquals(at(UiText.Dynamic("пт, 15 января"), "10:00"), SessionExamTexts.line(nowhere, today))
    }

    @Test fun `the hero's title names a credit, an exam otherwise`() {
        assertEquals(UiText.Res(RecordbookStrings.recordbook_next_exam), SessionExamTexts.nextTitle(SessionWork.EXAM))
        assertEquals(UiText.Res(RecordbookStrings.recordbook_next_credit), SessionExamTexts.nextTitle(SessionWork.CREDIT))
        assertEquals(UiText.Res(RecordbookStrings.recordbook_next_graded_credit), SessionExamTexts.nextTitle(SessionWork.GRADED_CREDIT))
    }

    // --- the subject page

    private fun scores(subject: RecordbookSubject, lessons: List<SubjectLesson>) =
        SubjectPresenter.scores(
            SubjectScoresInput(
                official = subject,
                subject = subject,
                barsEnabled = false,
                barsError = null,
                controls = emptyList(),
                controlsError = null,
                sport = null,
                sheet = null,
                links = null,
                scope = ResourceScope(subject.disciplineId, subject.name, "2026-1"),
                today = today,
                timeZone = TimeZone.of("Europe/Moscow"),
                sessionLessons = lessons,
                now = LocalDateTime(2027, 1, 12, 12, 0),
            ),
        )

    @Test fun `the subject page lists the exam ahead, then its consultation, each opening the lesson sheet`() {
        val consultation = subjectLesson(1, "2027-01-14", typeId = 10, start = "13:30")
        val exam = subjectLesson(2, "2027-01-15", typeId = 9, start = "10:00")
        val rows = scores(recordbookSubject().copy(rate = null), listOf(consultation, exam)).session
        assertEquals(listOf(lessonTypeName(9), lessonTypeName(10)), rows.map { it.title })
        assertEquals(listOf(SessionExamTexts.line(exam, today), SessionExamTexts.line(consultation, today)), rows.map { it.line })
        assertEquals(listOf(false, true), rows.map { it.consultation })
        assertEquals(listOf(2L, 1L), rows.map { (it.target as LessonTarget.Lesson).args.pairId })
    }

    @Test fun `a passed subject, one without an exam ahead and an exam already over show no rows`() {
        val exam = subjectLesson(2, "2027-01-15", typeId = 5)
        assertTrue(scores(recordbookSubject(), listOf(exam)).session.isEmpty())
        assertTrue(scores(recordbookSubject().copy(rate = null), emptyList()).session.isEmpty())
        val over = subjectLesson(3, "2027-01-12", typeId = 5, start = "08:20")
        assertTrue(scores(recordbookSubject().copy(rate = null), listOf(over)).session.isEmpty())
    }
}
