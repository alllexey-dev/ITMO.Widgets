package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.recordbook.data.demo.DemoRecordbook
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.StudyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.OwnIdentity
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RemoteSheets
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetChange
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCheck
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetInspection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetReading
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRowMatch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRows
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScore
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScoreRules
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScoresRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncMode
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTab
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTabGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalPick
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetUpdate
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * The own totals from public Google Sheets, kept on the device only. The state has one lock and the network runs
 * outside it; a cleared session (generation) or a replaced connection drops a reading that was already on its way.
 */
@OptIn(ExperimentalAtomicApi::class)
class SheetScoresRepositoryImpl(
    private val client: PublicSheetClient,
    private val store: SheetScoresFileStore,
    private val currentUser: CurrentUserProvider,
    private val clock: Clock,
    private val time: AcademicTimeProvider,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : SheetScoresRepository, SessionDataCleaner {

    private val lock = Mutex()
    private val generation = AtomicLong(0L)

    // A regular class: StateFlow must retain the new score instances even when a user reconnects
    // with an identical choice and baseline within the same clock tick.
    private class Snapshot(
        val owner: Int?,
        val scores: List<SheetScore>,
        val sync: SheetSyncIndex? = null,
        val ownerKnown: Boolean = true,
    )

    private var ticket: SheetSyncStep? = null
    // One invalidation, not a queue of choices. The atomic file is the only
    // source of edits, including after process death. The first collection
    // reads the account even if no choice has been made on this phone.
    private val syncWake = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        .apply { tryEmit(Unit) }
    internal val syncRequests: Flow<Unit> = syncWake.asSharedFlow()

    private fun Snapshot.edit(scope: ResourceScope, score: SheetScore?, previous: SheetScore? = null): SheetSyncIndex? {
        val index = sync ?: if (ownerKnown && ticket?.owner == owner && owner != null) {
            SheetSyncIndex(generation = null, revision = 0, marks = emptyList())
        } else return null
        return index.edited(scope, owner, score, previous)
    }

    private val state = MutableStateFlow<Snapshot?>(null)

    override fun observe(): Flow<List<SheetScore>> = flow {
        if (demo.isActive()) {
            emit(DemoRecordbook.sheetScores(time.today(), clock.now()))
            return@flow
        }
        val owner = lock.withLock { loaded().owner }
        emitAll(state.filterNotNull().map { if (it.owner == owner) it.scores else emptyList() }.distinctUntilChanged())
    }

    override suspend fun refresh(scope: ResourceScope) {
        val started = generation.load()
        if (demo.isActive()) return
        val snapshot = lock.withLock { loaded() }
        val score = snapshot.scores.firstOrNull { it.scope.key == scope.key } ?: return
        val (reading, _) = read(score)
        store(started, score, reading, notify = false)
    }

    override suspend fun inspect(url: String): SheetInspection {
        val sheet = GoogleSheetUrl.parse(url) ?: return SheetInspection.Failed(SheetStatus.CLOSED)
        val started = generation.load()
        if (demo.isActive()) return SheetInspection.Failed(SheetStatus.NETWORK)
        val user = currentUser.getCurrentUser()
        val listed = when (val fetch = client.tabs(sheet.spreadsheetId)) {
            is SheetFetch.Loaded -> fetch.value
            SheetFetch.Closed, SheetFetch.Missing -> return SheetInspection.Failed(SheetStatus.CLOSED)
            SheetFetch.TooLarge -> return SheetInspection.Failed(SheetStatus.TOO_LARGE)
            is SheetFetch.Failed -> return SheetInspection.Failed(SheetStatus.NETWORK)
        }
        if (!isCurrent(started, user?.isu)) return SheetInspection.Failed(SheetStatus.NETWORK)
        val tabs = listed.ifEmpty { listOf(SheetTab(sheet.gid ?: 0, "")) }
            .sortedBy { it.gid != sheet.gid }
            .take(MAX_TABS)
        val permits = Semaphore(PARALLEL_TABS)
        val fetched = coroutineScope {
            tabs.map { tab -> async { tab to permits.withPermit { client.grid(sheet.spreadsheetId, tab.gid) } } }.awaitAll()
        }
        if (fetched.any { it.second == SheetFetch.Closed }) return SheetInspection.Failed(SheetStatus.CLOSED)
        if (fetched.any { it.second is SheetFetch.Failed }) return SheetInspection.Failed(SheetStatus.NETWORK)
        val grids = fetched.mapNotNull { (tab, fetch) -> (fetch as? SheetFetch.Loaded)?.let { SheetTabGrid(tab, it.value) } }
        if (grids.isEmpty()) return SheetInspection.Failed(SheetStatus.TOO_LARGE)
        if (!isCurrent(started, user?.isu)) return SheetInspection.Failed(SheetStatus.NETWORK)
        val workbook = SheetWorkbook(sheet, grids)
        val identity = OwnIdentity(user?.isu, user?.name, user?.familyName, user?.givenName, user?.middleName)
        return SheetInspection.Ready(workbook, SheetRows.find(workbook, identity))
    }

    override suspend fun connect(
        scope: ResourceScope,
        url: String,
        row: SheetRowMatch,
        total: SheetTotalPick,
        linkId: String?,
    ): AppResult<Unit> {
        val started = generation.load()
        if (demo.isActive()) return AppResult.Failure(AppError.DemoUnavailable)
        return lock.withLock {
            val current = loaded()
            val score = connection(scope, url, row, total, linkId, connectedAt = clock.now())
            val next = current.scores.filterNot { it.scope.key == scope.key } + score
            write(
                started, current, next, sync = current.edit(scope, score), userEdit = true,
                ownerKnown = current.ownerKnown || next.size == 1,
            )
        }
    }

    override suspend fun changeTotal(scope: ResourceScope, row: SheetRowMatch, total: SheetTotalPick, linkId: String?): AppResult<Unit> {
        val started = generation.load()
        if (demo.isActive()) return AppResult.Failure(AppError.DemoUnavailable)
        return lock.withLock {
            val current = loaded()
            val previous = current.scores.firstOrNull { it.scope.key == scope.key }
                ?: return@withLock AppResult.Failure(AppError.NotFound)
            val score = connection(
                previous.scope, previous.url, row, total, linkId ?: previous.linkId, connectedAt = previous.connectedAt,
                editedAt = clock.now(),
            )
            val next = current.scores.map { if (it === previous) score else it }
            write(started, current, next, sync = current.edit(scope, score, previous), userEdit = true)
        }
    }

    override suspend fun disconnect(scope: ResourceScope) {
        val started = generation.load()
        if (demo.isActive()) return
        lock.withLock {
            val current = loaded()
            val previous = current.scores.firstOrNull { it.scope.key == scope.key } ?: return@withLock
            val next = current.scores.filterNot { it.scope.key == scope.key }
            write(
                started, current, next, keepOnFailure = current.sync == null,
                sync = current.edit(scope, null, previous), userEdit = true,
            )
        }
    }

    override suspend fun check(half: StudyHalf): SheetCheck {
        val started = generation.load()
        val empty = SheetCheck(emptyList(), emptyList())
        if (demo.isActive()) return empty
        val snapshot = lock.withLock { loaded() }
        val pending = mutableListOf<Pair<SheetUpdate, AppError?>>()
        for (score in snapshot.scores) {
            if (score.scope.periodKey != half.periodKey) continue
            if (!isCurrent(started, snapshot.owner)) return empty
            val (reading, error) = read(score)
            val update = store(started, score, reading, notify = true) ?: continue
            if (update.change != null || error != null) pending += update to error
        }
        // An earlier subject could have been replaced while a later tab was still downloading.
        if (pending.isEmpty() || !isCurrent(started, snapshot.owner)) return empty
        val latest = state.value?.scores.orEmpty().associateBy { it.scope.key }
        val valid = pending.filter { (update, _) -> latest[update.score.scope.key] === update.score }
        return SheetCheck(
            changes = valid.mapNotNull { (update, _) -> update.change?.let { SheetChange(update.score.scope, it) } },
            errors = valid.mapNotNull { (_, error) -> error },
        )
    }

    override suspend fun untrack() {
        val started = generation.load()
        if (demo.isActive()) return
        lock.withLock {
            val current = loaded()
            write(started, current, current.scores.map { it.copy(tracked = false) }, keepOnFailure = true)
        }
    }

    override suspend fun clearSessionData() {
        generation.incrementAndFetch()
        lock.withLock {
            withContext(dispatchers.io) { store.clear() }
            ticket = null
            state.value = Snapshot(null, emptyList())
        }
    }

    /** Capture the current session before a GET. A newer request or local publication invalidates its reply. */
    internal suspend fun beginSync(expectedOwner: Int? = null): SheetSyncStep? {
        val started = generation.load()
        if (demo.isActive()) return null
        return lock.withLock {
            val owner = currentUser.getCurrentUser()?.isu ?: return@withLock null
            if (expectedOwner != null && owner != expectedOwner) return@withLock null
            if (owner !in 1000..99_999_999 || !isCurrent(started, owner)) return@withLock null
            val current = loaded()
            if (!current.ownerKnown || current.owner != owner || generation.load() != started) return@withLock null
            SheetSyncStep(owner, started).also { ticket = it }
        }
    }

    internal suspend fun accepts(step: SheetSyncStep): Boolean = lock.withLock {
        ticket === step && isCurrent(step.session, step.owner)
    }

    /**
     * Consume one full reply. Return a conditional write only once its exact precondition is on disk.
     * Pass the returned step back with the next snapshot. No HTTP work takes place under the lock.
     */
    internal suspend fun applySync(
        step: SheetSyncStep,
        remote: RemoteSheets?,
        scope: suspend (SheetSyncKey) -> ResourceScope?,
        workbook: suspend (SheetProjection) -> SheetWorkbook?,
        mode: SheetSyncMode = SheetSyncMode.REGULAR,
        retry: SheetSyncKey? = null,
    ): SheetSyncStep? {
        if (remote == null || remote.context.ownerIsu != step.owner || remote.context.session != step.session) return null
        // A write can never start a new generation. Get a fresh snapshot after a generation conflict.
        if (step.write != null && remote.context.active && step.write.edit.context.generation != remote.context.generation) return null
        val before = lock.withLock {
            if (ticket !== step || !isCurrent(step.session, step.owner)) return null
            state.value ?: return null
        }
        val update = withContext(dispatchers.default) {
            reconcileSheets(before.scores, before.sync, remote, mode, scope, workbook, clock.now(), retry)
        } ?: return null
        return lock.withLock {
            if (ticket !== step || state.value !== before || !isCurrent(step.session, step.owner)) return@withLock null
            ticket = null
            if (update.write == null && update.index == before.sync && update.scores == before.scores) return@withLock null
            val saved = write(step.session, before, update.scores, keepOnFailure = update.index == null, sync = update.index)
            if (saved !is AppResult.Success) return@withLock null
            update.write?.let { SheetSyncStep(step.owner, step.session, it).also { next -> ticket = next } }
        }
    }

    private fun connection(
        scope: ResourceScope,
        url: String,
        row: SheetRowMatch,
        total: SheetTotalPick,
        linkId: String?,
        connectedAt: Instant,
        editedAt: Instant = connectedAt,
    ): SheetScore {
        val value = total.reading.value?.trim()?.ifEmpty { null }
        return SheetScore(
            scope = scope,
            url = url,
            tabGid = row.tab.gid,
            tabName = row.tab.name,
            rowKey = row.key,
            keyColumn = row.keyColumn,
            keyKind = row.kind,
            rowOccurrence = row.occurrence,
            formula = total.formula,
            choice = total.choice,
            official = total.official,
            officialValue = total.reading.official,
            summary = total.summary,
            linkId = linkId,
            value = value,
            baseline = value,
            tracked = true,
            status = SheetStatus.OK,
            updatedAt = editedAt,
            editedAt = editedAt,
            connectedAt = connectedAt,
        )
    }

    /**
     * One download of every tab the connection reads, one at a time (usually one); the first failed download decides
     * the reading and the error is set only for it. A tab Google no longer has reads as a missing column.
     */
    private suspend fun read(score: SheetScore): Pair<SheetReading, AppError?> {
        val sheet = GoogleSheetUrl.parse(score.url) ?: return SheetReading(null, SheetStatus.CLOSED) to null
        val grids = mutableMapOf<Long, SheetGrid>()
        for (gid in score.tabs) {
            when (val fetch = client.grid(sheet.spreadsheetId, gid)) {
                is SheetFetch.Loaded -> grids[gid] = fetch.value
                SheetFetch.Missing -> Unit
                SheetFetch.Closed -> return SheetReading(null, SheetStatus.CLOSED) to null
                SheetFetch.TooLarge -> return SheetReading(null, SheetStatus.TOO_LARGE) to null
                is SheetFetch.Failed -> return SheetReading(null, SheetStatus.NETWORK) to fetch.error
            }
        }
        return SheetScoreRules.read(grids, score) to null
    }

    /**
     * Every publication replaces the affected scores, keeping all other instances. A read therefore
     * becomes stale even after an identical reconnect, another reading or a tracking reset.
     */
    private suspend fun store(started: Long, read: SheetScore, reading: SheetReading, notify: Boolean): SheetUpdate? =
        lock.withLock {
            val current = state.value ?: return@withLock null
            if (current.scores.none { it === read }) return@withLock null
            val update = SheetScoreRules.apply(read, reading, clock.now(), notify)
            val next = current.scores.map { if (it === read) update.score else it }
            if (write(started, current, next, keepOnFailure = true) is AppResult.Success) update else null
        }

    private suspend fun isCurrent(started: Long, owner: Int?): Boolean =
        !demo.isActive() && currentUser.getCurrentUser()?.isu == owner && generation.load() == started

    /** Must hold [lock]. Never relabel a previous account's cached scores with the new owner's ISU. */
    private suspend fun write(
        started: Long,
        current: Snapshot,
        next: List<SheetScore>,
        keepOnFailure: Boolean = false,
        sync: SheetSyncIndex? = current.sync,
        userEdit: Boolean = false,
        // A read or an unrelated edit does not establish ownership of legacy rows.
        ownerKnown: Boolean = current.ownerKnown || next.isEmpty(),
    ): AppResult<Unit> {
        if (!isCurrent(started, current.owner)) return AppResult.Failure(AppError.Unauthorized)
        try {
            withContext(dispatchers.io) {
                val owner = current.owner.takeIf { ownerKnown }
                store.write(StoredSheetScores(owner = owner, connections = next.map { it.toStored() }, sync = sync?.encode()))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // A failed user save keeps the previous choice. Background reads and resets keep the in-memory update.
            if (!keepOnFailure) return AppResult.Failure(AppError.Unknown())
        }
        if (!isCurrent(started, current.owner)) return AppResult.Failure(AppError.Unauthorized)
        // A concurrent grade refresh invalidates the plan as well. Wake the
        // collector again in that case, but never turn a normal read into a save.
        // applySync consumes its own ticket before committing the snapshot here.
        val interruptedSync = ticket != null
        ticket = null
        state.value = Snapshot(current.owner, next, sync, ownerKnown)
        if (userEdit || interruptedSync) syncWake.tryEmit(Unit)
        return AppResult.Success(Unit)
    }

    /** A corrupt file or another account's file is removed and the state starts empty. Must hold [lock]. */
    private suspend fun loaded(): Snapshot {
        val owner = currentUser.getCurrentUser()?.isu
        state.value?.let { if (it.owner == owner) return it }
        val snapshot = withContext(dispatchers.io) {
            val stored = try {
                store.read()
            } catch (_: Exception) {
                store.clear()
                null
            }
            when {
                stored == null -> Snapshot(owner, emptyList())
                stored.owner != null && stored.owner != owner -> {
                    store.clear()
                    Snapshot(owner, emptyList())
                }
                else -> Snapshot(
                    owner, stored.connections.map { it.toModel() },
                    if (owner != null && stored.owner == owner) SheetSyncIndex.decode(stored.sync) else null,
                    ownerKnown = stored.owner != null || stored.connections.isEmpty(),
                )
            }
        }
        ticket = null
        state.value = snapshot
        return snapshot
    }

    private companion object {
        const val MAX_TABS = 50
        const val PARALLEL_TABS = 4
    }
}
