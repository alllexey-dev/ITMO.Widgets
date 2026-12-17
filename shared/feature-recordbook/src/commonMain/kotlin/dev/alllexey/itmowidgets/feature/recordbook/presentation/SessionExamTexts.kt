package dev.alllexey.itmowidgets.feature.recordbook.presentation

import dev.alllexey.itmowidgets.core.lesson.isOnlinePlaceholder
import dev.alllexey.itmowidgets.core.schedule.SessionWork
import dev.alllexey.itmowidgets.core.schedule.SubjectLesson
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.buildingShortTitle
import dev.alllexey.itmowidgets.core.text.roomShortTitle
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.plus

/** An exam's or a consultation's lesson in one line, for the recordbook's hero and the subject page. */
internal object SessionExamTexts {

    /** `Ближайший экзамен`; a credit says which. */
    fun nextTitle(work: SessionWork): UiText = UiText.Res(
        when (work) {
            SessionWork.CREDIT -> RecordbookStrings.recordbook_next_credit
            SessionWork.GRADED_CREDIT -> RecordbookStrings.recordbook_next_graded_credit
            SessionWork.EXAM, SessionWork.CONSULTATION -> RecordbookStrings.recordbook_next_exam
        },
    )

    /**
     * `пт, 15 января, 10:00 · 1229, Ломо`: `Сегодня` and `Завтра` instead of a near date, `онлайн` for a remote one,
     * only the time when the schedule gives no place.
     */
    fun line(lesson: SubjectLesson, today: LocalDate): UiText {
        val time = UiText.Joined(listOf(day(lesson.date, today), UiText.Dynamic(lesson.start.format(DateTexts.TIME))), ", ")
        val place = place(lesson) ?: return time
        return UiText.Res(RecordbookStrings.recordbook_exam_place, listOf(time, place))
    }

    private fun day(date: LocalDate, today: LocalDate): UiText = when (date) {
        today -> UiText.Res(RecordbookStrings.recordbook_exam_today)
        today.plus(1, DateTimeUnit.DAY) -> UiText.Res(RecordbookStrings.recordbook_exam_tomorrow)
        else -> UiText.Dynamic(date.format(DateTexts.SHORT_WEEKDAY_DAY_MONTH))
    }

    /** `1229, Ломо` as a lesson card writes it; `онлайн` for a remote exam, which has no room. */
    private fun place(lesson: SubjectLesson): UiText? {
        val online = lesson.formatId == REMOTE_FORMAT || isOnlinePlaceholder(lesson.room) || isOnlinePlaceholder(lesson.building)
        if (online) return UiText.Res(CoreStrings.lesson_pill_online)
        val parts = listOfNotNull(
            lesson.room?.trim()?.takeIf(String::isNotEmpty)?.let(::roomShortTitle),
            lesson.building?.trim()?.takeIf(String::isNotEmpty)?.let { buildingShortTitle(it) },
        )
        return if (parts.isEmpty()) null else UiText.Joined(parts, ", ")
    }

    /** MyITMO's `format_id` of a remote lesson. */
    private const val REMOTE_FORMAT = 3
}
