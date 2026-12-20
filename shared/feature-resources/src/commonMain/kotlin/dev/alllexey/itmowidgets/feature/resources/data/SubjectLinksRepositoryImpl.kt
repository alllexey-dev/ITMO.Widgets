package dev.alllexey.itmowidgets.feature.resources.data

import dev.alllexey.itmowidgets.client.common.ModerationReportRequest
import dev.alllexey.itmowidgets.client.common.ResourceVoteRequest
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.links.LinkMatchRequest
import dev.alllexey.itmowidgets.client.links.LinksMatchApi
import dev.alllexey.itmowidgets.client.links.PinSubjectLinkRequest
import dev.alllexey.itmowidgets.client.links.SaveSubjectLinkRequest
import dev.alllexey.itmowidgets.client.links.SubjectLinksApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.feature.resources.data.demo.DemoSubjectLinks
import dev.alllexey.itmowidgets.feature.resources.domain.AudienceMatch
import dev.alllexey.itmowidgets.feature.resources.domain.LinkFit
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatchIssue
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import dev.alllexey.itmowidgets.core.resources.LinkAudience
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.resources.ResourceReportReason
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.resources.SubjectLink
import dev.alllexey.itmowidgets.core.resources.SubjectLinksRepository
import dev.alllexey.itmowidgets.core.resources.SubjectLinksSnapshot
import dev.alllexey.itmowidgets.core.resources.SubjectLinksState
import dev.alllexey.itmowidgets.core.resources.UserRestriction
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.url.StrictUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Clock
import kotlin.uuid.Uuid
import dev.alllexey.itmowidgets.client.links.SubjectLink as WireLink

/**
 * With the opt-in every action goes to the server at once and its answer updates the cached snapshot;
 * without it links are device-only PRIVATE links in the same file until a refresh with the opt-in uploads them.
 */
