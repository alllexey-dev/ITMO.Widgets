package dev.alllexey.itmowidgets.feature.sport.data.repository

import dev.alllexey.itmowidgets.client.sport.SportApi
import dev.alllexey.itmowidgets.core.friend.FriendRepository
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.storage.AtomicTextFile
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.noDemo
import dev.alllexey.itmowidgets.feature.sport.data.Core2Harness
import dev.alllexey.itmowidgets.feature.sport.data.MainDispatcherRule
import dev.alllexey.itmowidgets.feature.sport.data.unreachable
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportDebt
import dev.alllexey.itmowidgets.feature.sport.domain.model.SportHealthGroup
import dev.alllexey.itmowidgets.testkit.fakeFileSystemOf
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The debt Сегодня reads without a request: kept from the sport tab's refresh, forgotten with the session. */
class SportDebtSessionDataTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dispatchers = mainDispatcherRule.appDispatchers
    private val files: FakeFileSystem = fakeFileSystemOf()
    private val path = "/sport_debt.json".toPath()

    @Test
    fun `a refreshed debt is kept for the next start and read without a request`() = runTest {
        val first = repository { fixture("debt.json") }

        first.refreshSportDebt()

        val expected = SportDebt(hasDebt = true, neededScore = 12.5, specialAttempts = 2)
        assertEquals(expected, (first.observeSportDebt().first() as LoadState.Content).value)
        assertEquals(expected, first.observeStoredSportDebt().first())
        val next = repository { error("Сегодня must not ask My ITMO: ${it.url.encodedPath}") }
        assertEquals(expected, next.observeStoredSportDebt().first())
    }

    @Test
    fun `a failed refresh keeps the last known debt and shows the error only to the sport tab`() = runTest {
        repository { fixture("debt.json") }.refreshSportDebt()
        val failing = repository { respondJson("{}", HttpStatusCode.InternalServerError) }

        failing.refreshSportDebt()

        assertTrue(failing.observeSportDebt().first() is LoadState.Error)
        assertEquals(true, failing.observeStoredSportDebt().first()?.hasDebt)
    }

    @Test
    fun `a cleared debt replaces the kept one`() = runTest {
        repository { fixture("debt.json") }.refreshSportDebt()
        val cleared = repository { fixture("debt-none.json") }

        cleared.refreshSportDebt()

        assertEquals(SportDebt(hasDebt = false), cleared.observeStoredSportDebt().first())
    }

    @Test
    fun `sign-out forgets the debt, on disk too`() = runTest {
        val repository = repository { fixture("debt.json") }
        repository.refreshSportDebt()

        repository.clearSessionData()

        assertNull(repository.observeStoredSportDebt().first())
        assertEquals(LoadState.Loading, repository.observeSportDebt().first())
        assertFalse(files.exists(path))
    }

    @Test
    fun `an answer of the previous session cannot bring its debt back after sign-out`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val repository = repository {
            entered.complete(Unit)
            release.await()
            fixture("debt.json")
        }
        val refresh = launch { repository.refreshSportDebt() }
        entered.await()

        repository.clearSessionData()
        release.complete(Unit)
        refresh.join()

        assertNull(repository.observeStoredSportDebt().first())
        assertEquals(LoadState.Loading, repository.observeSportDebt().first())
        assertFalse(files.exists(path))
    }

    @Test
    fun `the health group is the server's name`() = runTest {
        val repository = repository { fixture("health-level.json") }

        repository.refreshSportHealthGroup()

        assertEquals(
            SportHealthGroup("Основная группа здоровья"),
            (repository.observeSportHealthGroup().first() as LoadState.Content).value
        )
    }

    private fun repository(
        myItmo: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
    ): SportDataRepositoryImpl {
        val client = Core2Harness(Core2Harness.session(), backend = myItmo).myItmo
        return SportDataRepositoryImpl(
            friendRepository = NoFriends,
            backend = FakeBackendGate(optedIn = false),
            myItmo = client,
            sportApi = unreachable<SportApi>(),
            scoreRepository = SportScoreRepositoryImpl(client, { null }, FixedAcademicTime(), noDemo(), dispatchers),
            time = FixedAcademicTime(),
            demo = noDemo(),
            dispatchers = dispatchers,
            debtStore = SportDebtStore(AtomicTextFile(path, files)),
        )
    }

    private fun MockRequestHandleScope.fixture(name: String) =
        respondJson(
            checkNotNull(javaClass.getResourceAsStream("/myitmo/sport/$name")) { "No fixture $name" }
                .use { it.readBytes().decodeToString() }
        )

    private object NoFriends : FriendRepository {
        override fun observeFriendList(): Flow<LoadState<List<UserSummary>>> = flowOf(LoadState.Disabled)
        override fun observeCurrentUser(): Flow<UserSummary?> = flowOf(null)
        override suspend fun refreshFriendList() = Unit
        override val currentFriends: List<UserSummary>? = null
    }
}
