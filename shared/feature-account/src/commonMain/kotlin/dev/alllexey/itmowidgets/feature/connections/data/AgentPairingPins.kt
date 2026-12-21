package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ClientDeployment
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.DeliveryOffer
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.client.connections.UserDevices
import dev.alllexey.itmowidgets.core.connections.PairLink
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.navigation.AppLinks
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.core.storage.InstallIdPreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.feature.connections.domain.BundleItem
import dev.alllexey.itmowidgets.feature.connections.domain.BundleItmo
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.ClientType
import dev.alllexey.itmowidgets.feature.connections.domain.HpkeSender
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoSessionRef
import dev.alllexey.itmowidgets.feature.connections.domain.PairingApproval
import dev.alllexey.itmowidgets.feature.connections.domain.PairingBundleV2
import dev.alllexey.itmowidgets.feature.connections.domain.PairingCrypto
import dev.alllexey.itmowidgets.feature.connections.domain.PairingError
import dev.alllexey.itmowidgets.feature.connections.domain.PairingKind
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRepository
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRequest
import dev.alllexey.itmowidgets.feature.connections.domain.PairingResult
import dev.alllexey.itmowidgets.feature.connections.domain.PairingSealer
import kotlin.io.encoding.Base64
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Optional decorator of the existing QR flow, not installed in DI. Use one instance per phone.
 * Only the verified QR supplies the key. A fresh registration supplies identifiers, never a key.
 * A failed pin must not turn an approved pairing into a failed one or repeat the approval.
 */
