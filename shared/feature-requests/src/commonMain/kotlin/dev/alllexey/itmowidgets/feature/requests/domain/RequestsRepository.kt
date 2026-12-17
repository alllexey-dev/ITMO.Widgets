package dev.alllexey.itmowidgets.feature.requests.domain

import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * The student's own Заявки from my.itmo. [observe] is the last successful answer kept on the device (null before the
 * first one), so the screen and Профиль read it offline; [refresh] asks my.itmo again and keeps the answer.
 */
interface RequestsRepository {
    fun observe(): Flow<RequestsAnswer?>

    suspend fun refresh(): AppResult<RequestsAnswer>

    /** The last [details] answer of request [id] in this process, null before one; never stored on the disk. */
    fun storedDetails(id: Long): RequestDetails?

    /** The request [id] with its fields and print files, asked from my.itmo on every call. */
    suspend fun details(id: Long): AppResult<RequestDetails>

    /**
     * Downloads [file] of the request [requestId] and saves it for the system viewer, replacing the request file
     * opened before. A file without a download id is `AppError.NotFound`.
     */
    suspend fun download(requestId: Long, file: RequestFile): AppResult<OpenedRequestFile> =
        open(RequestFileSource.Print(requestId, file))

    /**
     * Downloads [source] and saves it for the system viewer, replacing the request file opened before: a print file,
     * a file attached to a field of a filed request, or a template's attachment. A print file without a download id,
     * or an empty [RequestFileSource.Entered.data], is `AppError.NotFound`.
     */
    suspend fun open(source: RequestFileSource): AppResult<OpenedRequestFile>

    /**
     * Withdraws the request [id], irreversibly: reads the own requests first (nothing is sent when that fails or the
     * request is not there), sends the cancel once, never again on its own, then reads the own requests: to refresh
     * the list, and after a lost answer to tell from it whether the request is gone. Runs to its end even when the
     * sheet closes. The student's own cancellation is not reported to the bell as a status change.
     */
    suspend fun cancel(id: Long): RequestCancelOutcome

    /**
     * Reads the own requests again after an [RequestCancelOutcome.Unconfirmed] of [id], against the status it had
     * before that cancel; sends nothing. Without such a cancel in this process it cannot tell.
     */
    suspend fun checkCancelled(id: Long): RequestCancelCheck
}
