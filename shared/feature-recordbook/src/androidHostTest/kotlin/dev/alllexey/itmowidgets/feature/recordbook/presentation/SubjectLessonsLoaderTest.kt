package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.schedule.ScheduleSubject
import dev.alllexey.itmowidgets.core.testing.FakeScheduleRefreshGateway
import dev.alllexey.itmowidgets.core.testing.FakeSubjectLessonsGateway
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.subjectLesson
import dev.alllexey.itmowidgets.feature.recordbook.FakeSubjectBindingStore
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectContext
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectContextResolver
import dev.alllexey.itmowidgets.feature.recordbook.recordbookSubject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SubjectLessonsLoaderTest {
    private val lessons = FakeSubjectLessonsGateway()
    private val scheduleRefresh = FakeScheduleRefreshGateway()
    private val bindings = FakeSubjectBindingStore()
    private val loader = SubjectLessonsLoader(lessons, scheduleRefresh, bindings, SubjectContextResolver(),
        FixedAcademicTime(LocalDate(2026, 9, 7)))
    private val rejected = MutableStateFlow(false)
    private val fallback = listOf(SubjectTeacher("Тестовый преподаватель", null, emptyList()))

    private fun TestScope.observe(): List<SubjectLessonsUpdate> = mutableListOf<SubjectLessonsUpdate>().also { updates ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            loader.observe(recordbookSubject(), rejected, fallback).collect(updates::add)
        }
    }

    @Test fun `the own schedule is refreshed for ten weeks from today and then back to the start of the half-year`() = runTest {
        observe(); advanceUntilIdle()
        assertEquals(listOf(LocalDate(2026, 9, 7) to LocalDate(2026, 11, 16), LocalDate(2026, 9, 1) to LocalDate(2026, 9, 6)),
            scheduleRefresh.requests)
        assertEquals(listOf(LocalDate(2026, 9, 1) to LocalDate(2026, 11, 16)), lessons.observedWindows)
    }

    @Test fun `the teachers stay after the last lesson and those with lessons ahead go first`() = runTest {
        val lecture = subjectLesson(1, "2026-09-02", subjectId = 1L, typeId = 1, teacherIsu = 1, teacherFio = "Лектор Л. Л.")
        val lab = subjectLesson(2, "2026-09-04", subjectId = 1L, typeId = 2, teacherIsu = 2, teacherFio = "Лаборант Л. Л.")
        val exam = subjectLesson(3, "2026-09-03", subjectId = 1L, typeId = 5, teacherIsu = 1, teacherFio = "Лектор Л. Л.")
        lessons.lessons.value = listOf(lecture, exam, lab)
        val updates = observe(); advanceUntilIdle()
        assertEquals(listOf("Лаборант Л. Л.", "Лектор Л. Л."), updates.last().teachers?.map { it.name })
        assertEquals(SubjectLessonsState.Unmatched, updates.last().lessons)
        assertTrue(updates.last().session.isEmpty())

        val next = subjectLesson(4, "2026-09-08", subjectId = 1L, typeId = 1, teacherIsu = 1, teacherFio = "Лектор Л. Л.")
        lessons.lessons.value = listOf(lecture, exam, lab, next); advanceUntilIdle()
        assertEquals(listOf("Лектор Л. Л.", "Лаборант Л. Л."), updates.last().teachers?.map { it.name })
        assertEquals(SubjectLessonsState.Content(listOf(next), SubjectContext.Source.EXACT), updates.last().lessons)
    }

    @Test fun `without the network the teachers of the stored lessons behind still show`() = runTest {
        scheduleRefresh.result = AppResult.Failure(AppError.Network)
        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-02", subjectId = 1L, teacherFio = "Лектор Л. Л."))
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Error(AppError.Network), updates.last().lessons)
        assertEquals(listOf("Лектор Л. Л."), updates.last().teachers?.map { it.name })
    }

    @Test fun `the list keeps to four weeks while the exam and its consultation come from the whole window`() = runTest {
        val lecture = subjectLesson(1, "2026-09-08", subjectId = 1L)
        val later = subjectLesson(2, "2026-10-20", subjectId = 1L)
        val consultation = subjectLesson(3, "2026-11-09", subjectId = 1L, typeId = 10)
        val exam = subjectLesson(4, "2026-11-10", subjectId = 1L, typeId = 5)
        val other = subjectLesson(5, "2026-11-11", subjectId = 2L, name = "Другой предмет", typeId = 5)
        lessons.lessons.value = listOf(lecture, later, consultation, exam, other)
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Content(listOf(lecture), SubjectContext.Source.EXACT), updates.last().lessons)
        assertEquals(listOf(consultation, exam), updates.last().session)
    }

    @Test fun `an exact subject with only its exam past four weeks has no lessons listed and still its exam`() = runTest {
        val exam = subjectLesson(4, "2026-11-10", subjectId = 1L, typeId = 6)
        lessons.lessons.value = listOf(exam)
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Unmatched, updates.last().lessons)
        assertEquals(listOf(exam), updates.last().session)
    }

    @Test fun `a proposal that is not confirmed brings no exam`() = runTest {
        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-08", subjectId = 555L, name = "Тестовый предмет", typeId = 5))
        val updates = observe(); advanceUntilIdle()
        assertTrue(updates.last().lessons is SubjectLessonsState.Proposed)
        assertTrue(updates.last().session.isEmpty())
    }

    @Test fun `an exact match shows its lessons with the teachers they name`() = runTest {
        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-08", subjectId = 1L, typeId = 3, teacherFio = "Практик П. П."))
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Content(lessons.lessons.value, SubjectContext.Source.EXACT), updates.last().lessons)
        assertEquals(listOf(SubjectTeacher("Практик П. П.", 300001, listOf(3))), updates.last().teachers)
    }

    @Test fun `a binding written through the loader matches the lessons again`() = runTest {
        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-08", subjectId = 555L, name = "Тестовый  ПРЕДМЕТ", teacherFio = "Иванов И. И."))
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Proposed(ScheduleSubject(555L, "Тестовый  ПРЕДМЕТ", setOf(10L))), updates.last().lessons)
        assertEquals(fallback, updates.last().teachers)

        loader.bind(1L, 555L); advanceUntilIdle()
        assertEquals(mapOf(1L to 555L), bindings.bindings)
        assertEquals(SubjectLessonsState.Content(lessons.lessons.value, SubjectContext.Source.CONFIRMED), updates.last().lessons)
        assertEquals(listOf(SubjectTeacher("Иванов И. И.", 300001, listOf(1))), updates.last().teachers)
    }

    @Test fun `a rejected proposal is unmatched and stores nothing`() = runTest {
        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-08", subjectId = 555L, name = "Тестовый  ПРЕДМЕТ"))
        val updates = observe(); advanceUntilIdle()
        rejected.value = true; advanceUntilIdle()
        assertEquals(SubjectLessonsState.Unmatched, updates.last().lessons)
        assertTrue(bindings.bindings.isEmpty())
    }

    @Test fun `a failed refresh without stored lessons is an error that keeps the shown teachers`() = runTest {
        scheduleRefresh.result = AppResult.Failure(AppError.Network)
        val updates = observe(); advanceUntilIdle()
        assertEquals(SubjectLessonsState.Error(AppError.Network), updates.last().lessons)
        assertNull(updates.last().teachers)

        lessons.lessons.value = listOf(subjectLesson(1, "2026-09-08", subjectId = 1L))
        advanceUntilIdle()
        assertEquals(SubjectLessonsState.Content(lessons.lessons.value, SubjectContext.Source.EXACT), updates.last().lessons)
    }
}
