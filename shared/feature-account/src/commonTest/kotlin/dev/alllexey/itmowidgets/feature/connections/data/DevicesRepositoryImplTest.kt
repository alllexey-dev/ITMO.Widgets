package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.ConnectionScope
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.InstallInfo
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.client.connections.ItmoStatus
import dev.alllexey.itmowidgets.client.connections.ScopeGrant
import dev.alllexey.itmowidgets.client.connections.ScopeInfo
import dev.alllexey.itmowidgets.client.connections.UpdateScopesRequest
import dev.alllexey.itmowidgets.client.connections.UserDevices
import dev.alllexey.itmowidgets.client.device.DevicePlatform
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.feature.connections.domain.Devices
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class DevicesRepositoryImplTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = Api()
    private val repository = DevicesRepositoryImpl(
        FakeBackendGate(true), api, FakeDemoMode(), AppDispatchers(dispatcher, dispatcher, dispatcher),
    )
    private val now = Instant.parse("2026-09-22T09:00:00Z")
    private val marks = ScopeInfo(ConnectionScope.WATCH_MARKS, "Marks", "Check my marks")
    private val agent = ConnectionInfo(
        Uuid.random(), ConnectionClient.AGENT, "NAS", null, null, listOf(ScopeGrant(marks, true)),
        now, now, null, true, ItmoSession("test", now), ItmoStatus.OK, null,
        itmoGrants = listOf("itmo:refresh:student-personal-cabinet"),
    )
    private val tablet = InstallInfo(
        Uuid.random(), DevicePlatform.ANDROID, "Tablet", null, "2", now, now, true, sid = null, current = false,
    )
    private val initial = UserDevices(listOf(agent), listOf(tablet))

    @Test
    fun anOldListCannotRemoveANewlyClaimedAgent() = runTest(dispatcher) {
        val early = delayedRead(initial.copy(connections = emptyList()))
        api.read = { initial }
        val latest = repository.refresh()
        assertEquals(latest, early())
        assertEquals(agent.id, repository.devices.value!!.liveConnections.single().id)
    }

    @Test
    fun aSlowReadDoesNotBlockRevocationOrReturnTheAgentToTheBell() = runTest(dispatcher) {
        api.read = { initial }
        repository.refresh()
        val early = delayedRead(initial)
        assertIs<AppResult.Success<Unit>>(repository.revoke(agent.id))
        val revoked = repository.devices.value!!
        assertTrue(revoked.connections.isEmpty())
        assertEquals(AppResult.Success(revoked), early())
        assertEquals(revoked, repository.devices.value)
    }

    @Test
    fun aReadCannotUndoChangedGrantsOrARemovedInstall() = runTest(dispatcher) {
        api.read = { initial }
        repository.refresh()
        val early = delayedRead(initial)
        val changed = agent.copy(scopes = listOf(ScopeGrant(marks, false)))
        api.update = { changed }
        repository.updateScopes(agent.id, listOf("SPORT"))
        repository.signOutInstall(tablet.instanceId)
        val current = Devices(listOf(changed.toDomain()), emptyList())
        assertEquals(AppResult.Success(current), early())
        assertEquals(current, repository.devices.value)
    }

    @Test
    fun endingTheLoginKeepsTheAgentButDoesNotRestoreTheClosedSession() = runTest(dispatcher) {
        api.read = { initial }
        repository.refresh()
        val early = delayedRead(initial)
        repository.itmoClosed(agent.id)
        val answer = assertIs<AppResult.Success<Devices>>(early())
        val kept = answer.value.liveConnections.single()
        assertEquals(agent.id, kept.id)
        assertNull(kept.itmo)
        assertTrue(kept.itmoGrants.isEmpty())
    }

    @Test
    fun signingOutForgetsTheListAndRejectsLateAnswersEvenAfterTheNextLogin() = runTest(dispatcher) {
        api.read = { initial }
        repository.refresh()
        val early = delayedRead(initial)
        repository.clearSessionData()
        assertNull(repository.devices.value)
        api.read = { UserDevices(emptyList(), emptyList()) }
        repository.refresh()
        assertEquals(AppResult.Failure(AppError.Unauthorized), early())
        assertEquals(Devices(emptyList(), emptyList()), repository.devices.value)
    }

    @Test
    fun anUpdateThatFinishesAfterSignOutCannotPublishForTheNextAccount() = runTest(dispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        api.read = { initial }
        repository.refresh()
        api.update = { started.complete(Unit); release.await(); agent.copy(name = "Old account") }
        val change = async { repository.updateScopes(agent.id, listOf("SPORT")) }
        started.await()
        repository.clearSessionData()
        release.complete(Unit)
        assertEquals(AppResult.Failure(AppError.Unauthorized), change.await())
        assertNull(repository.devices.value)
    }

    @Test
    fun aNewerFailureDoesNotDiscardTheOnlySuccessfulList() = runTest(dispatcher) {
        val early = delayedRead(initial)
        api.read = { throw BackendException.Http(503, null) }
        assertIs<AppResult.Failure>(repository.refresh())
        val result = assertIs<AppResult.Success<Devices>>(early())
        assertEquals(result.value, repository.devices.value)
        assertEquals(agent.id, result.value.liveConnections.single().id)
    }

    private suspend fun TestScope.delayedRead(answer: UserDevices): suspend () -> AppResult<Devices> {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        api.read = { started.complete(Unit); release.await(); answer }
        val read = async { repository.refresh() }
        started.await()
        return { release.complete(Unit); read.await() }
    }

    private class Api : ConnectionsApi {
        lateinit var read: suspend () -> UserDevices
        lateinit var update: suspend () -> ConnectionInfo
        override suspend fun devices(): UserDevices = read()
        override suspend fun updateScopes(id: Uuid, request: UpdateScopesRequest) = update()
        override suspend fun revokeConnection(id: Uuid) = Unit
        override suspend fun signOutInstall(instanceId: Uuid) = Unit
        override suspend fun connectionItmoEnded(id: Uuid) = Unit
        override suspend fun connectionItmoClosed(id: Uuid) = Unit
        override suspend fun openPairing(code: String): Nothing = error("not used")
        override suspend fun approvePairing(challengeId: Uuid, request: ApprovePairingRequest): Nothing = error("not used")
    }
}
