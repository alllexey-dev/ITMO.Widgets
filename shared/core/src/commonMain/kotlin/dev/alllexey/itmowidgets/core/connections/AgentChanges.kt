package dev.alllexey.itmowidgets.core.connections

import kotlinx.coroutines.flow.Flow

/** The local devices list gained or lost an agent. This is a wake-up, not proof of access. */
fun interface AgentChanges {
    fun changes(): Flow<Unit>
}
