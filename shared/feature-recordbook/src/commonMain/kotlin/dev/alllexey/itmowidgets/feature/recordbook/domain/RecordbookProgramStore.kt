package dev.alllexey.itmowidgets.feature.recordbook.domain

/**
 * The programme (`RecordbookProgram.id`) the student chose when My ITMO lists several, as after a transfer or in a
 * master's degree after a bachelor's. Null until a choice; forgotten on sign-out.
 */
interface RecordbookProgramStore {
    suspend fun get(): Long?
    suspend fun put(programId: Long)
}
