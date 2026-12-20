package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.CancelDeliveryRequest
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.DeliveryClosedRequest
import dev.alllexey.itmowidgets.client.connections.DeliveryOffer
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.DeliveryReceipt
import dev.alllexey.itmowidgets.client.connections.InstallInfo
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.client.connections.ItmoStatus
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.client.connections.SessionDeliveryApi
import dev.alllexey.itmowidgets.client.connections.UpdateScopesRequest
import dev.alllexey.itmowidgets.client.connections.UserDevices
import dev.alllexey.itmowidgets.client.device.DevicePlatform
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLoginsRepository
import dev.alllexey.itmowidgets.feature.connections.presentation.FakeItmoLogins
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class AgentDeliveryRecoveryTest {
    private val dispatcher = StandardTestDispatcher()
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(true)
    private val owner = SessionState.SignedIn(CurrentUser(100001, "Synthetic owner", null))
    private val sessions = FakeSessionRepository(owner)
    private val logins = FakeItmoLogins(AppResult.Success(ItmoLogins.Listed(emptyList(), "phone")))
    private val id = Uuid.random()
    private val pending = DeliveryReceipt(Uuid.random(), 3L, DeliveryPhase.PENDING)
    private val at = Instant.parse("2026-10-05T09:10:00Z")
    private val previous = ItmoSession("previous", at)
    private val proposed = ItmoSession("proposed", at)
    private val agent = ConnectionInfo(
        id, ConnectionClient.AGENT, "Synthetic agent", null, null, emptyList(), at, at, null, false,
        previous, ItmoStatus.OK, null, clientId = "itmo-widgets-agent",
    )
    private var devices = UserDevices(listOf(agent), emptyList())
    private var slot = OwnerDelivery(Uuid.random(), pending, null)
    private val calls = mutableListOf<String>()
    private var onCancel: () -> Unit = { rejected() }
    private var onClose: () -> Unit = { slot = slot.copy(cleanup = null) }
    private var onDevices: suspend () -> Unit = {}

    private val api = object : SessionDeliveryApi, ConnectionsApi {
        override suspend fun ownerDelivery(id: Uuid): OwnerDelivery {
            assertEquals(agent.id, id)
            calls += "receipt"
            return slot
        }

        override suspend fun devices(): UserDevices {
            calls += "devices"
            onDevices()
            return devices
        }

        override suspend fun cancelDelivery(id: Uuid, request: CancelDeliveryRequest) {
            assertEquals(agent.id, id)
            assertEquals(CancelDeliveryRequest(checkNotNull(pending.deliveryId), pending.version), request)
            calls += "cancel"
            onCancel()
        }

        override suspend fun closeDeliverySession(id: Uuid, request: DeliveryClosedRequest) {
            assertEquals(agent.id, id)
            assertEquals(listOf(request.sid), logins.ended.last())
            calls += "closed"
            onClose()
        }

        override suspend fun publishDelivery(id: Uuid, offer: DeliveryOffer): Nothing = fail()
        override suspend fun connectionItmoClosed(id: Uuid): Nothing = fail()
        override suspend fun connectionItmoEnded(id: Uuid): Nothing = fail()
        override suspend fun updateScopes(id: Uuid, request: UpdateScopesRequest): Nothing = fail()
        override suspend fun revokeConnection(id: Uuid): Nothing = fail()
        override suspend fun signOutInstall(instanceId: Uuid): Nothing = fail()
        override suspend fun openPairing(code: String): Nothing = fail()
        override suspend fun approvePairing(challengeId: Uuid, request: ApprovePairingRequest): Nothing = fail()
    }

    private fun recovery(itmo: ItmoLoginsRepository = logins) = AgentDeliveryRecovery(
        api, api, itmo, sessions, demo, gate, AppDispatchers(dispatcher, dispatcher, dispatcher),
    )

    private fun acknowledged() {
        slot = slot.copy(receipt = pending.copy(phase = DeliveryPhase.ACKED), cleanup = previous)
        devices = devices.copy(connections = listOf(agent.copy(itmo = proposed)))
    }

    private fun rejected() {
        slot = slot.copy(receipt = pending.copy(phase = DeliveryPhase.CANCELLED), cleanup = proposed)
    }

    private fun lostResponse(): Nothing = throw BackendException.Transport(Exception("No response"))

    @Test
    fun anOfflineAgentKeepsItsLoginUntilAckAndARestartDoesNotRepeatCleanup() = runTest(dispatcher) {
        assertEquals(pending, recovery().recover(id)?.receipt)
        assertTrue(logins.ended.isEmpty())
        acknowledged()
        assertEquals(DeliveryPhase.ACKED, recovery().recover(id)?.receipt?.phase)
        assertEquals(DeliveryPhase.ACKED, recovery().recover(id)?.receipt?.phase)
        assertEquals(listOf(listOf(previous.sid)), logins.ended)
        assertEquals(1, calls.count { it == "closed" })
    }

    @Test
    fun rejectionWithOnlyCleanupLeftOnARevokedConnectionEndsTheProposal() = runTest(dispatcher) {
        rejected()
        devices = devices.copy(connections = listOf(agent.copy(itmo = null, revokedAt = at)))
        assertEquals(DeliveryPhase.CANCELLED, recovery().recover(id)?.receipt?.phase)
        assertEquals(listOf(listOf(proposed.sid)), logins.ended)
        assertEquals(listOf("receipt", "devices", "closed"), calls)
    }

    @Test
    fun cancellingAfterALostResponseUsesTheNewReceiptNotTheIntent() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        calls.clear()
        onCancel = { rejected(); lostResponse() }
        assertEquals(DeliveryPhase.CANCELLED, recovery().cancel(target)?.receipt?.phase)
        assertEquals(listOf("receipt", "devices", "cancel", "receipt", "devices", "closed"), calls)
        assertEquals(listOf(listOf(proposed.sid)), logins.ended)
    }

    @Test
    fun ackCanWinTheRaceWithCancellation() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        onCancel = { acknowledged(); throw BackendException.Http(409, "business_rule_violation") }
        assertEquals(DeliveryPhase.ACKED, recovery().cancel(target)?.receipt?.phase)
        assertEquals(listOf(listOf(previous.sid)), logins.ended)
        assertEquals(1, calls.count { it == "cancel" })
    }

    @Test
    fun anUnconfirmedCancellationDoesNotEndEitherLoginOrRetryTheWrite() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        onCancel = { lostResponse() }
        assertEquals(pending, recovery().cancel(target)?.receipt)
        assertTrue(logins.ended.isEmpty())
        assertEquals(1, calls.count { it == "cancel" })
    }

    @Test
    fun anotherPairingOrOfferCannotInheritACancellation() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        val original = slot
        slot = original.copy(pairingId = Uuid.random())
        assertNull(recovery().cancel(target))
        slot = original.copy(receipt = pending.copy(version = 4L))
        assertNull(recovery().cancel(target))
        slot = original.copy(receipt = pending.copy(deliveryId = Uuid.random()))
        assertNull(recovery().cancel(target))
        assertTrue("cancel" !in calls)
        assertTrue(logins.ended.isEmpty())
    }

    @Test
    fun aNewerOfferAfterCancelRequiresItsOwnRecovery() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        onCancel = {
            rejected()
            slot = slot.copy(receipt = slot.receipt.copy(deliveryId = Uuid.random(), version = 4L))
        }
        assertNull(recovery().cancel(target))
        assertEquals(listOf("receipt", "devices", "receipt", "devices", "cancel", "receipt", "devices"), calls)
        assertTrue(logins.ended.isEmpty())
    }

    @Test
    fun lostCloseResponseNeedsBothFreshReadsAndNeverRepeatsALogoutOnSuccess() = runTest(dispatcher) {
        acknowledged()
        onClose = { slot = slot.copy(cleanup = null); lostResponse() }
        assertEquals(DeliveryPhase.ACKED, recovery().recover(id)?.receipt?.phase)
        assertEquals(listOf("receipt", "devices", "closed", "receipt", "devices"), calls)
        assertNotNull(recovery().recover(id))
        assertEquals(listOf(listOf(previous.sid)), logins.ended)
    }

    @Test
    fun uncertainCloseCannotUseCachedDevicesOrCloseAnActiveLoginOnRetry() = runTest(dispatcher) {
        acknowledged()
        onClose = { onDevices = { lostResponse() }; lostResponse() }
        assertNull(recovery().recover(id))
        assertNull(recovery().recover(id))
        onDevices = {}
        devices = devices.copy(connections = listOf(agent))
        assertNull(recovery().recover(id))
        assertEquals(listOf(listOf(previous.sid)), logins.ended)
        assertEquals(1, calls.count { it == "closed" })
    }

    @Test
    fun pendingOrInconsistentCleanupCannotTargetThePhoneOrOtherDevices() = runTest(dispatcher) {
        slot = slot.copy(cleanup = proposed)
        assertNull(recovery().recover(id))
        rejected()
        val install = InstallInfo(
            Uuid.random(), DevicePlatform.ANDROID, null, null, "2", at, at, false, sid = proposed.sid, current = false,
        )
        devices = devices.copy(installs = listOf(install))
        assertNull(recovery().recover(id))
        devices = UserDevices(listOf(agent, agent.copy(id = Uuid.random(), itmo = proposed)), emptyList())
        assertNull(recovery().recover(id))
        devices = UserDevices(listOf(agent), emptyList())
        logins.answer = AppResult.Success(ItmoLogins.Listed(emptyList(), proposed.sid))
        assertNull(recovery().recover(id))
        logins.answer = AppResult.Success(ItmoLogins.NoCookie)
        assertNull(recovery().recover(id))
        assertTrue(logins.ended.isEmpty())
        assertTrue("closed" !in calls)
    }

    @Test
    fun failedLogoutOrSignOutDuringLogoutNeverReportsClosure() = runTest(dispatcher) {
        rejected()
        logins.endFailure = AppError.Unauthorized
        assertNull(recovery().recover(id))
        logins.endFailure = null
        val signingOut = object : ItmoLoginsRepository by logins {
            override suspend fun end(sids: List<String>): AppResult<Unit> {
                sessions.signOut()
                return AppResult.Success(Unit)
            }
        }
        assertNull(recovery(signingOut).recover(id))
        assertTrue("closed" !in calls)
    }

    @Test
    fun evenTheSameAccountSigningInAgainCannotActOnAnOldReadOrCancelTarget() = runTest(dispatcher) {
        val target = assertNotNull(recovery().recover(id))
        rejected()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        onDevices = { started.complete(Unit); release.await() }
        val late = async { recovery().recover(id) }
        started.await()
        sessions.signOut()
        sessions.mutableState.value = owner.copy()
        release.complete(Unit)
        assertNull(late.await())
        calls.clear()
        assertNull(recovery().cancel(target))
        assertTrue(calls.isEmpty())
        assertTrue(logins.ended.isEmpty())
    }

    @Test
    fun gatesAreCheckedBeforeRequestsAndCoroutineCancellationIsNotALostReply() = runTest(dispatcher) {
        demo.active.value = true
        assertNull(recovery().recover(id))
        demo.active.value = false
        gate.optedIn.value = false
        assertNull(recovery().recover(id))
        assertTrue(calls.isEmpty())
        gate.optedIn.value = true
        onDevices = { throw CancellationException() }
        assertFailsWith<CancellationException> { recovery().recover(id) }
        assertTrue(logins.ended.isEmpty())
    }

    @Test
    fun disablingBackendDuringTheReadStopsCleanup() = runTest(dispatcher) {
        rejected()
        onDevices = { gate.optedIn.value = false }
        assertNull(recovery().recover(id))
        assertEquals(listOf("receipt", "devices"), calls)
        assertTrue(logins.ended.isEmpty())
    }
}
