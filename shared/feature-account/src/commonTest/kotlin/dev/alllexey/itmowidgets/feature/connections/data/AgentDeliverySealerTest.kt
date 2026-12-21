package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.feature.connections.domain.BundleItem
import dev.alllexey.itmowidgets.feature.connections.domain.BundleItmo
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.ClientRefreshToken
import dev.alllexey.itmowidgets.feature.connections.domain.HpkeSender
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoIdentity
import dev.alllexey.itmowidgets.feature.connections.domain.PairingBundleV2
import dev.alllexey.itmowidgets.feature.connections.domain.PairingKind
import dev.alllexey.itmowidgets.feature.connections.domain.PairingSealer
import dev.alllexey.itmowidgets.feature.connections.domain.PairingVectors
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AgentDeliverySealerTest {
    private val encoding = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val connection = Uuid.random()
    private val pairing = Uuid.random()
    private val delivery = Uuid.random()
    private val approved = Instant.parse("2026-10-12T10:00:00.123456Z")
    private val issued = approved + 1.days
    private val expires = issued + 30.days
    private val refreshExpires = issued + 20.days
    private val recipient = ByteArray(32) { it.toByte() }
    private val signature = ByteArray(70) { (it + 64).toByte() }
    private val ciphertext = ByteArray(64) { (it + 192).toByte() }
    private var signed: ByteArray? = null
    private var context: ByteArray? = null
    private var plaintext: ByteArray? = null
    private val signer = object : AgentDeliverySigner {
        override val publicKeySpki = ByteArray(91) { (it + 128).toByte() }
        override fun sign(message: ByteArray) = signature.also { signed = message.copyOf() }
    }
    private val hpke = HpkeSender { key, info, message ->
        assertTrue(key.contentEquals(recipient))
        context = info.copyOf()
        plaintext = message.copyOf()
        ciphertext
    }
    private val sealer = AgentDeliverySealer(hpke, signer)

    private fun session(
        isu: Int = 100001,
        sid: String = "fresh",
        until: Instant = expires,
        refreshUntil: Instant = refreshExpires,
        token: String = "synthetic",
        client: String = ItmoGrants.MY_ITMO,
        identity: ItmoIdentity? = null,
        others: List<ClientRefreshToken> = emptyList(),
    ) = ClientItmoSession(isu, sid, until, token, refreshUntil, identity, client, others)

    private fun seal(
        login: ClientItmoSession = session(),
        connectionId: Uuid = connection,
        pairingId: Uuid = pairing,
        key: ByteArray = recipient,
        deliveryId: Uuid = delivery,
        version: Long = 3,
        approval: Instant = approved,
        issue: Instant = issued,
        owner: Int = 100001,
        phone: String = "phone",
    ) = sealer.seal(
        connectionId, pairingId, key, deliveryId, version, approval, owner, issue, phone, "active-agent", login,
    )

    @Test
    fun signsTheExactUtf8PayloadAndSealsOnlyTheSignedEnvelope() {
        val offer = seal(
            session(until = expires + 999.nanoseconds, refreshUntil = refreshExpires + 999.nanoseconds),
            issue = issued + 999.nanoseconds,
        )
        val info = "itmo-widgets agent delivery v1\u0000$connection\u0000$pairing".encodeToByteArray()
        assertTrue(info.contentEquals(context))
        val envelope = Json.parseToJsonElement(checkNotNull(plaintext).decodeToString()).jsonObject
        assertEquals(setOf("payload", "signature"), envelope.keys)
        val encoded = envelope.getValue("payload").jsonPrimitive.content
        val payload = encoding.decode(encoded)
        assertTrue(encoding.encode(payload) == encoded)
        assertTrue(envelope.getValue("signature").jsonPrimitive.content == encoding.encode(signature))
        assertTrue((info + byteArrayOf(0) + payload).contentEquals(signed))

        val body = Json.parseToJsonElement(payload.decodeToString()).jsonObject
        assertEquals(
            setOf(
                "v", "clientId", "connectionId", "pairingId", "deliveryId", "version",
                "approvedAt", "isu", "issuedAt", "itmo",
            ),
            body.keys,
        )
        assertEquals("1", body.getValue("v").toString())
        assertEquals("itmo-widgets-agent", body.getValue("clientId").jsonPrimitive.content)
        assertEquals(connection.toHexDashString(), body.getValue("connectionId").jsonPrimitive.content)
        assertEquals(offer.pairingId.toHexDashString(), body.getValue("pairingId").jsonPrimitive.content)
        assertEquals(offer.deliveryId.toHexDashString(), body.getValue("deliveryId").jsonPrimitive.content)
        assertEquals("4", body.getValue("version").toString())
        assertEquals(approved.toString(), body.getValue("approvedAt").jsonPrimitive.content)
        assertEquals("100001", body.getValue("isu").toString())
        assertEquals(issued.toString(), body.getValue("issuedAt").jsonPrimitive.content)
        val itmo = body.getValue("itmo").jsonObject
        assertEquals(setOf("sid", "expiresAt", "items"), itmo.keys)
        assertTrue(itmo.getValue("sid").jsonPrimitive.content == offer.itmo.sid)
        assertEquals(expires.toString(), itmo.getValue("expiresAt").jsonPrimitive.content)
        val item = itmo.getValue("items").jsonArray.single().jsonObject
        assertEquals(setOf("grant", "value", "expiresAt"), item.keys)
        assertEquals(ItmoGrants.REFRESH, item.getValue("grant").jsonPrimitive.content)
        assertTrue(item.getValue("value").jsonPrimitive.content == "synthetic")
        assertEquals(refreshExpires.toString(), item.getValue("expiresAt").jsonPrimitive.content)
        assertEquals(pairing, offer.pairingId)
        assertEquals(delivery, offer.deliveryId)
        assertEquals(3L, offer.expectedVersion)
        assertEquals(approved, offer.expectedApprovedAt)
        assertTrue(offer.itmo.sid == "fresh")
        assertEquals(expires, offer.itmo.expiresAt)
        assertEquals(listOf(ItmoGrants.REFRESH), offer.itmoGrants)
        assertTrue(offer.sealedBlob == encoding.encode(ciphertext))
        assertFalse(offer.toString().contains(offer.sealedBlob))
    }

    @Test
    fun theOptInQrCarriesOnlyTheSenderPublicKeyAndOrdinaryV2BytesStayUnchanged() {
        val link = PairingVectors.link()
        val recording = PairingSealer(HpkeSender { _, _, message -> plaintext = message; ciphertext })
        recording.sealBundle(link, PairingVectors.BUNDLE_V2)
        assertTrue(checkNotNull(plaintext).contentEquals(PairingVectors.BUNDLE_V2_JSON.encodeToByteArray()))
        val login = session()
        val bundle = PairingBundleV2(
            challengeId = pairing, kind = PairingKind.CONNECT, clientId = "itmo-widgets-agent",
            isu = login.isu, issuedAt = issued,
            itmo = BundleItmo(
                login.sid, expires, listOf(BundleItem(ItmoGrants.REFRESH, login.refreshToken, refreshExpires)),
            ),
            deliverySender = sealer.deliverySender,
        )
        recording.sealBundle(link, bundle)
        val body = Json.parseToJsonElement(checkNotNull(plaintext).decodeToString()).jsonObject
        assertTrue(body.getValue("deliverySender").jsonPrimitive.content == encoding.encode(signer.publicKeySpki))
        assertFalse(bundle.toString().contains(sealer.deliverySender))
    }

    @Test
    fun thePhoneTheCurrentAgentAndOtherAccountsCanNeverBecomeOffers() {
        for (invalid in listOf(
            session(sid = "phone"), session(sid = "active-agent"), session(isu = 100002), session(sid = ""),
            session(token = " "), session(client = ItmoGrants.MY_ITMO_DEV),
            session(identity = ItmoIdentity("synthetic", expires)),
            session(others = listOf(ClientRefreshToken(ItmoGrants.MY_ITMO_DEV, "synthetic", expires))),
        )) {
            assertFailsWith<IllegalArgumentException> { seal(invalid) }
        }
        assertFailsWith<IllegalArgumentException> { seal(phone = "") }
        assertTrue(signed == null && plaintext == null)
    }

    @Test
    fun malformedMetadataAndAnExpiredLoginAreRejectedBeforeSigning() {
        assertFailsWith<IllegalArgumentException> { seal(connectionId = Uuid.NIL) }
        assertFailsWith<IllegalArgumentException> { seal(pairingId = Uuid.NIL) }
        assertFailsWith<IllegalArgumentException> { seal(deliveryId = Uuid.NIL) }
        assertFailsWith<IllegalArgumentException> { seal(key = ByteArray(31)) }
        assertFailsWith<IllegalArgumentException> { seal(version = -1) }
        assertFailsWith<IllegalArgumentException> { seal(version = Long.MAX_VALUE) }
        assertFailsWith<IllegalArgumentException> { seal(approval = approved + 1.nanoseconds) }
        assertFailsWith<IllegalArgumentException> { seal(issue = approved - 1.days) }
        assertFailsWith<IllegalArgumentException> { seal(session(until = issued)) }
        assertFailsWith<IllegalArgumentException> { seal(session(until = issued + 92.days)) }
        assertFailsWith<IllegalArgumentException> { seal(session(refreshUntil = issued)) }
        assertTrue(signed == null && plaintext == null)
    }

    @Test
    fun aSenderCanRenewTheSamePairButCannotChangeTheOwnerOrRecipient() {
        seal(version = 0)
        seal(version = 1, deliveryId = Uuid.random(), approval = issued)
        assertFailsWith<IllegalArgumentException> { seal(connectionId = Uuid.random()) }
        assertFailsWith<IllegalArgumentException> { seal(pairingId = Uuid.random()) }
        assertFailsWith<IllegalArgumentException> { seal(key = ByteArray(32) { 1 }) }
        assertFailsWith<IllegalArgumentException> { seal(session(isu = 100002), owner = 100002) }
    }
}
