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
    suspend fun download(requestId: Long, file: RequestFile): AppResult<OpenedRequestFile>
}
