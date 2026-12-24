package dev.alllexey.itmowidgets.feature.recap.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * The year recap as the screens see it: whether it is offered at all, and what its page opens with. One instance per
 * process.
 */
interface RecapRepository {

    /** Whether the card on Сегодня and the row in Профиль are shown; false until it is known. */
    fun observeOffered(): Flow<Boolean>

    /** Collects what the page needs ahead of time, while the card is on screen; safe to call again, never fails. */
    suspend fun prepare()

    /** The page with the student's year; collects what [prepare] has not. */
    suspend fun page(): AppResult<RecapPage>
}

/**
 * The page at [url] and the year it draws: [data] is a JSON object handed to the loaded page by the app. It never goes
 * into the address, a log or a file outside the app: it is the student's personal data.
 */
class RecapPage(val url: String, val data: String) {
    override fun toString(): String = "RecapPage"
}
