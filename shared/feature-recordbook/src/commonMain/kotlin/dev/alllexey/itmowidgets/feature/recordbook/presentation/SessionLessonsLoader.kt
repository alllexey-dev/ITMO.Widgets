package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.schedule.ScheduleRefreshGateway
import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.core.schedule.SubjectLessonsGateway
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.recordbook.domain.SessionExams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/**
 * The session's own lessons ahead (exams, credits, consultations) for the recordbook's hero: the own schedule of the
 * next [SessionExams.WINDOW_DAYS] days is refreshed once per [observe], then followed in its cache. A failed refresh
 * leaves what the cache has; the hero then says nothing more rather than an error.
 */
class SessionLessonsLoader(
    private val lessons: SubjectLessonsGateway,
    private val scheduleRefresh: ScheduleRefreshGateway,
    private val time: AcademicTimeProvider,
) {
    fun observe(): Flow<List<SubjectLesson>> = flow {
        val today = time.today()
        val end = today.plus(SessionExams.WINDOW_DAYS, DateTimeUnit.DAY)
        scheduleRefresh.refreshOwnSchedule(today, end)
        emitAll(lessons.observeOwnLessons(today, end).map { all -> all.filter { SessionWork.of(it.typeId) != null } })
    }
}
