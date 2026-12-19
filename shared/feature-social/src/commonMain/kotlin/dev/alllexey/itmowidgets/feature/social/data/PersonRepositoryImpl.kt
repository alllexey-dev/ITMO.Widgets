package dev.alllexey.itmowidgets.feature.social.data

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.social.data.demo.DemoSocial
import dev.alllexey.itmowidgets.feature.social.domain.PersonRepository
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext

/**
 * A MyITMO directory profile through MyItmoApi 2.x. The person is missing on the observed HTTP 400 with
 * `error_code=100`, on HTTP 404, on a successful answer without a result and on a result for another ISU;
 * every other failure, another 400 among them, stays an error. The profile, photo and contact readers share
 * the cache. An earlier lookup must not overwrite a newer successful answer for the same person.
 */
class PersonRepositoryImpl(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : PersonRepository, SessionDataCleaner {
    private data class Answer(val request: Long, val person: Person)

    private data class Cache(
        val lastRequest: Long = 0,
        val clearedThrough: Long = 0,
        val people: Map<Int, Answer> = emptyMap(),
    )

    private val cache = MutableStateFlow(Cache())

    override fun cachedPerson(isu: Int): Person? = cache.value.people[isu]?.person

    override suspend fun person(isu: Int): AppResult<Person> {
        val request = cache.updateAndGet { it.copy(lastRequest = it.lastRequest + 1) }.lastRequest
        if (demo.isActive()) {
            return DemoSocial.person(isu)?.let { remember(request, it) }
                ?: AppResult.Failure(AppError.NotFound)
        }
        return try {
            withContext(dispatchers.io) {
                val personality = client.personalities.getPersonality(isu.toLong())
                    .takeIf { it.isu == isu.toLong() }
                    ?: return@withContext AppResult.Failure(AppError.NotFound)
                if (demo.isActive()) return@withContext AppResult.Failure(AppError.DemoUnavailable)
                remember(request, personality.toPerson(isu))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (missing: MyItmoException.Api) {
            AppResult.Failure(if (missing.meansMissingPerson()) AppError.NotFound else missing.toAppError())
        } catch (_: MyItmoException.Empty) {
            // A successful answer without a `result`.
            AppResult.Failure(AppError.NotFound)
        } catch (error: Exception) {
            AppResult.Failure(error.toAppError())
        }
    }

    override suspend fun clearSessionData() {
        cache.update { Cache(lastRequest = it.lastRequest, clearedThrough = it.lastRequest) }
    }

    private fun remember(request: Long, person: Person): AppResult<Person> {
        val current = cache.updateAndGet { state ->
            when {
                request <= state.clearedThrough -> state
                (state.people[person.isu]?.request ?: 0L) > request -> state
                else -> state.copy(people = state.people + (person.isu to Answer(request, person)))
            }
        }
        if (request <= current.clearedThrough) return AppResult.Failure(AppError.Unauthorized)
        // The slow caller must not put its stale value back on screen either.
        return AppResult.Success(current.people.getValue(person.isu).person)
    }

    private fun MyItmoException.Api.meansMissingPerson(): Boolean =
        status == HTTP_NOT_FOUND || (status == HTTP_BAD_REQUEST && errorCode == MISSING_PERSON_CODE)

    private companion object {
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_NOT_FOUND = 404
        const val MISSING_PERSON_CODE = 100
    }
}
