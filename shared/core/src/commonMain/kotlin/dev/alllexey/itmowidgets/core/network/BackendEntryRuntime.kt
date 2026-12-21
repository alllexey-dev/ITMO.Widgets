package dev.alllexey.itmowidgets.core.network

import dev.alllexey.itmowidgets.client.slots.BackendSlotsApi
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.platform.AppForeground
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionState
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex

/** A new, caller-owned engine for anonymous probes, never one of the authenticated clients' engines. */
internal expect fun backendProbeEngine(): HttpClientEngine

/**
 * Optional, not installed in either app. The choice is a hint for subsequent calls, not permission
 * to send one. This owner knows no user request, tokens or headers and cannot retry a write.
 */
internal class BackendEntryRuntime(
    private val baseUrl: String,
    private val sessions: StateFlow<SessionState>,
    private val demo: DemoMode,
    private val gate: BackendGate,
    private val enabled: Boolean = false,
    private val newEngine: () -> HttpClientEngine = ::backendProbeEngine,
) {
    private val running = Mutex()
    private val selected = MutableStateFlow(baseUrl)

    val currentOrigin: String get() = selected.value

    /** The caller owns the coroutine. A second start cannot create another observer or engine. */
    suspend fun run(foreground: AppForeground) {
        if (!enabled || baseUrl != BackendSlotsApi.mainOrigin || !running.tryLock()) return
        try {
            sessions.collectLatest { session ->
                if (session !is SessionState.SignedIn || session.demo) return@collectLatest
                // Demo also shows as connected, so observe it independently of the connection flag.
                combine(demo.observeActive(), gate.observeConnected()) { simulated, connected ->
                    !simulated && connected
                }.distinctUntilChanged().collectLatest { permitted ->
                    if (permitted) observe(session, foreground)
                }
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun observe(session: SessionState.SignedIn, foreground: AppForeground) {
        foreground.awaitActive()
        if (!allowed(session)) return
        newEngine().use { engine ->
            BackendSlotsApi(engine).use { slots ->
                try {
                    // The initial check above covers the first round. Check every later wake and
                    // every publication: the opt-in can change before its flow delivers the update.
                    foreground.returns()
                        .takeWhile { allowed(session) }
                        .onStart { emit(Unit) }
                        .map { slots.refresh() }
                        .takeWhile { allowed(session) }
                        .collect { selected.value = it }
                } finally {
                    selected.value = baseUrl
                }
            }
        }
    }

    private suspend fun allowed(session: SessionState.SignedIn): Boolean {
        if (demo.isActive() || !gate.mayCallBackend()) return false
        currentCoroutineContext().ensureActive()
        return sessions.value === session
    }
}
