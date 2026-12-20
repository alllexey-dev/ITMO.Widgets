package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The bell, pairing and Devices refresh the same list. Order successful reads by their start, but
 * invalidate all outstanding reads on a successful edit. Never hold the lock over a network call.
 */
internal class DeviceSnapshot<T : Any> {
    private val lock = Mutex()
    private val last = MutableStateFlow<T?>(null)
    val values = last.asStateFlow()
    private var sequence = 0L
    private var published = 0L
    private var cleared = 0L

    suspend fun read(load: suspend () -> AppResult<T>): AppResult<T> {
        val started = lock.withLock { ++sequence }
        val answer = load()
        if (answer !is AppResult.Success) return answer
        return lock.withLock {
            if (started <= cleared) return AppResult.Failure(AppError.Unauthorized)
            if (started > published) {
                published = started
                last.value = answer.value
            }
            // Return the same snapshot that observers see, not a stale answer to the caller.
            AppResult.Success(last.value ?: return AppResult.Failure(AppError.Unknown()))
        }
    }

    suspend fun <R> change(save: suspend () -> AppResult<R>, update: T.(R) -> T): AppResult<R> {
        val session = lock.withLock { cleared }
        val answer = save()
        if (answer is AppResult.Success) lock.withLock {
            if (session != cleared) return AppResult.Failure(AppError.Unauthorized)
            published = ++sequence
            last.value = last.value?.update(answer.value)
        }
        return answer
    }

    suspend fun clear() = lock.withLock {
        cleared = ++sequence
        last.value = null
    }
}
