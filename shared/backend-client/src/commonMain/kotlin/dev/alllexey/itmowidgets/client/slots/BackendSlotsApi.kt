package dev.alllexey.itmowidgets.client.slots

import dev.alllexey.itmowidgets.client.json.BackendJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Optional production entry selector, independent of BackendClient and never started automatically.
 * Its holder must gate [refresh] on demo mode and Backend opt-in and supply a dedicated anonymous
 * engine without native redirects, credentials or cookies. The engine belongs to the caller.
 */
class BackendSlotsApi internal constructor(engine: HttpClientEngine, private val timeout: Duration) : AutoCloseable {
    constructor(engine: HttpClientEngine) : this(engine, 2.seconds)

    private val probes = HttpClient(engine) {
        expectSuccess = false
        followRedirects = false
    }
    private val selection = MutableStateFlow(SlotSelection())
    private val refreshing = Mutex()

    /** The main origin until a complete round justifies a switch. Reading it never starts I/O. */
    val currentOrigin: String get() = selection.value.current.origin

    /**
     * Probe the six entries in parallel. An overlapping call returns the last published choice
     * instead of starting another round. Caller cancellation discards incomplete observations.
     */
    suspend fun refresh(): String {
        if (!refreshing.tryLock()) return currentOrigin
        try {
            val active = coroutineScope {
                BackendSlot.entries.map { slot ->
                    async { probe(slot)?.let { slot to it } }
                }.awaitAll().filterNotNull().toMap()
            }
            currentCoroutineContext().ensureActive()
            selection.value = selection.value.after(active)
            return currentOrigin
        } finally {
            refreshing.unlock()
        }
    }

    override fun close() = probes.close()

    private suspend fun probe(slot: BackendSlot): Duration? = withTimeoutOrNull(timeout) {
        val start = TimeSource.Monotonic.markNow()
        try {
            probes.prepareGet(slot.origin + "/api/health") {
                header(HttpHeaders.CacheControl, "no-cache, no-store")
            }.execute { response ->
                if (response.status != HttpStatusCode.OK ||
                    response.contentType()?.withoutParameters() != ContentType.Application.Json
                ) return@execute null
                val bytes = response.bodyAsChannel().readBuffer(MAX_BODY + 1L).readByteArray()
                if (bytes.size > MAX_BODY) return@execute null
                val health = BackendJson.decodeFromString<Health>(bytes.decodeToString(throwOnInvalidSequence = true))
                start.elapsedNow().takeIf { health.status == "active" && health.node.isNotBlank() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // DNS, transport or malformed health answer: skip this entry only.
            null
        }
    }

    // GET /api/health is outside Backend's envelope. The node behind an entry may be any leader.
    @Serializable
    private data class Health(val status: String, val node: String)

    companion object {
        /** The only configured origin eligible for this fixed set of entries. */
        val mainOrigin: String get() = BackendSlot.MAIN.origin

        private const val MAX_BODY = 1024
    }
}
