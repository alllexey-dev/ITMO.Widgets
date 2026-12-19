package dev.alllexey.itmowidgets.feature.qr.data.repository

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.qr.data.local.QrCodeLocalDataSource
import dev.alllexey.itmowidgets.feature.qr.data.remote.QrCodeRemoteDataSource
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * The pass of the signed-in user. Koin holds one instance for the screen, the widget, the worker and sign-out (the
 * `qrModule` single): a second one would read its own copy of the cached pass and drift from the first.
 */
class QrCodeRepositoryImpl(
    private val local: QrCodeLocalDataSource,
    private val remote: QrCodeRemoteDataSource,
    private val dispatchers: AppDispatchers
) : QrCodeRepository, SessionDataCleaner {

    // Order successful reads and cache clears, not wall-clock timestamps. Never hold this lock over a request.
    private val publication = SynchronizedObject()
    private var started = 0L
    private var published = 0L
    private var clearedThrough = 0L

    override suspend fun currentQr() = withContext(dispatchers.io) { local.snapshot() }

    override suspend fun lastQr() = withContext(dispatchers.io) { local.snapshot(allowExpired = true) }

    override fun observeQrHex(): Flow<String> {
        return local.observe()
    }

    override suspend fun currentQrHex(allowExpired: Boolean): String? =
        withContext(dispatchers.io) {
            local.get(allowExpired)
        }

    override suspend fun refreshQrHex(force: Boolean): AppResult<Unit> {
        val request = synchronized(publication) {
            if (!force && local.get() != null) return AppResult.Success(Unit)
            ++started
        }

        val result = appResultOf(Exception::toMyItmoAppError) { remote.getQrHex() }
        val context = currentCoroutineContext()
        return synchronized(publication) {
            context.ensureActive()
            if (request <= clearedThrough) return@synchronized AppResult.Failure(AppError.Unauthorized)
            if (request < published) return@synchronized AppResult.Success(Unit)
            when (result) {
                is AppResult.Failure -> result
                is AppResult.Success -> appResultOf(Exception::toMyItmoAppError) {
                    local.save(result.value)
                    published = request
                }
            }
        }
    }

    override fun clearCache() {
        synchronized(publication) {
            clearedThrough = started
            local.clear()
        }
    }

    override suspend fun clearSessionData() {
        withContext(dispatchers.io) { clearCache() }
    }
}
