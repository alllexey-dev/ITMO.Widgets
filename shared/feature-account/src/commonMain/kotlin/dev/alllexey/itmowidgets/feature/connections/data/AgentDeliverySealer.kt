package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.DeliveryOffer
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.BundleItem
import dev.alllexey.itmowidgets.feature.connections.domain.BundleItmo
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.HpkeSender
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One P-256 key per approved QR. The platform returns DER SubjectPublicKeyInfo and DER ECDSA/SHA-256 signatures. */
internal interface AgentDeliverySigner {
    val publicKeySpki: ByteArray

    fun sign(message: ByteArray): ByteArray
}

/** Only the local pin store uses these ports. Neither private bytes nor a restored signer go into a wire DTO. */
internal interface StorableAgentDeliverySigner : AgentDeliverySigner {
    fun forSecureStore(): ByteArray
}

internal interface AgentDeliverySigners {
    fun create(): StorableAgentDeliverySigner
    fun restore(encoded: ByteArray, expectedSpki: ByteArray): AgentDeliverySigner
}

/**
 * Local codec only. Give a fresh signer to each pairing and include [deliverySender] in its v2 bundle.
 * The recipient and identifiers come from that approved pairing, never a new link. The server sees
 * the session reference and grant but neither the credential nor the signature.
 */
@OptIn(ExperimentalAtomicApi::class)
internal class AgentDeliverySealer(private val hpke: HpkeSender, private val signer: AgentDeliverySigner) {
    val deliverySender = BASE64.encode(signer.publicKeySpki.also { check(it.isNotEmpty()) })
    private val bound = AtomicReference<Pairing?>(null)

    fun seal(
        connectionId: Uuid,
        pairingId: Uuid,
        recipientPublicKey: ByteArray,
        deliveryId: Uuid,
        expectedVersion: Long,
        approvedAt: Instant,
        isu: Int,
        issuedAt: Instant,
        phoneSid: String,
        currentAgentSid: String?,
        session: ClientItmoSession,
    ): DeliveryOffer {
        require(connectionId != Uuid.NIL && pairingId != Uuid.NIL && deliveryId != Uuid.NIL)
        require(expectedVersion in 0 until Long.MAX_VALUE && recipientPublicKey.size == 32)
        require(session.isIsolatedAgentLogin(isu, phoneSid, currentAgentSid))

        // The approval is an exact server precondition. Only locally produced times can be rounded down.
        require(approvedAt == approvedAt.micros() && issuedAt >= approvedAt)
        val issued = issuedAt.micros()
        val expires = session.expiresAt.micros()
        val refreshExpires = session.refreshExpiresAt.micros()
        require(expires > issued && expires <= issued + 91.days && refreshExpires > issued)

        val key = recipientPublicKey.copyOf()
        val pairing = Pairing(connectionId, pairingId, isu, BASE64.encode(key))
        // The binding is write-once. A failed CAS can only observe the original pairing.
        require(bound.compareAndSet(null, pairing) || bound.load() == pairing)
        val info = "itmo-widgets agent delivery v1\u0000$connectionId\u0000$pairingId".encodeToByteArray()
        val item = BundleItem(ItmoGrants.REFRESH, session.refreshToken, refreshExpires)
        val payload = Payload(
            v = 1,
            clientId = "itmo-widgets-agent",
            connectionId = connectionId,
            pairingId = pairingId,
            deliveryId = deliveryId,
            version = expectedVersion + 1,
            approvedAt = approvedAt,
            isu = isu,
            issuedAt = issued,
            itmo = BundleItmo(session.sid, expires, listOf(item)),
        )
        val bytes = Json.encodeToString(payload).encodeToByteArray()
        val signature = signer.sign(info + 0.toByte() + bytes)
        check(signature.isNotEmpty())
        val envelope = Envelope(BASE64.encode(bytes), BASE64.encode(signature))
        val sealed = hpke.seal(key, info, Json.encodeToString(envelope).encodeToByteArray())
        return DeliveryOffer(
            deliveryId, pairingId, expectedVersion, approvedAt, ItmoSession(session.sid, expires),
            listOf(ItmoGrants.REFRESH), BASE64.encode(sealed),
        )
    }

    private data class Pairing(val connection: Uuid, val pairing: Uuid, val isu: Int, val recipient: String) {
        override fun toString() = "Pairing(redacted)"
    }

    @Serializable
    private class Payload(
        val v: Int,
        val clientId: String,
        val connectionId: Uuid,
        val pairingId: Uuid,
        val deliveryId: Uuid,
        val version: Long,
        val approvedAt: Instant,
        val isu: Int,
        val issuedAt: Instant,
        val itmo: BundleItmo,
    )

    @Serializable
    private class Envelope(val payload: String, val signature: String)

    private companion object {
        val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        fun Instant.micros(): Instant = Instant.fromEpochSeconds(epochSeconds, nanosecondsOfSecond / 1000 * 1000)
    }
}

private val SID = Regex("[A-Za-z0-9._:-]{1,64}")

internal fun ClientItmoSession.isIsolatedAgentLogin(owner: Int, phoneSid: String, currentAgentSid: String?): Boolean =
    owner > 0 && isu == owner && SID.matches(phoneSid) && SID.matches(sid) && sid != phoneSid &&
        sid != currentAgentSid && refreshToken.isNotBlank() && oidcClient == ItmoGrants.MY_ITMO &&
        others.isEmpty() && identity == null
