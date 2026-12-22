package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.schedule.ScheduleRefreshGateway
import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.core.schedule.SubjectLessonsGateway
import dev.alllexey.itmowidgets.core.schedule.subjectsIn
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.recordbook.domain.SessionExams
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectBindingStore
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectContext
import dev.alllexey.itmowidgets.feature.recordbook.domain.SubjectContextResolver
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * The lessons section of the subject page; [teachers] are everyone who has run the subject in this half-year, `null`
 * when the page keeps the ones it shows. [session] are
 * the bound subject's exams, credits and consultations ahead, for `Баллы`.
 */
data class SubjectLessonsUpdate(
    val lessons: SubjectLessonsState,
    val teachers: List<SubjectTeacher>?,
    val session: List<SubjectLesson> = emptyList(),
)

/**
 * The subject's lessons in the next [WINDOW_DAYS] of the own schedule and the schedule subject they belong to: a
 * stored binding, an exact match, or a proposal the viewer confirms or rejects. One instance serves one page. The
 * schedule is read [SessionExams.WINDOW_DAYS] ahead, so the binding and the exam also see the session past the list's
 * four weeks, and back to the start of the half-year, so the binding and the teachers outlive the last lesson.
 */
class SubjectLessonsLoader(
    private val lessonsGateway: SubjectLessonsGateway,
    private val scheduleRefresh: ScheduleRefreshGateway,
    private val bindings: SubjectBindingStore,
    private val contextResolver: SubjectContextResolver,
    private val time: AcademicTimeProvider,
) {
    /** Bumped after a binding is written so the lesson flow is re-evaluated. */
    private val bindingVersion = MutableStateFlow(0)

    /**
     * Refreshes the own schedule ahead once, then follows its lessons; the days behind are refreshed meanwhile, and a
     * failure there only leaves what is stored. A binding written through [bind] and
     * a change of [proposalRejected] match them again; [fallbackTeachers] stand in while no own lesson names one.
     */
    fun observe(
        subject: RecordbookSubject,
        proposalRejected: Flow<Boolean>,
        fallbackTeachers: List<SubjectTeacher>,
    ): Flow<SubjectLessonsUpdate> = channelFlow {
        val today = time.today()
        val end = today.plus(SessionExams.WINDOW_DAYS, DateTimeUnit.DAY)
        val refresh = scheduleRefresh.refreshOwnSchedule(today, end)
        val start = StudyHalf.of(today).firstDay
        if (start < today) launch { scheduleRefresh.refreshOwnSchedule(start, today.minus(1, DateTimeUnit.DAY)) }
        combine(lessonsGateway.observeOwnLessons(start, end), bindingVersion, proposalRejected) { lessons, _, rejected ->
            lessons to rejected
        }.collectLatest { (lessons, rejected) ->
            val matched = match(subject, lessons, today, rejected)
            val shown = if (refresh is AppResult.Failure && lessons.none { it.date >= today }) {
                matched.copy(lessons = SubjectLessonsState.Error(refresh.error))
            } else {
                matched.copy(teachers = matched.teachers ?: fallbackTeachers)
            }
            send(shown)
        }
    }

    /** The viewer agrees that [subjectId] in the schedule is [disciplineId]. */
    suspend fun bind(disciplineId: Long, subjectId: Long) {
        bindings.put(disciplineId, subjectId)
        bindingVersion.update { it + 1 }
    }

    /** Binds over the whole read window; the list shows the bound lessons of [WINDOW_DAYS] from [today]. */
    private suspend fun match(
        subject: RecordbookSubject,
        lessons: List<SubjectLesson>,
        today: LocalDate,
        rejected: Boolean,
    ): SubjectLessonsUpdate {
        val context = contextResolver.resolve(subject, subjectsIn(lessons), bindings.get(subject.disciplineId))
        val own = (context as? SubjectContext.Bound)?.let { bound -> lessons.filter { it.subjectId == bound.subjectId } }
        val (past, ahead) = own.orEmpty().partition { it.date < today }
        val listEnd = today.plus(WINDOW_DAYS, DateTimeUnit.DAY)
        val listed = ahead.filter { it.date <= listEnd }
        // Whoever comes next goes first, then the latest seen.
        val teachers = teachersOf(ahead + past.asReversed()).ifEmpty { null }
        val state = when (context) {
            is SubjectContext.Bound ->
                if (listed.isEmpty()) SubjectLessonsState.Unmatched
                else SubjectLessonsState.Content(listed, context.source)
            is SubjectContext.Proposed ->
                if (rejected) SubjectLessonsState.Unmatched else SubjectLessonsState.Proposed(context.candidate)
            is SubjectContext.Ambiguous ->
                if (rejected) SubjectLessonsState.Unmatched else SubjectLessonsState.Ambiguous(context.candidates)
            SubjectContext.Unmatched -> SubjectLessonsState.Unmatched
            SubjectContext.NotApplicable -> SubjectLessonsState.Hidden
        }
        return SubjectLessonsUpdate(state, teachers, ahead.filter { SessionWork.of(it.typeId) != null })
    }

    /** Distinct people by ISU (or name without one), each with the lesson types they run. */
    private fun teachersOf(lessons: List<SubjectLesson>): List<SubjectTeacher> =
        lessons.filter { !it.teacherFio.isNullOrBlank() }
            .groupBy { it.teacherIsu?.toString() ?: it.teacherFio!!.trim() }
            .values
            .map { group ->
                val roles = group.groupingBy { it.typeId }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
                SubjectTeacher(group.first().teacherFio!!.trim(), group.first().teacherIsu, roles)
            }

    private companion object {
        const val WINDOW_DAYS = 28
    }
}
