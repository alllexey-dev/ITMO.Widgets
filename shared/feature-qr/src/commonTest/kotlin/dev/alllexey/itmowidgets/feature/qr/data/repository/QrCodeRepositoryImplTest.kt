package dev.alllexey.itmowidgets.feature.qr.data.repository

import dev.alllexey.itmoapi.core.MyItmoException
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.feature.qr.data.local.QrCodeLocalDataSource
import dev.alllexey.itmowidgets.feature.qr.data.remote.QrCodeRemoteDataSource
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class QrCodeRepositoryImplTest {

    @Test
    fun lateResponseCannotBringBackThePreviousSessionAfterLogout() = runTest {
        val local = FakeQrCodeLocalDataSource(cached = "old")
        val remote = DelayedRemote()
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())
        val beforeSignOut = async(start = CoroutineStart.UNDISPATCHED) { repository.refreshQrHex(force = true) }

        repository.clearSessionData()
        remote.first.complete("previous-session")
        assertEquals(AppResult.Failure(AppError.Unauthorized), beforeSignOut.await())
        assertEquals(null, repository.lastQr())
        assertEquals(emptyList(), local.savedValues)
    }

    @Test
    fun aPreviousSessionCannotReplaceTheNextAccountsPass() = runTest {
        val local = FakeQrCodeLocalDataSource()
        val remote = DelayedRemote()
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())
        val before = async(start = CoroutineStart.UNDISPATCHED) { repository.refreshQrHex() }

        repository.clearCache()
        assertEquals(AppResult.Success(Unit), repository.refreshQrHex())
        remote.first.complete("previous-session")
        assertEquals(AppResult.Failure(AppError.Unauthorized), before.await())
        assertEquals(listOf("new"), local.savedValues)
        assertEquals("new", repository.currentQrHex())
    }

    @Test
    fun delayedWidgetReadCannotOverwriteANewerPassOrItsTimestamp() = runTest {
        val local = FakeQrCodeLocalDataSource()
        val remote = DelayedRemote()
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())
        val widget = async(start = CoroutineStart.UNDISPATCHED) { repository.refreshQrHex(force = true) }

        assertEquals(AppResult.Success(Unit), repository.refreshQrHex(force = true))
        remote.first.complete("stale")
        assertEquals(AppResult.Success(Unit), widget.await())
        assertEquals("new", repository.currentQrHex())
        assertEquals(listOf("new"), local.savedValues)
    }

    @Test
    fun aFailedRefreshDoesNotDiscardAnotherSuccessfulReadOfThisSession() = runTest {
        val local = FakeQrCodeLocalDataSource()
        val remote = DelayedRemote(failSecond = true)
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())
        val widget = async(start = CoroutineStart.UNDISPATCHED) { repository.refreshQrHex(force = true) }
        assertIs<AppResult.Failure>(repository.refreshQrHex(force = true))
        remote.first.complete("valid")
        assertEquals(AppResult.Success(Unit), widget.await())
        assertEquals(listOf("valid"), local.savedValues)
    }

    @Test
    fun aCancelledRequestReturningAValueDoesNotSaveIt() = runTest {
        val local = FakeQrCodeLocalDataSource()
        val remote = object : QrCodeRemoteDataSource {
            override suspend fun getQrHex(): String {
                currentCoroutineContext().cancel()
                return "abandoned"
            }
        }
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())
        async { repository.refreshQrHex(force = true) }.join()
        assertEquals(emptyList(), local.savedValues)
    }

    private class DelayedRemote(val failSecond: Boolean = false) : QrCodeRemoteDataSource {
        val first = CompletableDeferred<String>()
        private var calls = 0

        override suspend fun getQrHex(): String {
            if (++calls == 1) return first.await()
            if (failSecond) throw IOException("no network")
            return "new"
        }
    }

    @Test
    fun cachedValueSkipsRemoteRequest() = runTest {
        val local = FakeQrCodeLocalDataSource(cached = "cached")
        val remote = FakeQrCodeRemoteDataSource()
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())

        val result = repository.refreshQrHex(force = false)

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(QrCodeSnapshot("cached", 0L), repository.currentQr())
        assertEquals(QrCodeSnapshot("cached", 0L), repository.lastQr())
        assertEquals(0, remote.requestCount)
        assertEquals(emptyList(), local.savedValues)
    }

    @Test
    fun forcedRefreshReplacesCachedValue() = runTest {
        val local = FakeQrCodeLocalDataSource(cached = "cached")
        val remote = FakeQrCodeRemoteDataSource(value = "fresh")
        val repository = QrCodeRepositoryImpl(local, remote, dispatchers())

        val result = repository.refreshQrHex(force = true)

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(1, remote.requestCount)
        assertEquals(listOf("fresh"), local.savedValues)
    }

    @Test
    fun remoteFailureIsMappedAtDataBoundary() = runTest {
        val result = refreshFailingWith(IllegalStateException("boom"))

        assertIs<AppError.Unknown>(assertIs<AppResult.Failure>(result).error)
    }

    @Test
    fun aFailureBeforeAnyAnswerIsANetworkError() = runTest {
        val result = refreshFailingWith(IllegalStateException("refresh", IOException("no route")))

        assertEquals(AppResult.Failure(AppError.Network), result)
    }

    @Test
    fun aWrappedClientFailureKeepsItsMeaning() = runTest {
        val result = refreshFailingWith(IllegalStateException("wrapped", MyItmoException.Auth(401)))

        assertEquals(AppResult.Failure(AppError.Unauthorized), result)
    }

    @Test
    fun expiredCacheRemainsAvailableForWidgetFallback() = runTest {
        val local = FakeQrCodeLocalDataSource(cached = "last-working-code", expired = true)
        val repository = QrCodeRepositoryImpl(local, FakeQrCodeRemoteDataSource(), dispatchers())

        assertEquals(null, repository.currentQr())
        assertEquals(null, repository.currentQrHex())
        assertEquals("last-working-code", repository.currentQrHex(allowExpired = true))
    }

    @Test
    fun clearingTheSessionForgetsThePass() = runTest {
        val local = FakeQrCodeLocalDataSource(cached = "cached")
        val repository = QrCodeRepositoryImpl(local, FakeQrCodeRemoteDataSource(), dispatchers())

        repository.clearSessionData()

        assertEquals(null, repository.currentQrHex(allowExpired = true))
    }

    private suspend fun TestScope.refreshFailingWith(failure: Exception): AppResult<Unit> =
        QrCodeRepositoryImpl(
            local = FakeQrCodeLocalDataSource(),
            remote = FakeQrCodeRemoteDataSource(failure = failure),
            dispatchers = dispatchers()
        ).refreshQrHex()

    private fun TestScope.dispatchers(): AppDispatchers =
        StandardTestDispatcher(testScheduler).let { AppDispatchers(io = it, default = it, main = it) }

    private class FakeQrCodeLocalDataSource(
        private var cached: String? = null,
        private var expired: Boolean = false
    ) : QrCodeLocalDataSource {

        val savedValues = mutableListOf<String>()

        override fun snapshot(allowExpired: Boolean) = get(allowExpired)?.let { QrCodeSnapshot(it, 0L) }

        override fun observe(): Flow<String> = flowOf(cached.orEmpty())

        override fun get(allowExpired: Boolean): String? {
            return cached.takeIf { allowExpired || !expired }
        }

        override fun save(hex: String) {
            cached = hex
            expired = false
            savedValues += hex
        }

        override fun clear() {
            cached = null
        }
    }

    private class FakeQrCodeRemoteDataSource(
        private val value: String = "remote",
        private val failure: Exception? = null
    ) : QrCodeRemoteDataSource {

        var requestCount = 0

        override suspend fun getQrHex(): String {
            requestCount += 1
            failure?.let { throw it }
            return value
        }
    }
}
