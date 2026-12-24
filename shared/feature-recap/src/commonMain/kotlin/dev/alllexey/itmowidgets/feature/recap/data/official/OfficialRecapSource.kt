package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The official numbers, asked once: a complete answer is kept on the device and never asked again, because ITMO takes
 * its recap down on January 20 and the numbers of a finished year do not change. An answer with a gap is kept too and
 * asked again next time; what it already had stays. One instance per process.
 */
class OfficialRecapSource internal constructor(
    private val client: OfficialRecapClient,
    private val store: OfficialRecapStore,
    private val currentUser: CurrentUserProvider,
    private val dispatchers: AppDispatchers,
) : SessionDataCleaner {

    private val lock = Mutex()

    /** One question at a time: the second reader gets what the first one stored. */
    private val asking = Mutex()
    private var session = 0

    /** The student's numbers; all null when ITMO has no recap for them. Fails only with nothing stored. */
    suspend fun read(): AppResult<OfficialRecap> = asking.withLock { ask() }

    private suspend fun ask(): AppResult<OfficialRecap> {
        val owner = currentUser.getCurrentUser()?.isu ?: return AppResult.Failure(AppError.Unauthorized)
        val (started, stored) = lock.withLock { session to stored(owner) }
        if (stored?.complete == true) return AppResult.Success(stored.recap())
        val answer = when (val result = client.read()) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> return stored?.let { AppResult.Success(it.recap()) } ?: result
        }
        // No recap now is not kept: it may still come.
        if (answer == null) return AppResult.Success(stored?.recap() ?: OfficialRecap())
        val recap = answer.recap.orElse(stored?.recap())
        lock.withLock {
            // Signed out while the answer was on its way: nothing of it stays.
            if (session == started) save(recap.toStored(owner, answer.complete))
        }
        return AppResult.Success(recap)
    }

    override suspend fun clearSessionData() = lock.withLock {
        session++
        withContext(dispatchers.io) { store.clear() }
    }

    /** The stored numbers of [owner]; another account's are removed. */
    private suspend fun stored(owner: Int): StoredOfficialRecap? = withContext(dispatchers.io) {
        appResultOf({ AppError.Unknown() }) { store.read()?.takeIf { it.owner == owner } ?: null.also { store.clear() } }
            .let { (it as? AppResult.Success)?.value }
    }

    /** A full disk costs a request next time, not the numbers now. */
    private suspend fun save(stored: StoredOfficialRecap) {
        appResultOf({ AppError.Unknown() }) { withContext(dispatchers.io) { store.write(stored) } }
    }

    private fun OfficialRecap.orElse(other: OfficialRecap?) = OfficialRecap(
        hours = hours ?: other?.hours,
        place = place ?: other?.place,
        nights = nights ?: other?.nights,
        streamStudents = streamStudents ?: other?.streamStudents,
        barsTotal = barsTotal ?: other?.barsTotal,
    )
}