@OptIn(ExperimentalAtomicApi::class)
class SubjectLinksRepositoryImpl(
    private val storage: SubjectLinksFileStore,
    private val api: SubjectLinksApi,
    private val backend: BackendGate,
    private val clock: Clock,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : SubjectLinksRepository, SessionDataCleaner {
    private val state = MutableStateFlow<StoredLinks?>(null)
    private val loadError = MutableStateFlow<AppError?>(null)
    private val scopeErrors = MutableStateFlow<Map<String, AppError>>(emptyMap())
    private val refreshing = MutableStateFlow<Set<String>>(emptySet())
    private val restrictions = MutableStateFlow<List<UserRestriction>>(emptyList())
    private val stateLock = Mutex()
    private val networkLock = Mutex()
    private val clearLock = Mutex()
    private val epoch = AtomicLong(0)

    /** Guarded by [stateLock], so that a sign-out sees every call that passed its session check. */
    private val activeRequests = mutableSetOf<Job>()
    @Volatile private var clearing = false
    @Volatile private var enabled: Boolean? = null
    @Volatile private var demoActive = false

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observe(scope: ResourceScope): Flow<SubjectLinksState> = demo.observeActive().flatMapLatest { active ->
        demoActive = active
        if (active) flowOf(SubjectLinksState.Content(demoSnapshot(scope))) else observeStored(scope)
    }

    private fun demoSnapshot(scope: ResourceScope) =
        DemoSubjectLinks.snapshot(scope, clock.now())

    /** Shares sign-out cancellation with saves but never queues a save behind a preview. */
    internal fun matcher(endpoint: LinksMatchApi?) = LinkMatcher { scope, sheet ->
        if (demo.isActive()) return@LinkMatcher DemoSubjectLinks.match(sheet)
        if (endpoint == null) return@LinkMatcher emptyList()
        val url = "https://docs.google.com/spreadsheets/d/${sheet.sheetId}"
        try {
            request(epoch.load()) {
                endpoint.matchSubjectLink(LinkMatchRequest(scope.subjectId, scope.periodKey, url))
            }.forPicker(sheet)
        } catch (failure: Failure) {
            val issue = when (val error = failure.error) {
                AppError.Network -> LinkMatchIssue.UNAVAILABLE
                is AppError.Unknown -> if ((error.cause as? BackendException.Http)?.status == 429) {
                    LinkMatchIssue.RATE_LIMITED
                } else LinkMatchIssue.UNAVAILABLE
                // No session, services off or an older Backend: leave the ordinary editor in place.
                else -> return@LinkMatcher emptyList()
            }
            listOf(AudienceMatch(null, null, null, null, LinkFit.UNKNOWN, issue = issue))
        }
    }

    private fun observeStored(scope: ResourceScope): Flow<SubjectLinksState> = combine(
        state, backend.observeConnected().onEach { enabled = it }, loadError, scopeErrors, refreshing,
    ) { data, on, failure, errors, active ->
        val error = errors[scope.key]
        val snapshot = data?.let { snapshot(it, scope, on, failed = error != null) }
        if (snapshot != null) SubjectLinksState.Content(snapshot, scope.key in active)
        else (failure ?: error)?.let(SubjectLinksState::Error) ?: SubjectLinksState.Loading
    }.distinctUntilChanged().onStart { attempt { load(epoch.load()) } }

    override fun peek(scope: ResourceScope): SubjectLinksSnapshot? {
        if (demoActive) return demoSnapshot(scope)
        val data = state.value ?: return null
        val on = enabled ?: return null
        return snapshot(data, scope, on, failed = scope.key in scopeErrors.value)
    }

    override suspend fun refresh(scope: ResourceScope): AppResult<Unit> = if (demo.isActive()) AppResult.Success(Unit) else attempt {
        val generation = epoch.load()
        load(generation)
        if (!isEnabled()) return@attempt
        refreshing.update { it + scope.key }
        try {
            networkLock.withLock {
                upload(generation)
                fetch(generation, scope)
            }
            scopeErrors.update { it - scope.key }
        } catch (failure: Exception) {
            val error = failure.appError()
            if (failure !is CancellationException && error != AppError.Unauthorized) scopeErrors.update { it + (scope.key to error) }
            throw failure
        } finally {
            refreshing.update { it - scope.key }
        }
    }

    override suspend fun save(
        scope: ResourceScope,
        id: String,
        category: LinkCategory,
        url: String,
        title: String?,
        visibility: LinkVisibility,
        flowId: Long?,
        flowOptions: List<LinkAudience>,
    ): AppResult<SubjectLink> = if (demo.isActive()) AppResult.Failure(AppError.DemoUnavailable) else attempt {
        val generation = epoch.load()
        load(generation)
        val request = saveRequest(scope, id, category, url, title, visibility, flowId)
        val options = flowOptions(visibility, flowId, flowOptions)
        if (!isEnabled()) {
            val onServer = current().scopes.values.any { cached -> cached.response.mine.any { it.id == id } }
            if (visibility != LinkVisibility.PRIVATE || onServer) throw Failure(AppError.CustomServicesDisabled)
            val link = LocalLink(id, request, clock.now())
            mutate(generation) { it.copy(local = it.local + (id to link)) }
            return@attempt link.toModel()
        }
        networkLock.withLock {
            val answer = restricted(generation) { request(generation) { api.saveSubjectLink(id.toWireId(), request.toWire(options)) } }.toStored()
            mutate(generation) { it.copy(local = it.local - id).withMine(scope, answer) }
            if (current().scopes[scope.key] == null) {
                try { fetch(generation, scope) } catch (_: Failure) { /* The saved link comes with the next refresh. */ }
            }
            answer.toModel()
        }
    }

    override suspend fun delete(scope: ResourceScope, id: String): AppResult<Unit> = if (demo.isActive()) DEMO_REFUSAL else attempt {
        val generation = epoch.load()
        load(generation)
        if (id in current().local) {
            mutate(generation) { data -> data.copy(local = data.local - id, localPins = data.localPins.filterValues { it.linkId != id }) }
            return@attempt
        }
        networkLock.withLock {
            request(generation) { api.deleteSubjectLink(id.toWireId()) }
            mutate(generation) { it.withoutMine(scope, id) }
        }
    }

    override suspend fun pin(scope: ResourceScope, id: String?): AppResult<Unit> = if (demo.isActive()) DEMO_REFUSAL else attempt {
        val generation = epoch.load()
        load(generation)
        if (!isEnabled()) {
            if (id == null) {
                mutate(generation) { it.copy(localPins = it.localPins - scope.key) }
                return@attempt
            }
            if (current().local[id]?.scope?.key != scope.key) throw Failure(AppError.CustomServicesDisabled)
            mutate(generation) { it.copy(localPins = it.localPins + (scope.key to LocalPin(scope, id))) }
            return@attempt
        }
        networkLock.withLock {
            val answer = request(generation) {
                api.pinSubjectLink(scope.subjectId, PinSubjectLinkRequest(scope.periodKey, id?.toWireId()))
            }.toStored()
            mutate(generation) { it.copy(localPins = it.localPins - scope.key).withResponse(scope, answer) }
        }
    }

    override suspend fun vote(scope: ResourceScope, id: String, value: Int): AppResult<Unit> {
        require(value in -1..1)
        if (demo.isActive()) return DEMO_REFUSAL
        return linkAction(scope) { api.voteSubjectLink(id.toWireId(), ResourceVoteRequest(value)) }
    }

    override suspend fun report(scope: ResourceScope, id: String, reason: ResourceReportReason, comment: String?): AppResult<Unit> =
        if (demo.isActive()) DEMO_REFUSAL else linkAction(scope) {
            api.reportSubjectLink(id.toWireId(), ModerationReportRequest(reason.toWire(), comment?.trim()?.takeIf { it.isNotEmpty() }))
        }

    override fun observeRestrictions(): Flow<List<UserRestriction>> = combine(restrictions, backend.observeConnected(), flow {
        while (true) { emit(clock.now()); delay(RESTRICTION_TICK_MILLIS) }
    }) { rows, on, now -> if (!on) emptyList() else rows.filter { it.expiresAt.let { at -> at == null || at > now } } }
        .distinctUntilChanged()

    override suspend fun refreshRestrictions(): AppResult<Unit> = if (demo.isActive()) AppResult.Success(Unit) else attempt {
        val generation = epoch.load()
        if (!isEnabled()) {
            restrictions.value = emptyList()
            return@attempt
        }
        networkLock.withLock { fetchRestrictions(generation) }
    }

    override suspend fun clearSessionData() {
        clearLock.withLock {
            val calls = stateLock.withLock {
                clearing = true
                epoch.incrementAndFetch()
                activeRequests.toList()
            }
            try {
                // SessionRepository replaces tokens only after cleaners finish. Cancel and join so that an old call
                // cannot start with the next account's token, not merely so that its answer is dropped.
                calls.forEach { it.cancel() }
                calls.joinAll()
                stateLock.withLock {
                    withContext(dispatchers.io) { storage.clear() }
                    state.value = StoredLinks()
                    loadError.value = null
                    scopeErrors.value = emptyMap()
                    refreshing.value = emptySet()
                    restrictions.value = emptyList()
                }
            } finally {
                clearing = false
            }
        }
    }

    /** Device-only links become PRIVATE server links; one the server refuses stays local and is retried next time. */
    private suspend fun upload(generation: Long) {
        for (link in current().local.values.toList()) {
            val answer = try {
                request(generation) { api.saveSubjectLink(link.id.toWireId(), link.request.toWire()) }.toStored()
            } catch (failure: Failure) {
                if (failure.error.refusesItem) continue else throw failure
            }
            mutate(generation) { data ->
                // An offline edit made while the upload was in flight is newer than the answer; it is sent next time.
                val next = if (data.local[link.id] == link) data.copy(local = data.local - link.id) else data
                next.withMine(link.scope, answer)
            }
        }
        for (pin in current().localPins.values.toList()) {
            if (pin.linkId in current().local) continue
            val answer = try {
                request(generation) {
                    api.pinSubjectLink(pin.scope.subjectId, PinSubjectLinkRequest(pin.scope.periodKey, pin.linkId.toWireId()))
                }.toStored()
            } catch (failure: Failure) {
                if (failure.error.refusesItem) null else throw failure
            }
            mutate(generation) { data ->
                val next = if (data.localPins[pin.scope.key] == pin) data.copy(localPins = data.localPins - pin.scope.key) else data
                answer?.let { next.withResponse(pin.scope, it) } ?: next
            }
        }
    }

    private suspend fun fetch(generation: Long, scope: ResourceScope) {
        val answer = request(generation) { api.subjectLinks(scope.subjectId, scope.periodKey) }.toStored()
        mutate(generation) { it.withResponse(scope, answer) }
    }

    private suspend fun linkAction(scope: ResourceScope, block: suspend () -> WireLink): AppResult<Unit> = attempt {
        val generation = epoch.load()
        load(generation)
        networkLock.withLock {
            val answer = restricted(generation) { request(generation, block) }.toStored()
            mutate(generation) { it.withLink(scope, answer) }
        }
    }

    /** A moderation restriction refreshes the capabilities; the original error is what the caller sees. */
    private suspend fun <T> restricted(generation: Long, block: suspend () -> T): T = try {
        block()
    } catch (failure: Failure) {
        if (failure.error == AppError.Restricted) {
            try { fetchRestrictions(generation) } catch (_: Failure) { /* Keep the action error. */ }
        }
        throw failure
    }

    private suspend fun fetchRestrictions(generation: Long) {
        val rows = request(generation) { api.myRestrictions() }.map { it.toModel() }
        stateLock.withLock {
            checkSession(generation)
            restrictions.value = rows
        }
    }

    /**
     * Core 2.0 fails only with `BackendException`, mapped by `toAppError()`: 401 Unauthorized, 403 `restricted`
     * Restricted, other 403 Forbidden, 404 NotFound, no answer Network, anything else (409 included) Unknown.
     */
    private suspend fun <T> request(generation: Long, block: suspend () -> T): T {
        requireEnabled(generation)
        try {
            val answer = coroutineScope {
                val call = async(dispatchers.io, start = CoroutineStart.LAZY) { checkSession(generation); block() }
                stateLock.withLock { checkSession(generation); activeRequests.add(call) }
                try {
                    call.await()
                } finally {
                    withContext(NonCancellable) { stateLock.withLock { activeRequests.remove(call) } }
                }
            }
            requireEnabled(generation)
            return answer
        } catch (cancel: CancellationException) {
            checkSession(generation)
            throw cancel
        } catch (failure: Failure) {
            throw failure
        } catch (failure: Exception) {
            checkSession(generation)
            throw Failure(failure.toAppError())
        }
    }

    private suspend fun isEnabled(): Boolean = backend.mayCallBackend().also { enabled = it }

    private suspend fun requireEnabled(generation: Long) {
        checkSession(generation)
        if (!isEnabled()) throw Failure(AppError.CustomServicesDisabled)
    }

    private fun checkSession(generation: Long) {
        if (clearing || generation != epoch.load()) throw Failure(AppError.Unauthorized)
    }

    private suspend fun load(generation: Long) = stateLock.withLock {
        checkSession(generation)
        if (state.value != null) return@withLock
        val saved = try {
            withContext(dispatchers.io) { storage.read() }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            loadError.value = AppError.Unknown(failure)
            throw Failure(AppError.Unknown(failure))
        }
        checkSession(generation)
        loadError.value = null
        state.value = saved
    }

    private suspend fun mutate(generation: Long, transform: (StoredLinks) -> StoredLinks) = stateLock.withLock {
        checkSession(generation)
        val next = transform(current())
        withContext(dispatchers.io) { storage.write(next) }
        state.value = next
    }

    private fun current(): StoredLinks = checkNotNull(state.value)

    private suspend fun <T> attempt(block: suspend () -> T): AppResult<T> = appResultOf({ it.appError() }) { block() }

    private fun snapshot(data: StoredLinks, scope: ResourceScope, on: Boolean, failed: Boolean): SubjectLinksSnapshot? {
        val local = data.local.values.filter { it.scope.key == scope.key }.sortedByDescending { it.updatedAt }.map { it.toModel() }
        val localPin = data.localPins[scope.key]?.linkId
        if (!on) return SubjectLinksSnapshot(local, emptyList(), emptyList(), localPin, emptyList(), premoderation = true, servicesEnabled = false)
        // Device-only links stay reachable when the first load of a scope fails.
        val cached = data.scopes[scope.key]?.response ?: return if (failed && local.isNotEmpty()) {
            SubjectLinksSnapshot(local, emptyList(), emptyList(), localPin, emptyList(), premoderation = true, servicesEnabled = true)
        } else null
        val mine = cached.mine.map { it.toModel() }
        val ids = mine.map { it.id }.toSet()
        return SubjectLinksSnapshot(mine + local.filter { it.id !in ids }, cached.shared.map { it.toModel() },
            cached.previous.map { it.toModel() }, cached.pinnedId, cached.audiences.map { it.toModel() },
            cached.premoderation, servicesEnabled = true)
    }

    private fun saveRequest(
        scope: ResourceScope,
        id: String,
        category: LinkCategory,
        url: String,
        title: String?,
        visibility: LinkVisibility,
        flowId: Long?,
    ): StoredLinkRequest {
        Uuid.parse(id)
        val cleanUrl = url.trim()
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val uri = requireNotNull(StrictUri.parse(cleanUrl))
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null)
        require(cleanUrl.length <= MAX_URL_LENGTH && (cleanTitle?.length ?: 0) <= MAX_TITLE_LENGTH)
        require(scope.subjectId > 0 && scope.subjectName.isNotBlank() && scope.periodKey.matches(PERIOD_KEY))
        require((visibility == LinkVisibility.FLOW) == (flowId != null))
        return StoredLinkRequest(scope.subjectId, scope.subjectName.trim(), scope.periodKey, category, cleanUrl, cleanTitle,
            visibility, flowId)
    }

    /**
     * The flows offered with a FLOW or ALL save, unique and at most [SaveSubjectLinkRequest.MAX_FLOW_OPTIONS] in the
     * editor's order; a FLOW link's own flow always stays. None with PRIVATE or an empty list.
     */
    private fun flowOptions(visibility: LinkVisibility, flowId: Long?, offered: List<LinkAudience>): List<LinkAudience>? {
        if (visibility == LinkVisibility.PRIVATE) return null
        val unique = offered.distinctBy { it.flowId }
        val chosen = unique.filter { it.flowId == flowId }
        // Backend checks a FLOW link's flow against the list, so a list without it would refuse the save.
        if (flowId != null && chosen.isEmpty()) return null
        val kept = (chosen + unique.filter { it.flowId != flowId }.take(SaveSubjectLinkRequest.MAX_FLOW_OPTIONS - chosen.size))
            .map { it.flowId }.toSet()
        return unique.filter { it.flowId in kept }.ifEmpty { null }
    }

    private fun StoredLinks.withResponse(scope: ResourceScope, response: StoredLinksAnswer) =
        copy(scopes = scopes + (scope.key to CachedLinks(scope, response)))

    private fun StoredLinks.withMine(scope: ResourceScope, link: StoredLink): StoredLinks {
        val cached = scopes[scope.key]?.response ?: return this
        val mine = if (cached.mine.any { it.id == link.id }) cached.mine.replacing(link) else cached.mine + link
        return withResponse(scope, cached.copy(mine = mine))
    }

    private fun StoredLinks.withoutMine(scope: ResourceScope, id: String): StoredLinks {
        val pins = localPins.filterValues { it.linkId != id }
        val cached = scopes[scope.key]?.response ?: return copy(localPins = pins)
        return copy(localPins = pins).withResponse(scope, cached.copy(mine = cached.mine.filterNot { it.id == id },
            pinnedId = cached.pinnedId?.takeUnless { it == id }))
    }

    private fun StoredLinks.withLink(scope: ResourceScope, link: StoredLink): StoredLinks {
        val cached = scopes[scope.key]?.response ?: return this
        return withResponse(scope, cached.copy(mine = cached.mine.replacing(link), shared = cached.shared.replacing(link),
            previous = cached.previous.replacing(link)))
    }

    private fun List<StoredLink>.replacing(link: StoredLink) = map { if (it.id == link.id) link else it }

    /** The server refused this one link; the others are still worth sending. */
    private val AppError.refusesItem: Boolean
        get() = this == AppError.Forbidden || this == AppError.NotFound || this is AppError.Unknown

    private fun String.toWireId() = Uuid.parse(this)

    private fun Exception.appError(): AppError = (this as? Failure)?.error ?: toAppError()

    private class Failure(val error: AppError) : RuntimeException()

    private companion object {
        const val MAX_URL_LENGTH = 2000
        const val MAX_TITLE_LENGTH = 120
        const val RESTRICTION_TICK_MILLIS = 60_000L
        val PERIOD_KEY = Regex("[0-9]{4}-[12]")
        val DEMO_REFUSAL = AppResult.Failure(AppError.DemoUnavailable)
    }
}
