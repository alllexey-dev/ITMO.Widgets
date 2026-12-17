package dev.alllexey.itmowidgets.feature.recordbook.domain

import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.testing.subjectLesson
import dev.alllexey.itmowidgets.feature.recordbook.recordbookSubject
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionExamsTest {
    private val now = LocalDateTime(2027, 1, 12, 12, 0)

    private fun exam(pairId: Long, date: String, start: String = "10:00", subjectId: Long = 1L, typeId: Int = EXAM, name: String = "Тестовый предмет") =
        subjectLesson(pairId, date, subjectId = subjectId, name = name, typeId = typeId, start = start)

    // --- next

    @Test fun `no exam or credit in the lessons is no next exam`() {
        val lessons = listOf(exam(1, "2027-01-13", typeId = LECTURE), exam(2, "2027-01-14", typeId = CONSULTATION))
        assertNull(SessionExams.next(lessons, now))
        assertNull(SessionExams.next(emptyList(), now))
    }

    @Test fun `an exam later today is the next`() {
        val today = exam(1, "2027-01-12", start = "15:20")
        assertEquals(SessionExam(today, SessionWork.EXAM, consultation = null), SessionExams.next(listOf(today), now))
    }

    @Test fun `an exam that runs now is still the next and one over today is not`() {
        val running = exam(1, "2027-01-12", start = "11:40")
        val over = exam(2, "2027-01-12", start = "08:20", subjectId = 2L)
        val tomorrow = exam(3, "2027-01-13", subjectId = 3L)
        assertEquals(running, SessionExams.next(listOf(over, running, tomorrow), now)?.lesson)
        assertEquals(tomorrow, SessionExams.next(listOf(over, tomorrow), now)?.lesson)
    }

    @Test fun `of several exams the earliest is the next whatever their order`() {
        val first = exam(1, "2027-01-15", subjectId = 1L)
        val second = exam(2, "2027-01-19", subjectId = 2L)
        assertEquals(first, SessionExams.next(listOf(second, first), now)?.lesson)
    }

    @Test fun `an exam held over two pairs is named by its first`() {
        val first = exam(1, "2027-01-15", start = "10:00")
        val second = exam(2, "2027-01-15", start = "11:40")
        assertEquals(first, SessionExams.next(listOf(second, first), now)?.lesson)
    }

    @Test fun `a credit and a graded credit count as the next and say which`() {
        assertEquals(SessionWork.CREDIT, SessionExams.next(listOf(exam(1, "2027-01-15", typeId = CREDIT)), now)?.work)
        assertEquals(SessionWork.GRADED_CREDIT, SessionExams.next(listOf(exam(1, "2027-01-15", typeId = GRADED_CREDIT)), now)?.work)
    }

    @Test fun `the consultation before the exam goes with it`() {
        val consultation = exam(1, "2027-01-14", start = "13:30", typeId = CONSULTATION)
        val exam = exam(2, "2027-01-15")
        assertEquals(SessionExam(exam, SessionWork.EXAM, consultation), SessionExams.next(listOf(exam, consultation), now))
    }

    @Test fun `of two consultations ahead the first one goes with the exam`() {
        val first = exam(1, "2027-01-13", start = "13:30", typeId = CONSULTATION)
        val second = exam(2, "2027-01-14", start = "13:30", typeId = CONSULTATION)
        val exam = exam(3, "2027-01-15")
        assertEquals(first, SessionExams.next(listOf(exam, second, first), now)?.consultation)
    }

    @Test fun `a consultation after the exam, one already over or another subject's is not the exam's`() {
        val exam = exam(1, "2027-01-15")
        val after = exam(2, "2027-01-16", typeId = CONSULTATION)
        val over = exam(3, "2027-01-12", start = "08:20", typeId = CONSULTATION)
        val another = exam(4, "2027-01-14", subjectId = 2L, typeId = CONSULTATION)
        assertEquals(SessionExam(exam, SessionWork.EXAM, consultation = null), SessionExams.next(listOf(exam, after, over, another), now))
    }

    @Test fun `a consultation alone is no next exam`() {
        assertNull(SessionExams.next(listOf(exam(1, "2027-01-14", typeId = CONSULTATION)), now))
    }

    // --- nextOf

    private val math = recordbookSubject(id = 10L, name = "Математический анализ").copy(disciplineId = 1L, rate = null)
    private val history = recordbookSubject(id = 20L, name = "История").copy(disciplineId = 2L, rate = null)

    @Test fun `a lesson belongs to the subject with its discipline id`() {
        val lesson = exam(1, "2027-01-15", subjectId = 1L, name = "Матан")
        assertEquals(math, SessionExams.nextOf(listOf(math, history), listOf(lesson), now)?.subject)
    }

    @Test fun `without the id the one subject with the normalised name matches`() {
        val lesson = exam(1, "2027-01-15", subjectId = 900L, name = "  МАТЕМАТИЧЕСКИЙ   анализ ")
        val next = SessionExams.nextOf(listOf(math, history), listOf(lesson), now)
        assertEquals(math, next?.subject)
        val yo = recordbookSubject(id = 30L, name = "Ёмкостные цепи").copy(disciplineId = 3L, rate = null)
        assertEquals(yo, SessionExams.nextOf(listOf(yo), listOf(exam(2, "2027-01-15", subjectId = 901L, name = "емкостные цепи")), now)?.subject)
    }

    @Test fun `a name two disciplines share matches neither`() {
        val twin = history.copy(disciplineId = 3L, entryId = 30L)
        assertNull(SessionExams.nextOf(listOf(history, twin), listOf(exam(1, "2027-01-15", subjectId = 900L, name = "История")), now))
    }

    @Test fun `a lesson of no subject of the period is no next exam`() {
        assertNull(SessionExams.nextOf(listOf(math), listOf(exam(1, "2027-01-15", subjectId = 7L, name = "Физика")), now))
    }

    @Test fun `a passed subject's exam is left out for the next one`() {
        val passed = math.copy(rate = "5/A")
        val mathExam = exam(1, "2027-01-15", subjectId = 1L)
        val historyExam = exam(2, "2027-01-19", subjectId = 2L)
        val next = SessionExams.nextOf(listOf(passed, history), listOf(mathExam, historyExam), now)
        assertEquals(historyExam, next?.lesson)
        assertEquals(history, next?.subject)
    }

    @Test fun `the exam row is named over the coursework of the same discipline`() {
        val coursework = math.copy(controlType = "Курсовая работа", entryId = 11L)
        val next = SessionExams.nextOf(listOf(coursework, math), listOf(exam(1, "2027-01-15", subjectId = 1L)), now)
        assertEquals(math, next?.subject)
    }

    @Test fun `physical education is never the next exam`() {
        val pe = recordbookSubject(id = 7L, name = "Физическая культура и спорт (элективная)").copy(disciplineId = 6L, rate = null)
        assertNull(SessionExams.nextOf(listOf(pe), listOf(exam(1, "2027-01-15", subjectId = 6L, typeId = CREDIT)), now))
    }

    @Test fun `the consultation of a matched exam comes along`() {
        val consultation = exam(1, "2027-01-14", subjectId = 1L, typeId = CONSULTATION)
        val mathExam = exam(2, "2027-01-15", subjectId = 1L)
        val next = SessionExams.nextOf(listOf(math), listOf(consultation, mathExam), now)
        assertEquals(SessionExam(mathExam, SessionWork.EXAM, consultation, math), next)
    }

    private companion object {
        const val LECTURE = 1
        const val EXAM = 5
        const val CREDIT = 6
        const val GRADED_CREDIT = 9
        const val CONSULTATION = 10
    }
}
