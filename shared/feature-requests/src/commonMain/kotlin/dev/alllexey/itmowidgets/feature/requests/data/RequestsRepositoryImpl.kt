package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.files.AttachmentFiles
import dev.alllexey.itmowidgets.core.files.AttachmentFolder
import dev.alllexey.itmowidgets.core.files.AttachmentFolders
import dev.alllexey.itmowidgets.core.files.AttachmentNames
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.requests.data.bell.RequestsBellEvents
import dev.alllexey.itmowidgets.feature.requests.data.demo.DemoRequests
import dev.alllexey.itmowidgets.feature.requests.domain.OpenedRequestFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileSource
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsAnswer
import dev.alllexey.itmowidgets.feature.requests.domain.RequestsRepository
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One instance per process (the `requestsModule` single): the student's own Заявки through MyItmoApi
 * (`getMyRequests`), the last successful answer in [store] with its time, so the screen and Профиль read it offline.
 * A request's sheet asks `getMyRequest` and keeps the answer in memory only; its print files come through
 * `downloadMyRequest` into [files], which keeps the one opened last; so do the files attached to a filed request's
 * fields (`downloadMyRequestFile`) and the form's template attachments (`downloadRequestTemplateFile`). A status that changed since the previous stored
 * answer goes to the [bell]. [cancel] is the one write: `cancelMyRequest`, sent once, between two reads of the list.
 * The demo answers from [DemoRequests], sends nothing (its cancel fails with [AppError.DemoUnavailable]) and records no
 * bell event. Sign-out removes the file, the answers in memory and the saved print file; an answer that lands after it
 * is dropped. Nothing here is logged: request names, fields and office comments are personal.
 */
