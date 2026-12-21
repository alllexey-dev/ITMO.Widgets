package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.DeliveryReceipt
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.core.connections.PairLink
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.navigation.AppLinks
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.storage.InstallIdPreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.feature.connections.data.AgentPairingPins.Attempt
import dev.alllexey.itmowidgets.feature.connections.data.AgentPairingPins.Registration
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.ClientType
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLoginsRepository
import dev.alllexey.itmowidgets.feature.connections.domain.PairingError
import dev.alllexey.itmowidgets.feature.connections.domain.PairingKind
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRequest
import dev.alllexey.itmowidgets.feature.connections.domain.PairingResult
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * Explicit dev harness for ADR 0051, not installed in the app. Use one instance per signed-in installation.
 * The caller supplies only an independently approved, isolated sign-in. No password, QR credential or
 * unsealed login is saved. The existing recovery flow alone can end a login.
 */
internal class AgentDeliveryPilot private constructor(
    private val client: BackendClient,
    store: SecureStore,
    installs: InstallIdPreferences,
    sessions: SessionRepository,
    private val logins: ItmoLoginsRepository,
    private val demo: DemoMode,
    backend: BackendGate,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    delivery: AgentPairingPins.Delivery,
    private val owner: SessionState.SignedIn,
    install: Uuid,
) : SessionDataCleaner {

    private val retired = MutableStateFlow(false)
    private val scope = object : BackendGate by backend, CurrentUserProvider {
        fun current() = !retired.value && sessions.state.value === owner

        override suspend fun getCurrentUser() = owner.user?.takeIf { current() }

        override suspend fun mayCallBackend(): Boolean =
            current() && !demo.isActive() && backend.mayCallBackend() && current() &&
                installation(installs) == install && current()
    }
    private val pins = AgentPairingPins(
        store, installs, scope, AppLinks.DEV_HOST, PairingRepositoryImpl(scope, client.connections, demo, dispatchers),
        scope, demo, dispatchers, delivery,
    )
    private val recovery = AgentDeliveryRecovery(
        client.sessionDelivery, client.connections, logins, sessions, demo, scope, dispatchers,
    )
    private val publishing = Mutex()

    /** No negotiation or fallback to a different grant set. The normal QR path is separate. */
    suspend fun open(link: PairLink): PairingResult<PairingRequest> =
        when (val result = pins.open(link)) {
            is PairingResult.Failure -> result
            is PairingResult.Success -> if (scope.current() && result.value.supported()) result else unsupported
        }

    suspend fun approve(
        request: PairingRequest,
        link: PairLink,
        granted: List<String>,
        session: ClientItmoSession,
    ): PairingResult<Uuid> {
        val selected = granted.toList()
        if (!request.supported() || selected.none { it in widgets }) return unsupported
        val phone = phoneSid() ?: return unsupported
        val devices = call { client.connections.devices() } ?: return unsupported
        val approved = pins.approveWithSender(request, link, selected, phone, session, clock.now(), devices)
        return if (scope.current()) approved else unsupported
    }

    /** The claim and registration may lag approval. Retry the reads, not the approval. */
    suspend fun pin(id: Uuid): Boolean = pins.pin confirm@{ candidate ->
        if (candidate != id) return@confirm null
        val current = read(id, awaitingClaim = true) ?: return@confirm null
        val phone = phoneSid() ?: return@confirm null
        current.registration.takeIf { current.slot.receipt.phase == DeliveryPhase.EMPTY && it.allowsRenewal(phone) }
    }

    /** A preflight before asking for a new sign-in, never a cached permission to publish it. */
    suspend fun ready(id: Uuid): Boolean {
        val phone = phoneSid() ?: return false
        return pins.ready(id) { eligible(it, phone) }
    }

    sealed interface Publication {
        val receipt: DeliveryReceipt? get() = null

        /** No POST by this call. This is not a logout decision. */
        data object NotSent : Publication

        /** Check again, never assume that the service rejected a request or close either login. */
        data object Unknown : Publication

        /** The old request can no longer be sent. A later receipt is not its acknowledgement. */
        data object Superseded : Publication

        /** A match for the exact offer and version, not proof of an active session. */
        class Observed(override val receipt: DeliveryReceipt) : Publication
    }

    suspend fun publish(id: Uuid, session: ClientItmoSession): Publication = exclusive {
        val phone = phoneSid() ?: return@exclusive Publication.NotSent
        val issued = clock.now()
        val offer = pins.sealDelivery(id, Uuid.random(), phone, session, issued) { eligible(it, phone) }
            ?: return@exclusive Publication.NotSent
        val attempt = Attempt(offer, minOf(issued + 7.days, offer.itmo.expiresAt, session.refreshExpiresAt))
        // Persist before the POST. On cancellation the next instance can learn what happened to these exact bytes.
        if (!pins.replaceAttempt(id, before = null, after = attempt)) return@exclusive Publication.Unknown
        send(id, attempt)
    }

    /** Only an explicit resume can retry the identical saved request, after fresh reads. */
    suspend fun resume(id: Uuid): Publication = exclusive {
        val attempt = pins.attempt(id) ?: return@exclusive Publication.Unknown
        reconcile(id, attempt, retry = true)
    }

    private suspend fun send(id: Uuid, attempt: Attempt): Publication {
        val reply = call {
            if (pins.attempt(id) != attempt || clock.now() >= attempt.retryUntil) null
            else client.sessionDelivery.publishDelivery(id, attempt.offer)
        }
        if (reply?.phase == DeliveryPhase.PENDING && attempt.matches(reply)) return observed(id, attempt, reply)
        return reconcile(id, attempt, retry = false)
    }

    private suspend fun reconcile(id: Uuid, attempt: Attempt, retry: Boolean): Publication {
        val current = read(id) ?: return Publication.Unknown
        val registration = current.registration
        val receipt = current.slot.receipt
        val offer = attempt.offer
        if (registration.pairingId == offer.pairingId && attempt.matches(receipt)) return observed(id, attempt, receipt)
        if (registration.pairingId != offer.pairingId || registration.approvedAt != offer.expectedApprovedAt ||
            receipt.version > offer.expectedVersion || clock.now() >= attempt.retryUntil
        ) {
            pins.replaceAttempt(id, attempt, null)
            return Publication.Superseded
        }
        if (!retry || registration.versionFor(offer.itmo.sid) != offer.expectedVersion) return Publication.Unknown
        val phone = phoneSid() ?: return Publication.Unknown
        if (phone == offer.itmo.sid || !registration.allowsRenewal(phone)) return Publication.Unknown
        return send(id, attempt)
    }

    private fun Attempt.matches(receipt: DeliveryReceipt) =
        receipt.deliveryId == offer.deliveryId && receipt.version == offer.expectedVersion + 1

    private suspend fun observed(id: Uuid, attempt: Attempt, receipt: DeliveryReceipt): Publication {
        pins.replaceAttempt(id, attempt, null)
        return if (scope.current()) Publication.Observed(receipt) else Publication.Unknown
    }

    suspend fun recover(id: Uuid): AgentDeliveryRecovery.Status? = settle(recovery.recover(id))

    suspend fun cancel(pending: AgentDeliveryRecovery.Status): AgentDeliveryRecovery.Status? =
        settle(recovery.cancel(pending))

    private suspend fun settle(status: AgentDeliveryRecovery.Status?): AgentDeliveryRecovery.Status? {
        if (status == null) return null
        val attempt = pins.attempt(status.connectionId)
        if (attempt != null && attempt.offer.pairingId == status.pairingId && attempt.matches(status.receipt)) {
            pins.replaceAttempt(status.connectionId, attempt, null)
        }
        return status.takeIf { scope.current() }
    }

    private class Current(val slot: OwnerDelivery, val registration: Registration)

    private suspend fun read(id: Uuid, awaitingClaim: Boolean = false): Current? {
        if (id == Uuid.NIL) return null
        val slot = call { client.sessionDelivery.ownerDelivery(id) } ?: return null
        val devices = call { client.connections.devices() } ?: return null
        val agent = devices.connections.singleOrNull { it.id == id }
        if (agent == null || agent.revokedAt != null) {
            // Before the first confirmation a missing row can simply be a delayed claim.
            if (!awaitingClaim || agent != null) forget(id)
            return null
        }
        val registration = Registration.forDelivery(id, devices, slot) ?: return null
        return Current(slot, registration)
    }

    private suspend fun eligible(id: Uuid, phone: String) =
        read(id)?.registration?.takeIf { it.allowsRenewal(phone) }

    private suspend fun phoneSid(): String? = call {
        (logins.list().valueOrNull() as? ItmoLogins.Listed)?.ownSid?.takeIf { it.isNotBlank() }
    }

    private suspend fun <T : Any> call(request: suspend () -> T?): T? = backendCall(demo, scope, dispatchers) {
        if (scope.current()) request() else null
    }.valueOrNull()?.takeIf { scope.current() }

    // Do not queue a second sign-in or hold the pin store's lock during a request. Revocation never waits.
    private suspend fun exclusive(block: suspend () -> Publication): Publication {
        if (!publishing.tryLock()) return Publication.Unknown
        return try {
            block()
        } finally {
            publishing.unlock()
        }
    }

    suspend fun forget(id: Uuid) {
        if (scope.current()) pins.forget(id)
    }

    override suspend fun clearSessionData() {
        retired.value = true
        pins.clearSessionData()
    }

    companion object {
        private val unsupported = PairingResult.Failure(PairingError.Unsupported)
        private val widgets = setOf("widgets:sport", "widgets:watch:schedule", "widgets:watch:marks", "widgets:watch:qr")

        private fun PairingRequest.supported() = kind == PairingKind.CONNECT && protocol == 2 &&
            client == ClientType.AGENT && clientId == "itmo-widgets-agent" && !verified && connectionId == null &&
            challengeId != Uuid.NIL && grants.distinctBy { it.id }.size == grants.size &&
            grants.any { it.id == ItmoGrants.REFRESH && it.required } && grants.any { it.id in widgets } &&
            grants.all { it.id == ItmoGrants.REFRESH || it.id in widgets }

        private suspend fun installation(installs: InstallIdPreferences): Uuid? = try {
            Uuid.parseOrNull(installs.installId())?.takeUnless { it == Uuid.NIL }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

        /** Only the dev harness opts in. Both APIs and the origin must belong to the same Backend client. */
        suspend fun create(
            client: BackendClient,
            store: SecureStore,
            installs: InstallIdPreferences,
            sessions: SessionRepository,
            logins: ItmoLoginsRepository,
            demo: DemoMode,
            backend: BackendGate,
            dispatchers: AppDispatchers,
            clock: Clock,
            delivery: AgentPairingPins.Delivery,
            enabled: Boolean = false,
        ): AgentDeliveryPilot? {
            if (!enabled || client.baseUrl.removeSuffix("/") != "https://${AppLinks.DEV_HOST}") return null
            val owner = sessions.state.value as? SessionState.SignedIn ?: return null
            if (owner.demo || (owner.user?.isu ?: 0) <= 0 || demo.isActive() || !backend.mayCallBackend()) return null
            val install = installation(installs) ?: return null
            if (sessions.state.value !== owner) return null
            return AgentDeliveryPilot(
                client, store, installs, sessions, logins, demo, backend, dispatchers, clock, delivery, owner, install,
            )
        }
    }
}
