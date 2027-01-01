package dev.alllexey.itmowidgets.feature.sport.data.repository

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.client.sport.SportApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.sport.data.demo.DemoSport
import dev.alllexey.itmowidgets.core.friend.FriendRepository
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.sport.data.mapper.toModel
import dev.alllexey.itmowidgets.feature.sport.domain.model.FriendSportBooking
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAttempts
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAutoSignLimits
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportForecast
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportHealthGroup
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportQueue
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportQueueEntry
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportScore
import dev.alllexey.itmowidgets.feature.sport.domain.repository.SportDataRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SportDataRepositoryImpl(
    private val friendRepository: FriendRepository,
    private val backend: BackendGate,
    private val myItmo: MyItmoClient,
    private val sportApi: SportApi,
    private val scoreRepository: SportScoreRepositoryImpl,
    private val time: AcademicTimeProvider,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
    private val debtStore: SportDebtStore,
) : SportDataRepository, SessionDataCleaner {

    /** Bumped by [clearSessionData], so a response of the previous session cannot land in the next one. */
    private val sessionMutex = Mutex()
    private var sessionGeneration = 0L

    private val attemptsFlow = MutableSharedFlow<LoadState<SportAttempts>>(replay = 1)
    private val scoreFlow = MutableSharedFlow<LoadState<SportScore>>(replay = 1)
    private val debtFlow = MutableSharedFlow<LoadState<SportDebt>>(replay = 1)
    private val healthGroupFlow = MutableSharedFlow<LoadState<SportHealthGroup>>(replay = 1)

    /** The kept debt answer: null until read from [debtStore] once per process (never in the demo). */
    private val storedDebt = MutableStateFlow<StoredDebt?>(null)

    private val autoSignLimitsFlow =
        MutableSharedFlow<LoadState<SportAutoSignLimits>>(replay = 1)

    private val queueEntriesFlow =
        MutableSharedFlow<LoadState<List<SportQueueEntry>>>(replay = 1)

    private val queuesFlow =
        MutableSharedFlow<LoadState<List<SportQueue>>>(replay = 1)

    private val forecastFlow = MutableStateFlow<List<SportForecast>>(emptyList())

    private val friendsBookingsFlow =
        MutableSharedFlow<LoadState<List<FriendSportBooking>>>(replay = 1)

    override fun observeSportScore() = scoreFlow
    override fun observeSportAttempts() = attemptsFlow
    override fun observeSportDebt() = debtFlow
    override fun observeSportHealthGroup() = healthGroupFlow

    override fun observeStoredSportDebt(): Flow<SportDebt?> = flow {
        loadStoredDebt()
        emitAll(storedDebt.filterNotNull().map { it.debt })
    }.distinctUntilChanged()

    override fun observeSportAutoSignLimits() = autoSignLimitsFlow
    override fun observeSportQueueEntries() = queueEntriesFlow
    override fun observeSportQueues() = queuesFlow
    override fun observeSportForecast(): Flow<List<SportForecast>> = forecastFlow
    override fun observeFriendsBookings() = friendsBookingsFlow

    override suspend fun refreshSportScore() {
        val generation = currentGeneration()
        val state = when (val result = scoreRepository.getSportScore()) {
            is AppResult.Success -> LoadState.Content(result.value)
            is AppResult.Failure -> LoadState.Error(result.error)
        }
        emitInSession(generation, scoreFlow, state)
    }

    override suspend fun refreshSportAttempts() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitInSession(generation, attemptsFlow, LoadState.Content(DemoSport.attempts()))
            return
        }
        try {
            val result = withContext(dispatchers.io) { myItmo.sport.getSportAttempts().toModel() }
            emitInSession(generation, attemptsFlow, LoadState.Content(result))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, attemptsFlow, LoadState.Error(error.toSportAppError()))
        }
    }

    override suspend fun refreshSportDebt() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            keepDebt(generation, DemoSport.debt(), persist = false)
            return
        }
        try {
            val result = withContext(dispatchers.io) { myItmo.sport.getSportDebt().toModel() }
            keepDebt(generation, result, persist = true)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, debtFlow, LoadState.Error(error.toSportAppError()))
        }
    }

    /** [debt] on screen and, unless the session changed meanwhile, kept for Сегодня; [persist] writes it to the file. */
    private suspend fun keepDebt(generation: Long, debt: SportDebt, persist: Boolean) = sessionMutex.withLock {
        if (generation != sessionGeneration) return@withLock
        debtFlow.emit(LoadState.Content(debt))
        if (persist) {
            try {
                withContext(dispatchers.io) { debtStore.write(debt) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // The file is a convenience for Сегодня: the answer in memory still counts.
            }
        }
        storedDebt.value = StoredDebt(debt)
    }

    /** The kept answer once per process, under the session lock so a sign-out cannot interleave; none in the demo. */
    private suspend fun loadStoredDebt() {
        if (storedDebt.value != null) return
        sessionMutex.withLock {
            if (storedDebt.value != null) return@withLock
            val read = if (demo.isActive()) null else withContext(dispatchers.io) { debtStore.read() }
            storedDebt.value = StoredDebt(read)
        }
    }

    override suspend fun refreshSportHealthGroup() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitInSession(generation, healthGroupFlow, LoadState.Content(DemoSport.healthGroup()))
            return
        }
        try {
            val result = withContext(dispatchers.io) { myItmo.sport.getSportHealthLevel().toModel() }
            emitInSession(generation, healthGroupFlow, LoadState.Content(result))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, healthGroupFlow, LoadState.Error(error.toSportAppError()))
        }
    }

    override suspend fun refreshSportAutoSignLimits() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitInSession(generation, autoSignLimitsFlow, LoadState.Content(DemoSport.autoSignLimits(time)))
            return
        }
        if (!backend.mayCallBackend()) {
            emitInSession(generation, autoSignLimitsFlow, LoadState.Disabled)
            return
        }

        try {
            val result = withContext(dispatchers.io) { sportApi.sportAutoSignLimits().toModel() }
            emitInSession(generation, autoSignLimitsFlow, LoadState.Content(result))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, autoSignLimitsFlow, LoadState.Error(error.toSportAppError()))
        }
    }

    override suspend fun refreshSportQueueEntries() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitQueueState(generation, LoadState.Content(DemoSport.queueEntries(time)))
            return
        }
        if (!backend.mayCallBackend()) {
            emitQueueState(generation, LoadState.Disabled)
            return
        }

        try {
            val result = withContext(dispatchers.io) {
                supervisorScope {
                    val freeSign = async { sportApi.mySportFreeSignEntries() }
                    val autoSign = async { sportApi.mySportAutoSignEntries() }
                    freeSign.await().map { it.toModel() } + autoSign.await().map { it.toModel() }
                }
            }

            emitQueueState(generation, LoadState.Content(result))

        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitQueueState(generation, LoadState.Error(error.toSportAppError()))
        }
    }

    private suspend fun emitQueueState(generation: Long, state: LoadState<List<SportQueueEntry>>) =
        emitInSession(generation, queueEntriesFlow, state)

    private suspend fun currentGeneration(): Long = sessionMutex.withLock { sessionGeneration }

    private suspend fun <T> emitInSession(generation: Long, flow: MutableSharedFlow<T>, value: T) =
        sessionMutex.withLock {
            if (generation == sessionGeneration) flow.emit(value)
        }

    /**
     * Forgets the previous session's points, attempts, debt, health group, auto-sign limits, queues and friends'
     * bookings, failures included, and removes the kept debt: `Loading` makes the next entry of the sport tab load the
     * My ITMO data again, and the Backend-derived data is `Disabled` until the next session refreshes it, instead of
     * showing another account's data or its expired session.
     */
    override suspend fun clearSessionData() = sessionMutex.withLock {
        sessionGeneration++
        queueEntriesFlow.emit(LoadState.Disabled)
        autoSignLimitsFlow.emit(LoadState.Disabled)
        queuesFlow.emit(LoadState.Disabled)
        forecastFlow.value = emptyList()
        friendsBookingsFlow.emit(LoadState.Disabled)
        attemptsFlow.emit(LoadState.Loading)
        scoreFlow.emit(LoadState.Loading)
        debtFlow.emit(LoadState.Loading)
        healthGroupFlow.emit(LoadState.Loading)
        try {
            withContext(dispatchers.io) { debtStore.write(null) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // Nothing else to do: the answer in memory is gone below, and the next answer replaces the file.
        }
        storedDebt.value = StoredDebt(null)
    }

    /** The kept debt answer; [debt] null when there is none yet. */
    private class StoredDebt(val debt: SportDebt?)

    override suspend fun refreshSportQueues() {
        coroutineScope {
            launch { refreshSportForecast() }
            refreshQueueSizes()
        }
    }

    /**
     * A failure keeps the last forecast. A Backend without the sport queues does not know the route (404): nothing is
     * predicted there.
     */
    private suspend fun refreshSportForecast() {
        val generation = currentGeneration()
        val forecast = when {
            demo.isActive() -> DemoSport.forecast(time)
            !backend.mayCallBackend() -> emptyList()
            else -> try {
                withContext(dispatchers.io) { sportApi.sportForecast().map { it.toModel() } }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (error.toSportAppError() == AppError.NotFound) emptyList() else return
            }
        }
        sessionMutex.withLock {
            if (generation == sessionGeneration) forecastFlow.value = forecast
        }
    }

    private suspend fun refreshQueueSizes() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitInSession(generation, queuesFlow, LoadState.Content(DemoSport.queues(time)))
            return
        }
        if (!backend.mayCallBackend()) {
            emitInSession(generation, queuesFlow, LoadState.Disabled)
            return
        }

        try {
            val result = withContext(dispatchers.io) {
                supervisorScope {
                    val freeSign = async { sportApi.currentSportFreeSignQueues() }
                    val autoSign = async { sportApi.currentSportAutoSignQueues() }
                    freeSign.await().map { it.toModel() } + autoSign.await().map { it.toModel() }
                }
            }

            emitInSession(generation, queuesFlow, LoadState.Content(result))

        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, queuesFlow, LoadState.Error(error.toSportAppError()))
        }
    }

    override suspend fun refreshFriendsBookings() {
        val generation = currentGeneration()
        if (demo.isActive()) {
            emitInSession(generation, friendsBookingsFlow, LoadState.Content(DemoSport.friendsBookings(time)))
            return
        }
        if (!backend.mayCallBackend()) {
            emitInSession(generation, friendsBookingsFlow, LoadState.Disabled)
            return
        }

        try {
            val bookings = withContext(dispatchers.io) { sportApi.friendsSportBookings().bookings }

            fun map(): List<FriendSportBooking> {
                val friends = friendRepository.currentFriends.orEmpty()
                return bookings.mapNotNull { booking ->
                    val friend = friends.find { it.isu == booking.isu }
                    friend?.let {
                        FriendSportBooking(
                            friend = it,
                            lessonId = booking.lessonId,
                            entry = booking.entry?.toModel()
                        )
                    }
                }
            }

            var mapped = map()

            if (mapped.size != bookings.size) {
                friendRepository.refreshFriendList()
                mapped = map()
            }

            emitInSession(generation, friendsBookingsFlow, LoadState.Content(mapped))

        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            emitInSession(generation, friendsBookingsFlow, LoadState.Error(error.toSportAppError()))
        }
    }
}
