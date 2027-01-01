package dev.alllexey.itmowidgets.feature.sport.domain.repository

import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.feature.sport.domain.model.FriendSportBooking
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAttempts
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportAutoSignLimits
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportForecast
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportHealthGroup
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportQueue
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportQueueEntry
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportScore
import kotlinx.coroutines.flow.Flow

interface SportDataRepository {

    /** [LoadState.Loading] until the first answer and again after the session is cleared. */
    fun observeSportScore(): Flow<LoadState<SportScore>>

    suspend fun refreshSportScore()

    /** [LoadState.Loading] until the first answer and again after the session is cleared. */
    fun observeSportAttempts(): Flow<LoadState<SportAttempts>>

    suspend fun refreshSportAttempts()

    /** [LoadState.Loading] until the first answer and again after the session is cleared. */
    fun observeSportDebt(): Flow<LoadState<SportDebt>>

    /** Asks My ITMO for the debt; a successful answer is also kept on the device ([observeStoredSportDebt]). */
    suspend fun refreshSportDebt()

    /**
     * The last debt answer kept on the device, null before the first one and after sign-out; reading it sends
     * nothing, so Сегодня shows it offline. The demo keeps its answer in memory only.
     */
    fun observeStoredSportDebt(): Flow<SportDebt?>

    /** [LoadState.Loading] until the first answer and again after the session is cleared. */
    fun observeSportHealthGroup(): Flow<LoadState<SportHealthGroup>>

    suspend fun refreshSportHealthGroup()

    fun observeSportAutoSignLimits(): Flow<LoadState<SportAutoSignLimits>>

    suspend fun refreshSportAutoSignLimits()

    fun observeSportQueueEntries(): Flow<LoadState<List<SportQueueEntry>>>

    suspend fun refreshSportQueueEntries()

    fun observeSportQueues(): Flow<LoadState<List<SportQueue>>>

    /** Refreshes the queues and the forecast ([observeSportForecast]), each on its own. */
    suspend fun refreshSportQueues()

    /** The lessons expected after the published ones; empty before the first answer and whenever Backend has none. */
    fun observeSportForecast(): Flow<List<SportForecast>>

    fun observeFriendsBookings(): Flow<LoadState<List<FriendSportBooking>>>

    suspend fun refreshFriendsBookings()
}
