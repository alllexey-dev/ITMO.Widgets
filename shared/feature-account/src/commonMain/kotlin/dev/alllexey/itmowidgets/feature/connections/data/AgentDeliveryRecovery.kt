package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.CancelDeliveryRequest
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.DeliveryClosedRequest
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.DeliveryReceipt
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.client.connections.SessionDeliveryApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLoginsRepository
import kotlin.uuid.Uuid

/**
 * Owner recovery for the disabled delivery pilot (ADR 0051). No polling, publication or sign-in.
 * Null means we could not reconcile the slot. Start with a fresh read next time, never a repeated write.
 */
internal class AgentDeliveryRecovery(
    private val delivery: SessionDeliveryApi,
    private val connections: ConnectionsApi,
    private val logins: ItmoLoginsRepository,
    private val sessions: SessionRepository,
    private val demo: DemoMode,
    private val backend: BackendGate,
    private val dispatchers: AppDispatchers,
) {
    /** A receipt is not evidence that a login is still active. Keep no session ids in the result. */
    class Status internal constructor(
        val receipt: DeliveryReceipt,
        internal val connectionId: Uuid,
        internal val pairingId: Uuid,
        internal val owner: SessionState.SignedIn,
    ) {
        internal fun matches(slot: OwnerDelivery): Boolean = pairingId == slot.pairingId &&
            receipt.deliveryId == slot.receipt.deliveryId && receipt.version == slot.receipt.version
    }

    suspend fun recover(id: Uuid): Status? {
        val owner = sessions.state.value as? SessionState.SignedIn ?: return null
        if (owner.demo || (owner.user?.isu ?: 0) <= 0 || id == Uuid.NIL) return null
        val slot = read(owner, id) ?: return null
        return settle(owner, id, slot)
    }

    /** Cancel only what the user saw. An ACK can win before the request or while its response is in flight. */
    suspend fun cancel(pending: Status): Status? {
        if (pending.receipt.phase != DeliveryPhase.PENDING) return null
        val owner = pending.owner
        val id = pending.connectionId
        var slot = read(owner, id)?.takeIf(pending::matches) ?: return null
        if (slot.receipt.phase == DeliveryPhase.PENDING) {
            val request = CancelDeliveryRequest(checkNotNull(pending.receipt.deliveryId), pending.receipt.version)
            call(owner) { delivery.cancelDelivery(id, request) }
            // Even a successful POST is not a source of a sid. A conflict or timeout needs the same two reads.
            slot = read(owner, id)?.takeIf(pending::matches) ?: return null
        }
        return settle(owner, id, slot)
    }

    private suspend fun read(owner: SessionState.SignedIn, id: Uuid): OwnerDelivery? {
        val slot = call(owner) { delivery.ownerDelivery(id) } ?: return null
        // Use the wire list, not the Devices cache. A revoked agent can still have an unused login.
        val devices = call(owner) { connections.devices() } ?: return null
        val agent = devices.connections.singleOrNull { it.id == id } ?: return null
        if (agent.client != ConnectionClient.AGENT || agent.clientId != "itmo-widgets-agent") return null
        if (slot.receipt.phase == DeliveryPhase.PENDING && agent.revokedAt != null) return null
        val sid = slot.cleanup?.sid ?: return slot
        if (slot.receipt.phase != DeliveryPhase.ACKED && slot.receipt.phase != DeliveryPhase.CANCELLED) return null
        if (devices.connections.any { it.itmo?.sid == sid } || devices.installs.any { it.sid == sid }) return null
        return slot
    }

    private suspend fun settle(owner: SessionState.SignedIn, id: Uuid, slot: OwnerDelivery): Status? {
        slot.cleanup?.let { unused ->
            val listed = call(owner) { logins.list().valueOrNull() as? ItmoLogins.Listed } ?: return null
            if (listed.ownSid.isNullOrBlank() || listed.ownSid == unused.sid) return null
            // ITMO.ID may list a new session late. End is idempotent; absence alone is not confirmation.
            call(owner) { logins.end(listOf(unused.sid)).valueOrNull() } ?: return null
            val closed = call(owner) { delivery.closeDeliverySession(id, DeliveryClosedRequest(unused.sid)) }
            if (closed == null && read(owner, id) != slot.copy(cleanup = null)) return null
        }
        return Status(slot.receipt, id, slot.pairingId, owner)
    }

    /** The gate and dispatcher can suspend too. A new sign-in, even of the same account, is a different owner. */
    private suspend fun <T : Any> call(owner: SessionState.SignedIn, request: suspend () -> T?): T? =
        backendCall(demo, backend, dispatchers) {
            if (sessions.state.value === owner) request() else null
        }.valueOrNull()?.takeIf { sessions.state.value === owner }
}