internal class AgentPairingPins(
    private val store: SecureStore,
    private val installs: InstallIdPreferences,
    private val users: CurrentUserProvider,
    private val host: String,
    private val pairing: PairingRepositoryImpl,
    private val backend: BackendGate,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
    private val delivery: Delivery? = null,
) : PairingRepository, SessionDataCleaner {

    class Delivery(val hpke: HpkeSender, val signers: AgentDeliverySigners)

    /** From a fresh devices response and the registration for this exact connection. Offline agents are allowed. */
    class Registration private constructor(
        connection: ConnectionInfo,
        pairingId: Uuid,
        slot: OwnerDelivery?,
        private val occupied: Set<String>,
    ) {
        constructor(connection: ConnectionInfo, pairingId: Uuid) : this(connection, pairingId, null, emptySet())

        val connectionId = connection.id
        val approvedAt = connection.approvedAt
        val activeSid = connection.itmo?.sid
        private val version = slot?.receipt?.version?.takeIf {
            slot.cleanup == null && slot.receipt.phase != DeliveryPhase.PENDING && !activeSid.isNullOrBlank() &&
                connection.itmoGrants == listOf(ItmoGrants.REFRESH)
        }
        val pairingId = pairingId.takeIf {
            val app = connection.app
            it != Uuid.NIL && connection.revokedAt == null && connection.client == ConnectionClient.AGENT &&
                connection.clientId == AGENT && app?.id == AGENT &&
                app.deployment == ClientDeployment.SELF_HOSTED && !app.verified
        }

        fun versionFor(sid: String): Long? = version?.takeUnless { sid in occupied }

        fun allowsRenewal(phoneSid: String): Boolean = pairingId != null && version != null && activeSid != phoneSid

        companion object {
            /** A registration alone cannot authorize an offer. Check every client and install in the fresh list. */
            fun forDelivery(id: Uuid, devices: UserDevices, slot: OwnerDelivery): Registration? {
                val connection = devices.connections.singleOrNull { it.id == id } ?: return null
                return Registration(connection, slot.pairingId, slot, devices.occupied())
            }
        }
    }

    private val lock = Mutex()
    private var epoch = Any()
    private var preview: Preview? = null
    private var pending: Pending? = null
    private var blocked = false

    @Serializable
    private data class Owner(val isu: Int, val install: Uuid, val host: String) {
        override fun toString() = "Owner(redacted)"
    }

    @Serializable
    private class Entry(
        val connectionId: Uuid,
        val pairingId: Uuid,
        val publicKey: String,
        val sender: StoredSender? = null,
        val attempt: Attempt? = null,
    )

    /** The exact sealed request, never the isolated login. Forget it with the pin or on reading its receipt. */
    @Serializable
    data class Attempt(val offer: DeliveryOffer, val retryUntil: Instant) {
        override fun toString() = "Attempt(redacted)"
    }

    /** A local SecureStore field only. It is absent from old pins and from every wire model. */
    @Serializable
    private class StoredSender(val version: Int, val spki: String, val record: String) {
        override fun toString() = "StoredSender(redacted)"
    }

    @Serializable
    private class File(val owner: Owner, val entries: List<Entry>)

    private class Preview(
        val owner: Owner, val request: PairingRequest, val publicKey: String, val commitment: ByteArray,
    ) {
        var senderSubmitted = false
    }

    private class Pending(val owner: Owner, val entry: Entry, val sender: PendingSender?)

    private class PendingSender(private val signer: StorableAgentDeliverySigner, val approvedSid: String) {
        val spki = BASE64.encode(signer.publicKeySpki.also { check(it.isNotEmpty()) })

        fun stored(): StoredSender {
            val encoded = signer.forSecureStore()
            return try {
                check(encoded.isNotEmpty())
                StoredSender(1, spki, BASE64.encode(encoded))
            } finally {
                encoded.fill(0)
            }
        }
    }

    override suspend fun open(link: PairLink): PairingResult<PairingRequest> {
        if (link.host != host) return PairingResult.Failure(PairingError.LinkMismatch)
        // PairLink contains mutable arrays. Freeze before any suspension and never expose this copy.
        val scanned = PairLink.parse(link.toUrl()) ?: return PairingResult.Failure(PairingError.LinkMismatch)
        val start = lock.withLock {
            invalidate()
            epoch to owner()
        }
        val result = pairing.open(scanned, requireSelfHosted = delivery != null)
        val opened = (result as? PairingResult.Success)?.value ?: return result
        val initialOwner = start.second ?: return result
        if (opened.protocol != 2 || opened.client != ClientType.AGENT || opened.clientId != AGENT || opened.verified ||
            opened.challengeId == Uuid.NIL || (opened.kind == PairingKind.RENEW) != (opened.connectionId != null) ||
            opened.connectionId == Uuid.NIL || opened.grants.none { it.id == ItmoGrants.REFRESH }
        ) return result
        lock.withLock {
            if (epoch === start.first && owner() == initialOwner) {
                preview = Preview(
                    initialOwner, opened, BASE64.encode(scanned.publicKey),
                    PairingCrypto.keyCommitment(scanned.publicKey, scanned.secret),
                )
            }
        }
        return result
    }

    override suspend fun approve(request: PairingRequest, approval: PairingApproval): PairingResult<Uuid> =
        submit(request, approval, capture(request), null)

    /** Dev pilot only. The signer kept for confirmation is the one whose SPKI went into this exact approval. */
    suspend fun approveWithSender(
        request: PairingRequest,
        link: PairLink,
        granted: List<String>,
        phoneSid: String,
        session: ClientItmoSession,
        issuedAt: Instant,
        devices: UserDevices,
    ): PairingResult<Uuid> {
        val unsupported = PairingResult.Failure(PairingError.Unsupported)
        val pilot = delivery?.takeIf { host == AppLinks.DEV_HOST } ?: return unsupported
        val scanned = PairLink.parse(link.toUrl()) ?: return PairingResult.Failure(PairingError.LinkMismatch)
        val selected = granted.toList()
        val captured = capture(request) ?: return unsupported
        if (scanned.host != host ||
            !PairingCrypto.keyCommitment(scanned.publicKey, scanned.secret).contentEquals(captured.commitment)
        ) return PairingResult.Failure(PairingError.LinkMismatch)
        if (!session.isIsolatedAgentLogin(captured.owner.isu, phoneSid, null) || session.sid in devices.occupied() ||
            session.expiresAt <= issuedAt || session.refreshExpiresAt <= issuedAt ||
            selected.distinct().size != selected.size ||
            selected.filter(ItmoGrants::isItmo) != listOf(ItmoGrants.REFRESH) ||
            selected.any { id -> request.grants.none { it.id == id } } ||
            request.grants.any { it.required && it.id !in selected }
        ) return unsupported
        val (sender, sealed) = local {
            val sender = PendingSender(pilot.signers.create(), session.sid)
            val item = BundleItem(ItmoGrants.REFRESH, session.refreshToken, session.refreshExpiresAt)
            val bundle = PairingBundleV2(
                challengeId = request.challengeId, kind = request.kind, clientId = AGENT, isu = captured.owner.isu,
                issuedAt = issuedAt, itmo = BundleItmo(session.sid, session.expiresAt, listOf(item)),
                deliverySender = sender.spki,
            )
            sender to PairingSealer(pilot.hpke).sealBundle(scanned, bundle)
        } ?: return unsupported
        // A second approval of this challenge could acknowledge the first bundle but retain a different signer.
        lock.withLock {
            if (preview !== captured || captured.senderSubmitted || owner() != captured.owner) return unsupported
            captured.senderSubmitted = true
        }
        val approval = PairingApproval(sealed, null, ItmoSessionRef(session.sid, session.expiresAt), selected)
        return submit(request, approval, captured, sender)
    }

    private suspend fun capture(request: PairingRequest) = lock.withLock {
        preview?.takeIf { !it.senderSubmitted && it.request === request && owner() == it.owner }
    }

    private suspend fun submit(
        request: PairingRequest,
        approval: PairingApproval,
        captured: Preview?,
        sender: PendingSender?,
    ): PairingResult<Uuid> {
        val result = pairing.approve(request, approval)
        val id = (result as? PairingResult.Success)?.value ?: return result
        if (captured == null || id == Uuid.NIL || request.connectionId != null && id != request.connectionId) return result
        lock.withLock {
            if (preview !== captured || owner() != captured.owner) return result
            invalidate()
            val entries = read(captured.owner) ?: return result
            val retained = entries.filterNot { it.connectionId == id || it.pairingId == request.challengeId }
            if (retained.size != entries.size && !save(captured.owner, retained)) return result
            if (entries.any { it.pairingId == request.challengeId } || approval.session == null ||
                approval.sealedBundle.isNullOrBlank() || ItmoGrants.REFRESH !in approval.granted.orEmpty()
            ) return result
            pending = Pending(captured.owner, Entry(id, request.challengeId, captured.publicKey), sender)
        }
        return result
    }

    /** Null from [confirm] means no fresh answer. Never hold the storage lock across a remote call. */
    suspend fun pin(confirm: suspend (Uuid) -> Registration?): Boolean {
        val candidate = lock.withLock {
            pending?.takeIf { owner() == it.owner }
        } ?: return false
        val entry = candidate.entry
        val registration = fresh(entry.connectionId, confirm) ?: return false
        return lock.withLock {
            if (pending !== candidate || owner() != candidate.owner) return false
            invalidate()
            if (registration.connectionId != entry.connectionId || registration.pairingId != entry.pairingId) return false
            if (candidate.sender != null && candidate.sender.approvedSid != registration.activeSid) return false
            val entries = read(candidate.owner) ?: return false
            if (entries.any { it.connectionId == entry.connectionId || it.pairingId == entry.pairingId }) return false
            val stored = candidate.sender?.let { local(it::stored) ?: return false }
            if (owner() != candidate.owner) return false
            val pinned = Entry(entry.connectionId, entry.pairingId, entry.publicKey, stored)
            save(candidate.owner, entries + pinned) && owner() == candidate.owner
        }
    }

    /** No offline fallback. A missing response does not erase a valid pin. */
    suspend fun key(connectionId: Uuid, confirm: suspend (Uuid) -> Registration?): ByteArray? =
        registered(connectionId, confirm) { entry, _, _ -> BASE64.decode(entry.publicKey) }

    /** Before asking for a login, check that this installation can still restore the paired signer. */
    suspend fun ready(connectionId: Uuid, confirm: suspend (Uuid) -> Registration?): Boolean =
        registered(connectionId, confirm) { entry, _, _ -> sealer(entry) != null } == true

    private suspend fun sealer(entry: Entry): AgentDeliverySealer? {
        val pilot = delivery?.takeIf { host == AppLinks.DEV_HOST && entry.attempt == null } ?: return null
        val stored = entry.sender?.takeIf { it.version == 1 } ?: return null
        return local {
            val encoded = BASE64.decode(stored.record)
            val signer = try {
                pilot.signers.restore(encoded, BASE64.decode(stored.spki))
            } finally {
                encoded.fill(0)
            }
            AgentDeliverySealer(pilot.hpke, signer).also { require(it.deliverySender == stored.spki) }
        }
    }

    /** Never return a signing capability. Every offer requires the current registration, login and approval. */
    suspend fun sealDelivery(
        connectionId: Uuid,
        deliveryId: Uuid,
        phoneSid: String,
        session: ClientItmoSession,
        issuedAt: Instant,
        confirm: suspend (Uuid) -> Registration?,
    ): DeliveryOffer? {
        if (delivery == null || host != AppLinks.DEV_HOST) return null
        return registered(connectionId, confirm) { entry, owner, registration ->
            val version = registration.versionFor(session.sid) ?: return@registered null
            if (!session.isIsolatedAgentLogin(owner.isu, phoneSid, registration.activeSid)) return@registered null
            val sealer = sealer(entry) ?: return@registered null
            local {
                sealer.seal(
                    entry.connectionId, entry.pairingId, BASE64.decode(entry.publicKey), deliveryId, version,
                    registration.approvedAt, owner.isu, issuedAt, phoneSid, registration.activeSid, session,
                )
            }
        }
    }

    suspend fun attempt(id: Uuid): Attempt? = lock.withLock {
        if (delivery == null || host != AppLinks.DEV_HOST) return null
        val account = owner() ?: return null
        read(account)?.singleOrNull { it.connectionId == id }?.attempt?.takeIf { owner() == account }
    }

    /** Compare and replace only this pairing's attempt. A stale reply cannot remove a newer request. */
    suspend fun replaceAttempt(id: Uuid, before: Attempt?, after: Attempt?): Boolean = lock.withLock {
        if (delivery == null || host != AppLinks.DEV_HOST || before != null && after != null) return false
        val candidate = after ?: before ?: return false
        val account = owner() ?: return false
        val entries = read(account) ?: return false
        val entry = entries.singleOrNull { it.connectionId == id } ?: return false
        if (entry.attempt != before || entry.sender == null || entry.pairingId != candidate.offer.pairingId) return false
        val next = Entry(id, entry.pairingId, entry.publicKey, entry.sender, after)
        owner() == account && save(account, entries - entry + next) && owner() == account
    }

    private suspend fun <T> registered(
        connectionId: Uuid,
        confirm: suspend (Uuid) -> Registration?,
        use: suspend (Entry, Owner, Registration) -> T?,
    ): T? {
        val start = lock.withLock { epoch to (owner() ?: return null) }
        val registration = fresh(connectionId, confirm) ?: return null
        return lock.withLock {
            if (epoch !== start.first || owner() != start.second || registration.connectionId != connectionId) return null
            val entries = read(start.second) ?: return null
            val pinned = entries.singleOrNull { it.connectionId == connectionId } ?: return null
            if (registration.pairingId != pinned.pairingId) {
                save(start.second, entries - pinned)
                return null
            }
            if (owner() != start.second) return null
            use(pinned, start.second, registration)?.takeIf { owner() == start.second }
        }
    }

    private suspend fun <T> local(block: () -> T): T? = try {
        withContext(dispatchers.io) { block() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Never propagate key import, signing or decoding diagnostics to the caller.
        null
    }

    private suspend fun fresh(id: Uuid, confirm: suspend (Uuid) -> Registration?): Registration? = try {
        confirm(id)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** Also call on a confirmed revocation or disappearance from the owner's complete devices list. */
    suspend fun forget(connectionId: Uuid) = lock.withLock {
        invalidate()
        val owner = owner() ?: return@withLock erase()
        val entries = read(owner) ?: return@withLock erase()
        val retained = entries.filterNot { it.connectionId == connectionId }
        if (entries.size != retained.size && !save(owner, retained)) erase()
    }

    override suspend fun clearSessionData() = lock.withLock {
        invalidate()
        erase()
    }

    private suspend fun erase() {
        blocked = true
        try {
            withContext(dispatchers.io) { store.delete(NAME) }
            blocked = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed cleanup must not make an old pin usable, or expose a platform exception.
            error("Could not clear agent pairing keys")
        }
    }

    private fun invalidate() {
        epoch = Any()
        preview = null
        pending = null
    }

    private suspend fun owner(): Owner? {
        if (blocked || host != AppLinks.PROD_HOST && host != AppLinks.DEV_HOST || demo.isActive() || !backend.mayCallBackend()) return null
        return try {
            val isu = users.getCurrentUser()?.isu?.takeIf { it > 0 } ?: return null
            val install = Uuid.parseOrNull(installs.installId())?.takeUnless { it == Uuid.NIL } ?: return null
            Owner(isu, install, host)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A local preferences failure must not change the result of an approved pairing.
            null
        }
    }

    private suspend fun read(owner: Owner): List<Entry>? = withContext(dispatchers.io) {
        val raw = try {
            store.read(NAME) ?: return@withContext emptyList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return@withContext null
        }
        val file = try {
            Json.decodeFromString<File>(raw)
        } catch (_: IllegalArgumentException) {
            null
        }
        if (file == null || file.owner != owner || !valid(file.entries)) {
            // Keychain can outlive an installation; never adopt its pin on a new install.
            try {
                store.delete(NAME)
                emptyList()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                blocked = true
                null
            }
        } else file.entries
    }

    private fun valid(entries: List<Entry>): Boolean = try {
        entries.size <= 5 && entries.distinctBy { it.connectionId }.size == entries.size &&
            entries.distinctBy { it.pairingId }.size == entries.size && entries.all {
                val offer = it.attempt?.offer
                it.connectionId != Uuid.NIL && it.pairingId != Uuid.NIL && BASE64.decode(it.publicKey).size == 32 &&
                    (offer == null || it.sender != null && offer.pairingId == it.pairingId &&
                        offer.itmoGrants == listOf(ItmoGrants.REFRESH) && offer.expectedVersion < Long.MAX_VALUE)
            }
    } catch (_: IllegalArgumentException) {
        false
    }

    private suspend fun save(owner: Owner, entries: List<Entry>): Boolean {
        if (!valid(entries)) return false
        blocked = true
        return try {
            withContext(dispatchers.io) {
                if (entries.isEmpty()) store.delete(NAME)
                else store.write(NAME, Json.encodeToString(File(owner, entries)))
            }
            blocked = false
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private companion object {
        const val NAME = "agent-pairing-pins-v1.enc"
        const val AGENT = "itmo-widgets-agent"
        val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}

private fun UserDevices.occupied(): Set<String> = buildSet {
    connections.mapNotNullTo(this) { it.itmo?.sid }
    installs.mapNotNullTo(this) { it.sid }
}
