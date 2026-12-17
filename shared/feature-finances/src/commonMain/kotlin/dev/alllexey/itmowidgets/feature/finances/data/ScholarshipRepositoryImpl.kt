package dev.alllexey.itmowidgets.feature.finances.data

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.finances.data.bell.ScholarshipBellEvents
import dev.alllexey.itmowidgets.feature.finances.data.demo.DemoScholarship
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipAnswer
import dev.alllexey.itmowidgets.feature.finances.domain.ScholarshipRepository
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One instance per process (the `financesModule` single): the student's Выплаты and assigned scholarships through
 * MyItmoApi; the last successful answer in [store] with its time, so the screen and Профиль read it offline; a
 * Выплата of a new date since the previous answer goes to the [bell]. The demo answers from [DemoScholarship] and
 * sends nothing. Sign-out removes the file; an answer that lands after it is dropped. Nothing here is logged: amounts
 * are personal financial data, and the bank account my.itmo sends masked is dropped before anything is kept.
 *
 * The Выплаты decide the refresh: their failure is the refresh's. The assigned scholarships are read best-effort,
 * since their shape is known only from the site's code and the feature is whole without them: a failure there keeps
 * the assignments of the stored answer (none before the first).
 */
@OptIn(ExperimentalAtomicApi::class)
class ScholarshipRepositoryImpl internal constructor(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val store: ScholarshipFileStore,
    private val bell: ScholarshipBellEvents,
    private val currentUser: CurrentUserProvider,
    private val clock: Clock,
    private val time: AcademicTimeProvider,
    private val dispatchers: AppDispatchers,
) : ScholarshipRepository, SessionDataCleaner {

    private val state = MutableStateFlow<Loaded?>(null)
    private val lock = Mutex()
    private val generation = AtomicLong(0L)

    override fun observe(): Flow<ScholarshipAnswer?> = state
        .onStart { loaded() }
        .filterNotNull()
        .map { it.answer }

    override suspend fun refresh(): AppResult<ScholarshipAnswer> {
        if (demo.isActive()) {
            val answer = DemoScholarship.answer(clock.now(), time.today())
            state.value = Loaded(null, answer)
            return AppResult.Success(answer)
        }
        loaded()
        val started = generation.load()
        val fetchedAt = clock.now()
        val kept = state.value?.stored?.assignments.orEmpty()
        val result = appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) {
                val payouts = client.finances.getScholarshipPayouts().storedPayouts()
                StoredScholarship(
                    owner = currentUser.getCurrentUser()?.isu,
                    fetchedAt = fetchedAt.toEpochMilliseconds(),
                    payouts = payouts,
                    assignments = assignments() ?: kept,
                )
            }
        }
        return when (result) {
            is AppResult.Failure -> result
            is AppResult.Success -> lock.withLock {
                // Signed out while the answer was on its way: nothing of it stays.
                if (generation.load() != started) return@withLock AppResult.Success(result.value.toAnswer())
                val previous = state.value?.answer
                val written = appResultOf({ AppError.Unknown(it) }) { withContext(dispatchers.io) { store.write(result.value) } }
                if (written is AppResult.Failure) return@withLock written
                val answer = result.value.toAnswer()
                state.value = Loaded(result.value, answer)
                bell.record(previous, answer)
                AppResult.Success(answer)
            }
        }
    }

    /** The assigned scholarships; null when my.itmo did not answer them, whatever the reason. */
    private suspend fun assignments(): List<StoredAssignment>? = try {
        client.finances.getScholarshipAssignments().storedAssignments()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    override suspend fun clearSessionData() = lock.withLock {
        generation.addAndFetch(1L)
        withContext(dispatchers.io) { store.clear() }
        state.value = Loaded(null, null)
    }

    /** The stored answer once per process; a corrupt file or another account's file is removed. */
    private suspend fun loaded() {
        if (state.value != null) return
        lock.withLock {
            if (state.value != null) return
            val owner = currentUser.getCurrentUser()?.isu
            val stored = withContext(dispatchers.io) {
                val read = try {
                    store.read()
                } catch (_: Exception) {
                    store.clear()
                    null
                }
                if (read?.owner != null && read.owner != owner) {
                    store.clear()
                    null
                } else {
                    read
                }
            }
            state.value = Loaded(stored, stored?.toAnswer())
        }
    }

    /** The answer in memory: [answer] null before the first successful one; [stored] null in the demo. */
    private class Loaded(val stored: StoredScholarship?, val answer: ScholarshipAnswer?)
}
