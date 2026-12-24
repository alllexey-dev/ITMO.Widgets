package dev.alllexey.itmowidgets.feature.recap.data.page

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.recap.data.official.OfficialRecapSource
import dev.alllexey.itmowidgets.feature.recap.data.year.RecapYearReader
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What only ITMO.Widgets Backend knows: the friends, the student's number and sign-ups, and the totals of all users. */
internal class BackendPart(val friends: List<PageFriend>, val widgets: PageWidgets?, val totals: PageTotals?)

/** Backend's part of the year; null when Backend did not answer or may not be asked. */
internal fun interface BackendPartSource {
    suspend fun read(): BackendPart?
}

/** The year as it was put together; [whole] when every part answered, also with nothing. */
internal class BuiltYear(val data: PageData, val whole: Boolean)

/**
 * Puts the page's data together from ITMO's recap, My ITMO and Backend, all asked at once. The schedule is what the
 * whole film is drawn on, so nothing is shown without it; any other part that failed only leaves its pages out. A year
 * without gaps is kept in memory until sign-out, and one with gaps for [GAPS_KEPT]: long enough to open what the card
 * has collected, and asked again after that. One instance per process.
 */
class RecapPageBuilder internal constructor(
    private val official: OfficialRecapSource,
    private val year: RecapYearReader,
    private val backend: BackendPartSource,
    private val clock: Clock,
) : SessionDataCleaner {

    private val lock = Mutex()
    private val asking = Mutex()
    private var kept: BuiltYear? = null
    private var builtAt = Instant.DISTANT_PAST
    private var session = 0

    internal suspend fun build(): AppResult<BuiltYear> = asking.withLock {
        val (started, ready) = lock.withLock { session to kept?.takeIf { it.whole || clock.now() - builtAt < GAPS_KEPT } }
        if (ready != null) return AppResult.Success(ready)
        coroutineScope {
            val numbers = async { official.read() }
            val part = async { backend.read() }
            val mine = year.read()
            val lessons = when (val lessons = mine.lessons) {
                is AppResult.Success -> lessons.value
                is AppResult.Failure -> {
                    numbers.cancel()
                    part.cancel()
                    return@coroutineScope lessons
                }
            }
            val student = pageStudent(
                official = numbers.await().valueOrNull() ?: OfficialRecap(),
                lessons = lessons,
                grades = mine.grades.valueOrNull().orEmpty(),
                sport = mine.sport.valueOrNull(),
                friends = part.await()?.friends.orEmpty(),
                widgets = part.await()?.widgets,
            )
            val year = BuiltYear(
                data = PageData(student, part.await()?.totals),
                whole = listOf(numbers.await(), mine.grades, mine.sport).all { it is AppResult.Success } && part.await() != null,
            )
            lock.withLock {
                // Signed out while the answers were on their way: they are not kept.
                if (session == started) {
                    kept = year
                    builtAt = clock.now()
                }
            }
            AppResult.Success(year)
        }
    }

    override suspend fun clearSessionData() = lock.withLock {
        session++
        kept = null
    }

    private companion object {
        val GAPS_KEPT = 2.minutes
    }
}
