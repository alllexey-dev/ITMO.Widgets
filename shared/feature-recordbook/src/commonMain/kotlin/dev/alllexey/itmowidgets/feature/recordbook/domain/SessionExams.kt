package dev.alllexey.itmowidgets.feature.recordbook.domain

import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookAssessmentKind
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubject
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookSubjectStatus
import kotlinx.datetime.LocalDateTime

/**
 * An exam or a credit ahead in the own schedule ([lesson], of [work]) and the [consultation] of the same subject
 * before it; [subject] is the recordbook's subject when the lesson was matched to one.
 */
data class SessionExam(
    val lesson: SubjectLesson,
    val work: SessionWork,
    val consultation: SubjectLesson?,
    val subject: RecordbookSubject? = null,
)

/**
 * The session's lessons in the own schedule. My ITMO's recordbook has an exam's date at most; the schedule has its
 * time and room, and its consultation, as lessons of the session's types ([SessionWork]).
 */
object SessionExams {

    /**
     * Days of the own schedule, from today, that the session's lessons are looked for in: ten weeks reach from the
     * session's opening (1 December, 15 May) past its last exams, in one request for the whole range.
     */
    const val WINDOW_DAYS = 70

    /**
     * The first exam or credit of [lessons] that is not over at [now] (one running is still the next), with the
     * subject's first consultation that is not over and starts before it. A consultation after the exam belongs to
     * no exam here. A cancelled lesson is gone from the schedule cache, so it is never the next.
     */
    fun next(lessons: List<SubjectLesson>, now: LocalDateTime): SessionExam? {
        val ahead = lessons.filter { it.endsAt > now }.sortedBy { it.startsAt }
        val exam = ahead.firstOrNull { SessionWork.of(it.typeId)?.isAssessment == true } ?: return null
        val consultation = ahead.firstOrNull {
            it.subjectId == exam.subjectId && SessionWork.of(it.typeId) == SessionWork.CONSULTATION && it.startsAt < exam.startsAt
        }
        return SessionExam(exam, SessionWork.of(exam.typeId)!!, consultation)
    }

    /**
     * The next exam among the subjects of a period still to pass: physical education and passed subjects are left out,
     * as a credit given early leaves its lesson in the schedule. A lesson belongs to a subject by the shared id (My
     * ITMO's `discipline_id` is the schedule's `subject_id` for every discipline but physical education), else by
     * the one subject with its normalised name ([subjectNameKey]); a name two disciplines share matches neither.
     */
    fun nextOf(subjects: List<RecordbookSubject>, lessons: List<SubjectLesson>, now: LocalDateTime): SessionExam? {
        val open = subjects.filter { !it.isPhysicalEducation }
            .groupBy { it.disciplineId }
            // An exam and a coursework share a discipline: it is passed when every row of it is.
            .filterValues { rows -> rows.any { it.status != RecordbookSubjectStatus.PASSED } }
        val byName = open.values.groupBy { subjectNameKey(it.first().name) }
            .mapValues { (_, disciplines) -> disciplines.singleOrNull() }
        fun subjectOf(lesson: SubjectLesson): RecordbookSubject? {
            val rows = open[lesson.subjectId] ?: byName[subjectNameKey(lesson.subjectName)] ?: return null
            val ahead = rows.filter { it.status != RecordbookSubjectStatus.PASSED }
            // The exam's or credit's own row over a coursework's.
            return ahead.firstOrNull { it.assessmentKind != RecordbookAssessmentKind.OTHER } ?: ahead.first()
        }
        val matched = lessons.mapNotNull { lesson -> subjectOf(lesson)?.let { lesson to it } }
        val next = next(matched.map { it.first }, now) ?: return null
        return next.copy(subject = matched.first { it.first == next.lesson }.second)
    }

    private val SubjectLesson.startsAt: LocalDateTime get() = LocalDateTime(date, start)
    private val SubjectLesson.endsAt: LocalDateTime get() = LocalDateTime(date, end)
}
