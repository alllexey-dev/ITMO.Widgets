package dev.alllexey.itmowidgets.core.recordbook

import dev.alllexey.itmowidgets.core.result.AppResult

/**
 * Account-wide opt-in for the choice of a Google Sheet and its formula, not the grades.
 * The provider owns the account and generation behind a [Choice]. Reject an obsolete [previous]
 * rather than applying a confirmation to another account. No provider means no switch.
 */
interface SheetSyncSettings {
    interface Choice {
        val enabled: Boolean
    }

    suspend fun read(): AppResult<Choice>

    /** A confirmed change only. Disabling erases the server copy, not the local choices. */
    suspend fun change(previous: Choice, enabled: Boolean): AppResult<Choice>
}
