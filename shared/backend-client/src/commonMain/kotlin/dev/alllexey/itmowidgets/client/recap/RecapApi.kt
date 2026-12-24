package dev.alllexey.itmowidgets.client.recap

import dev.alllexey.itmowidgets.client.error.BackendException
import kotlin.coroutines.cancellation.CancellationException

/** The year recap (Backend's `recap.md`). Temporary: it leaves both sides after the season. */
interface RecapApi {

    /**
     * `GET /api/recap/2026`: whether the recap is shown to the caller, and then what ITMO.Widgets knows of their year.
     * A Backend that has no recap any more answers 404.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun recap2026(): Recap
}