@OptIn(ExperimentalAtomicApi::class)
class RequestsRepositoryImpl internal constructor(
    private val client: MyItmoClient,
    private val demo: DemoMode,
    private val store: RequestsFileStore,
    private val bell: RequestsBellEvents,
    private val currentUser: CurrentUserProvider,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
    folders: AttachmentFolders,
) : RequestsRepository, SessionDataCleaner {

    /** The opened print file, in its own folder of the cache. */
    private val files: AttachmentFiles = folders.files(AttachmentFolder.REQUESTS)

    private val state = MutableStateFlow<Loaded?>(null)

    /** The sheets' answers of this process by request id. */
    private val details = MutableStateFlow<Map<Long, RequestDetails>>(emptyMap())
    private val lock = Mutex()
    private val generation = AtomicLong(0L)

    /** The status label of each request before the last cancel of it in this process: the lost answer's baseline. */
    private val cancelBaselines = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** Requests the student may have withdrawn in this process: their next status change is not news for the bell. */
    private val withdrawn = MutableStateFlow<Set<Long>>(emptySet())

    override fun observe(): Flow<RequestsAnswer?> = state
        .onStart { loaded() }
        .filterNotNull()
        .map { it.answer }

    override suspend fun refresh(): AppResult<RequestsAnswer> {
        if (demo.isActive()) return AppResult.Success(DemoRequests.answer(clock.now()).also { state.value = Loaded(it) })
        loaded()
        val started = generation.load()
        val fetchedAt = clock.now()
        val result = appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) {
                StoredRequests(
                    owner = currentUser.getCurrentUser()?.isu,
                    fetchedAt = fetchedAt.toEpochMilliseconds(),
                    requests = client.requests.getMyRequests().map { it.toStored() },
                )
            }
        }
        return when (result) {
            is AppResult.Failure -> result
            is AppResult.Success -> lock.withLock {
                // Signed out while the answer was on its way: nothing of it stays.
                if (generation.load() != started) return@withLock AppResult.Success(result.value.toAnswer())
                val previous = state.value?.answer
                val written = appResultOf({ AppError.Unknown(it) }) { withContext(dispatchers.io) { store.write(result.value) } }
                if (written is AppResult.Failure) return@withLock written
                val answer = result.value.toAnswer()
                state.value = Loaded(answer)
                bell.record(previous, answer, quiet = withdrawn.value)
                AppResult.Success(answer)
            }
        }
    }

    override fun storedDetails(id: Long): RequestDetails? = details.value[id]

    override suspend fun details(id: Long): AppResult<RequestDetails> {
        if (demo.isActive()) {
            return DemoRequests.details(id)?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.NotFound)
        }
        loaded()
        val started = generation.load()
        val result = appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) { client.requests.getMyRequest(id).toDetails(id) }
        }
        if (result is AppResult.Success) {
            lock.withLock { if (generation.load() == started) details.value += id to result.value }
        }
        return result
    }

    override suspend fun open(source: RequestFileSource): AppResult<OpenedRequestFile> {
        val started = generation.load()
        val bytes = if (demo.isActive()) {
            DemoRequests.file(source) ?: return AppResult.Failure(AppError.NotFound)
        } else {
            val fetch: suspend () -> ByteArray = when (source) {
                is RequestFileSource.Print -> {
                    val downloadId = source.file.downloadId ?: return AppResult.Failure(AppError.NotFound)
                    suspend { client.requests.downloadMyRequest(downloadId) }
                }
                is RequestFileSource.Entered -> {
                    if (source.data.isBlank()) return AppResult.Failure(AppError.NotFound)
                    suspend { client.requests.downloadMyRequestFile(source.data) }
                }
                is RequestFileSource.Template -> suspend { client.requests.downloadRequestTemplateFile(source.fileId) }
            }
            loaded()
            val fetched = appResultOf({ it.toMyItmoAppError() }) { withContext(dispatchers.io) { fetch() } }
            when (fetched) {
                is AppResult.Failure -> return fetched
                is AppResult.Success -> fetched.value
            }
        }
        val mimeType = mimeType(bytes, source.name)
        return lock.withLock {
            // Signed out while the file was on its way: it is not saved.
            if (generation.load() != started) return@withLock AppResult.Failure(AppError.Unauthorized)
            appResultOf({ AppError.Unknown(it) }) {
                OpenedRequestFile(files.save(fileName(source.name, mimeType), mimeType, bytes), mimeType)
            }
        }
    }

    override suspend fun cancel(id: Long): RequestCancelOutcome = withContext(NonCancellable) { sendCancel(id) }

    override suspend fun checkCancelled(id: Long): RequestCancelCheck {
        val before = cancelBaselines.value[id] ?: return RequestCancelCheck.Unknown(AppError.NotFound)
        return when (val after = refresh()) {
            is AppResult.Failure -> RequestCancelCheck.Unknown(after.error)
            is AppResult.Success -> {
                val request = after.value.requests.firstOrNull { it.id == id }
                when {
                    request == null -> {
                        forget(id)
                        RequestCancelCheck.Gone
                    }
                    request.statusName.trim() == before -> {
                        // Not withdrawn: a later change of it is news again.
                        withdrawn.update { it - id }
                        RequestCancelCheck.Unchanged
                    }
                    else -> RequestCancelCheck.Changed(request.statusName.trim())
                }
            }
        }
    }

    private suspend fun sendCancel(id: Long): RequestCancelOutcome {
        if (demo.isActive()) return RequestCancelOutcome.Failed(AppError.DemoUnavailable)
        val before = refresh()
        if (before is AppResult.Failure) return RequestCancelOutcome.Failed(before.error)
        val request = (before as AppResult.Success).value.requests.firstOrNull { it.id == id }
            ?: return RequestCancelOutcome.Failed(AppError.NotFound)
        cancelBaselines.update { it + (id to request.statusName.trim()) }
        // From here the cancel may go through: the status change it brings is the student's own.
        withdrawn.update { it + id }
        try {
            withContext(dispatchers.io) { client.requests.cancelMyRequest(id) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = classifyWriteFailure(e) ?: return RequestCancelOutcome.Unconfirmed(checkCancelled(id))
            withdrawn.update { it - id }
            return when (failure) {
                is WriteFailure.Refused -> RequestCancelOutcome.Refused(failure.text)
                is WriteFailure.Failed -> RequestCancelOutcome.Failed(failure.error)
            }
        }
        forget(id)
        refresh()
        return RequestCancelOutcome.Cancelled
    }

    /** A withdrawn request's sheet answer is stale: the next opening asks my.itmo instead of showing it. */
    private fun forget(id: Long) {
        details.update { it - id }
    }

    override suspend fun clearSessionData() = lock.withLock {
        generation.addAndFetch(1L)
        cancelBaselines.value = emptyMap()
        withdrawn.value = emptySet()
        withContext(dispatchers.io) { store.clear() }
        files.clear()
        details.value = emptyMap()
        state.value = Loaded(null)
    }

    /** The stored answer once per process; a corrupt file or another account's file is removed. */
    private suspend fun loaded() {
        if (state.value != null) return
        lock.withLock {
            if (state.value != null) return
            val owner = currentUser.getCurrentUser()?.isu
            val stored = withContext(dispatchers.io) {
                val read = try {
                    store.read()
                } catch (_: Exception) {
                    store.clear()
                    null
                }
                if (read?.owner != null && read.owner != owner) {
                    store.clear()
                    files.clear()
                    null
                } else {
                    read
                }
            }
            state.value = Loaded(stored?.toAnswer())
        }
    }

    /** The answer in memory: [answer] null before the first successful one. */
    private class Loaded(val answer: RequestsAnswer?)

    private companion object {
        const val PDF = "application/pdf"
        const val OCTET_STREAM = "application/octet-stream"
        val PDF_MAGIC = "%PDF-".encodeToByteArray()

        /** The types a viewer is found by, from the name's extension (an attached scan, a sample document). */
        val BY_EXTENSION = mapOf(
            "pdf" to PDF,
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "png" to "image/png",
            "heic" to "image/heic",
            "doc" to "application/msword",
            "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls" to "application/vnd.ms-excel",
            "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "rtf" to "application/rtf",
            "txt" to "text/plain",
            "zip" to "application/zip",
        )

        /** my.itmo answers the application as `application/pdf`; the bytes tell, not the name. */
        fun ByteArray.isPdf(): Boolean = size >= PDF_MAGIC.size && PDF_MAGIC.indices.all { this[it] == PDF_MAGIC[it] }

        /** A PDF by its bytes, else the type of the name's extension, else `application/octet-stream`. */
        fun mimeType(bytes: ByteArray, name: String): String =
            if (bytes.isPdf()) PDF else BY_EXTENSION[name.substringAfterLast('.', "").lowercase()] ?: OCTET_STREAM

        /** my.itmo's file name, safe on the disk, with `.pdf` for a PDF that has another or no extension. */
        fun fileName(name: String, mimeType: String): String {
            val safe = AttachmentNames.safe(name)
            return if (mimeType == PDF && !safe.endsWith(".pdf", ignoreCase = true)) AttachmentNames.safe("$safe.pdf") else safe
        }
    }
}
