package dev.alllexey.itmowidgets.feature.sport.domain.model

/**
 * My ITMO's one counter of sign-up attempts: [free] of [total] are left, [used] are spent; [canSignIn] is whether My
 * ITMO lets the student sign up now. The server states no period and no weekly split.
 */
data class SportAttempts(
    val total: Int,
    val used: Int,
    val free: Int,
    val canSignIn: Boolean
)

/**
 * My ITMO's physical-education debt: while [hasDebt], [neededScore] points are needed to work it off and
 * [specialAttempts] special sign-up attempts are left for it; either is null when the server leaves it out.
 */
data class SportDebt(
    val hasDebt: Boolean,
    val neededScore: Double? = null,
    val specialAttempts: Int? = null,
)

/** The medical (health) group for physical education, [name] as the server words it (`Основная группа здоровья`). */
data class SportHealthGroup(val name: String)
