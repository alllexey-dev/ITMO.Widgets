package dev.alllexey.itmowidgets.feature.recap.data.year

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** The parts of the student's year in My ITMO, each on its own: one that failed does not hide the others. */
internal class RecapYear(
    val lessons: AppResult<List<YearLesson>>,
    val grades: AppResult<List<YearGrade>>,
    val sport: AppResult<YearSport?>,
)

/**
 * Reads the whole year from My ITMO: the schedule in one answer, the record book by semester and the sport points by
 * sport semester. The feature asks for itself, as the schedule, the record book and the sport tab keep only the weeks
 * and semesters they show. Nothing is logged: it is the student's personal data.
 */
class RecapYearReader(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) {

    internal suspend fun read(): RecapYear = coroutineScope {
        val lessons = async { part { yearLessons(client.schedule.getPersonalSchedule(RECAP_START, RECAP_END)) } }
        val grades = async { part { grades() } }
        val sport = async { part { sport() } }
        RecapYear(lessons.await(), grades.await(), sport.await())
    }

    /** `2025/2026` and `2026/2027` of every program of the student. */
    private suspend fun grades(): List<YearGrade> = coroutineScope {
        client.recordBook.getSpecializations()
            .flatMap { program -> program.semesters.filter { it.studyYear.isOfRecap() }.map { program.mainPlan to it.semester } }
            .distinct()
            .map { (plan, semester) -> async { yearGrades(client.recordBook.getRecordBook(plan, semester), semester) } }
            .awaitAll()
            .flatten()
    }

    private suspend fun sport(): YearSport? = coroutineScope {
        client.sport.getSportSemesters()
            .filter { it.value.isOfRecap() }
            .map { semester -> async { client.sport.getSportScore(semester.id).attendances.orEmpty() } }
            .awaitAll()
            .flatten()
            .let(::yearSport)
    }

    private suspend fun <T> part(read: suspend () -> T): AppResult<T> =
        if (demo.isActive()) {
            AppResult.Failure(AppError.DemoUnavailable)
        } else {
            appResultOf({ it.toMyItmoAppError() }) { withContext(dispatchers.io) { read() } }
        }

    private fun String.isOfRecap() = RECAP_YEAR.toString() in this
}
