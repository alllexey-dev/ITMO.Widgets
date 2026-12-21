package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.AccessTokenSource
import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.ApprovedPairing
import dev.alllexey.itmowidgets.client.connections.ClientAppInfo
import dev.alllexey.itmowidgets.client.connections.ClientDeployment
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.DeliveryOffer
import dev.alllexey.itmowidgets.client.connections.DeliveryPhase
import dev.alllexey.itmowidgets.client.connections.DeliveryReceipt
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.client.connections.ItmoStatus
import dev.alllexey.itmowidgets.client.connections.OwnerDelivery
import dev.alllexey.itmowidgets.client.connections.PairingGrant
import dev.alllexey.itmowidgets.client.connections.PairingKind
import dev.alllexey.itmowidgets.client.connections.PairingPreview
import dev.alllexey.itmowidgets.client.connections.UserDevices
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.navigation.AppLinks
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.storage.InstallIdPreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.InMemorySecureStore
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import dev.alllexey.itmowidgets.feature.connections.domain.HpkeSender
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.feature.connections.domain.PairingCrypto
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRequest
import dev.alllexey.itmowidgets.feature.connections.domain.PairingResult
import dev.alllexey.itmowidgets.feature.connections.domain.PairingVectors
import dev.alllexey.itmowidgets.feature.connections.presentation.FakeItmoLogins
import dev.alllexey.itmowidgets.testkit.FakeClock
import dev.alllexey.itmowidgets.testkit.bodyText
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.http.HttpMethod
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/** The real phone API over an in-memory engine. The signer, sealed bytes and all logins are fixtures. */
class AgentDeliveryPilotTest {
    private val worker = StandardTestDispatcher()
    private val io = AppDispatchers(worker, worker, worker)
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(true, demo)
    private val wire = Json { explicitNulls = false }
    private val owner = SessionState.SignedIn(CurrentUser(100001, null, null))
    private val sessions = FakeSessionRepository(owner)
    private val logins = FakeItmoLogins(AppResult.Success(ItmoLogins.Listed(emptyList(), "phone")))
    private val installs = InstallIdPreferences(InMemoryPreferencesDataStore())
    private val secure = InMemorySecureStore()
    private val now = Instant.parse("2026-10-12T09:00:00Z")
    private val clock = FakeClock(now)
    private val qr = PairingVectors.link()
    private val challenge = PairingVectors.CHALLENGE_ID
    private val id = Uuid.random()
    private val app = ClientAppInfo("itmo-widgets-agent", "Agent", deployment = ClientDeployment.SELF_HOSTED)
    private val grants = listOf("widgets:sport", ItmoGrants.REFRESH)
    private var preview = PairingPreview(
        challenge, PairingKind.CONNECT, ConnectionClient.AGENT, "Agent", null, null, emptyList(),
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(PairingCrypto.keyCommitment(qr.publicKey, qr.secret)),
        null, now + 1.days, protocol = 2, app = app,
        grants = listOf(PairingGrant("widgets:sport", false), PairingGrant(ItmoGrants.REFRESH, true)),
    )
    private val initial = ItmoSession("first", now + 60.days)
    private var agent = ConnectionInfo(
        id, ConnectionClient.AGENT, "Agent", null, null, emptyList(), now, now, null, false,
        initial, ItmoStatus.OK, null, app.id, app, listOf(ItmoGrants.REFRESH),
    )
    private var slot = OwnerDelivery(challenge, DeliveryReceipt(null, 0, DeliveryPhase.EMPTY), null)
    private var paired = false
    private var registered = false
    private var requests = 0
    private var seals = 0
    private val approvals = mutableListOf<ApprovePairingRequest>()
    private val posts = mutableListOf<String>()
    private var beforeDevicesReply: suspend () -> Unit = {}
    private var afterReceiptRead: suspend () -> Unit = {}
    private var onPublish: suspend (DeliveryOffer) -> DeliveryReceipt = { commit(it) }
    private var claimClosed = 0

    private val codec = AgentPairingPins.Delivery(
        HpkeSender { _, _, _ ->
            seals++
            ByteArray(72) { seals.toByte() }
        },
        object : AgentDeliverySigners {
            override fun create() = Signer
            override fun restore(encoded: ByteArray, expectedSpki: ByteArray) = Signer
        },
    )

    private object Signer : StorableAgentDeliverySigner {
        override val publicKeySpki = byteArrayOf(2)
        override fun sign(message: ByteArray) = byteArrayOf(3)
        override fun forSecureStore() = byteArrayOf(4)
    }

    private val engine = MockEngine(MockEngineConfig().apply {
        dispatcher = worker
        addHandler { request ->
            requests++
            assertEquals(AppLinks.DEV_HOST, request.url.host)
            val root = "/api/users/me"
            val path = "$root/connections/$id/itmo-delivery"
            val body = request.bodyText()
            assertFalse("fixture-only" in body)
            val data = when (request.url.encodedPath) {
                "$root/pair/${qr.code}/open" -> Json.encodeToString(preview)
                "$root/pair/$challenge/approve" -> {
                    approvals += wire.decodeFromString<ApprovePairingRequest>(body)
                    paired = true
                    Json.encodeToString(ApprovedPairing(id))
                }
                "$root/devices" -> {
                    beforeDevicesReply()
                    Json.encodeToString(UserDevices(if (paired) listOf(agent) else emptyList(), emptyList()))
                }
                path -> if (request.method == HttpMethod.Get) {
                    check(registered)
                    Json.encodeToString(slot).also { afterReceiptRead() }
                } else {
                    assertEquals(HttpMethod.Post, request.method)
                    posts += body
                    Json.encodeToString(onPublish(Json.decodeFromString<DeliveryOffer>(body)))
                }
                "$path/cancel" -> {
                    assertTrue(slot.receipt.deliveryId.toString() in body)
                    slot = slot.copy(receipt = slot.receipt.copy(phase = DeliveryPhase.CANCELLED), cleanup = posted().itmo)
                    "{}"
                }
                "$path/closed" -> {
                    assertEquals(listOf(slot.cleanup?.sid), logins.ended.last())
                    slot = slot.copy(cleanup = null)
                    claimClosed++
                    "{}"
                }
                else -> fail("Unexpected route")
            }
            respondJson("""{"success":true,"data":$data,"error":null}""")
        }
    })

    @AfterTest fun close() = engine.close()

    private fun login(sid: String) = ClientItmoSession(100001, sid, now + 60.days, "fixture-only", now + 30.days)
    private fun posted() = Json.decodeFromString<DeliveryOffer>(posts.last())

    private fun commit(offer: DeliveryOffer): DeliveryReceipt {
        assertEquals(slot.pairingId, offer.pairingId)
        assertEquals(slot.receipt.version, offer.expectedVersion)
        assertEquals(agent.approvedAt, offer.expectedApprovedAt)
        assertEquals(listOf(ItmoGrants.REFRESH), offer.itmoGrants)
        slot = slot.copy(receipt = DeliveryReceipt(offer.deliveryId, offer.expectedVersion + 1, DeliveryPhase.PENDING))
        return slot.receipt
    }

    private fun acknowledge() {
        slot = slot.copy(receipt = slot.receipt.copy(phase = DeliveryPhase.ACKED), cleanup = initial)
        agent = agent.copy(itmo = posted().itmo)
    }

    private suspend fun pilot(
        origin: String = "https://${AppLinks.DEV_HOST}",
        store: SecureStore = secure,
        enabled: Boolean = true,
    ) = AgentDeliveryPilot.create(
        BackendClient(origin, AccessTokenSource { "synthetic" }, engine),
        store, installs, sessions, logins, demo, gate, io, clock, codec, enabled,
    )

    private suspend fun enroll(): AgentDeliveryPilot {
        val subject = assertNotNull(pilot())
        val request = assertIs<PairingResult.Success<PairingRequest>>(subject.open(qr)).value
        assertEquals(PairingResult.Success(id), subject.approve(request, qr, grants, login("first")))
        assertEquals(grants, approvals.single().granted)
        assertFalse(subject.pin(id))
        assertTrue(secure.values.isEmpty())
        registered = true
        assertTrue(subject.pin(id))
        return subject
    }

    @Test fun onlyAnExplicitDevOwnerCanStartThePilot() = runTest(worker) {
        val dev = BackendClient("https://${AppLinks.DEV_HOST}", AccessTokenSource { "synthetic" }, engine)
        assertNull(AgentDeliveryPilot.create(dev, secure, installs, sessions, logins, demo, gate, io, clock, codec))
        assertNull(pilot(enabled = false))
        for (host in listOf(AppLinks.PROD_HOST, "${AppLinks.DEV_HOST}.example", "${AppLinks.DEV_HOST}/api")) {
            assertNull(pilot(origin = "https://$host"))
        }
        assertNull(pilot(origin = "http://${AppLinks.DEV_HOST}"))
        demo.active.value = true
        assertNull(pilot())
        demo.active.value = false
        gate.optedIn.value = false
        assertNull(pilot())
        gate.optedIn.value = true
        sessions.signOut()
        assertNull(pilot())
        assertEquals(0, requests)
    }

    @Test fun pairingRefusesOtherClientsRenewalsAndUnsupportedGrants() = runTest(worker) {
        val original = preview
        val subject = assertNotNull(pilot())
        for (invalid in listOf(
            original.copy(kind = PairingKind.RENEW, connectionId = id),
            original.copy(client = ConnectionClient.MCP),
            original.copy(app = app.copy(deployment = ClientDeployment.HOSTED)),
            original.copy(app = app.copy(id = "other")),
            original.copy(grants = original.grants.orEmpty() + PairingGrant(ItmoGrants.SSO, false)),
            original.copy(grants = original.grants.orEmpty() + PairingGrant("widgets:watch:bars", false)),
        )) {
            preview = invalid
            assertIs<PairingResult.Failure>(subject.open(qr))
        }
        assertTrue(approvals.isEmpty())
        assertTrue(secure.values.isEmpty())
    }

    @Test fun pinNeedsTheApprovedLoginEvenAfterSuccessfulRegistration() = runTest(worker) {
        val phone = assertNotNull(pilot())
        val request = assertIs<PairingResult.Success<PairingRequest>>(phone.open(qr)).value
        assertIs<PairingResult.Failure>(phone.approve(request, qr, listOf(ItmoGrants.REFRESH), login("first")))
        assertIs<PairingResult.Failure>(phone.approve(request, qr, grants + ItmoGrants.SSO, login("first")))
        assertTrue(approvals.isEmpty())
        assertEquals(PairingResult.Success(id), phone.approve(request, qr, grants, login("first")))
        registered = true
        assertFalse(phone.pin(Uuid.random()))
        agent = agent.copy(itmo = initial.copy(sid = "someone-else"))
        assertFalse(phone.pin(id))
        assertTrue(secure.values.isEmpty())
        assertEquals(1, approvals.size)
    }

    @Test fun delayedDeviceListOnlyRetriesTheReadsAndNeverTheQrApproval() = runTest(worker) {
        val phone = assertNotNull(pilot())
        val request = assertIs<PairingResult.Success<PairingRequest>>(phone.open(qr)).value
        assertEquals(PairingResult.Success(id), phone.approve(request, qr, grants, login("first")))
        registered = true
        paired = false
        assertFalse(phone.pin(id))
        assertTrue(secure.values.isEmpty())
        paired = true
        assertTrue(phone.pin(id))
        assertEquals(1, approvals.size)
        phone.forget(id)
        assertTrue(secure.values.isEmpty())
    }

    @Test fun changingInstallationInvalidatesAnInterruptedPublication() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("reply lost") }
        assertNull(phone.publish(id, login("second")).receipt)
        val count = requests
        installs.clearSessionData()
        assertNull(phone.resume(id).receipt)
        assertEquals(count, requests)
        val next = assertNotNull(pilot())
        assertNull(next.resume(id).receipt)
        assertFalse(next.ready(id))
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun anOfflineAgentKeepsItsLoginUntilAcknowledgementAndCleanup() = runTest(worker) {
        enroll()
        val phone = assertNotNull(pilot())
        assertTrue(phone.ready(id))
        val sent = assertNotNull(phone.publish(id, login("second")).receipt)
        assertEquals(DeliveryPhase.PENDING, sent.phase)
        assertFalse(phone.ready(id))
        assertEquals(sent, phone.recover(id)?.receipt)
        assertTrue(logins.ended.isEmpty())
        assertNull(phone.publish(id, login("third")).receipt)
        acknowledge()
        val restarted = assertNotNull(pilot())
        assertFalse(restarted.ready(id))
        assertEquals(DeliveryPhase.ACKED, restarted.recover(id)?.receipt?.phase)
        assertTrue(restarted.ready(id))
        assertEquals(listOf(listOf("first")), logins.ended)
        assertEquals(1, claimClosed)
        assertEquals(1, posts.size)
        assertEquals(1, approvals.size)
    }

    @Test fun aLostPublicationResponseReadsTheReceiptAndCancelsOnlyTheProposal() = runTest(worker) {
        val phone = enroll()
        onPublish = { commit(it); error("lost reply") }
        val pending = assertNotNull(phone.publish(id, login("second")).receipt)
        assertEquals(slot.receipt, pending)
        val seen = assertNotNull(phone.recover(id))
        assertEquals(DeliveryPhase.CANCELLED, phone.cancel(seen)?.receipt?.phase)
        assertEquals(listOf(listOf("second")), logins.ended)
        assertEquals(1, posts.size)
        assertTrue(phone.ready(id))
    }

    @Test fun anInterruptedPostSurvivesProcessDeathButNeverReplacesTheSignedBytes() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("network down before commit") }
        assertIs<AgentDeliveryPilot.Publication.Unknown>(phone.publish(id, login("second")))
        val stored = secure.values.values.single()
        assertFalse("fixture-only" in stored || qr.toUrl() in stored)
        assertTrue(posted().sealedBlob in stored)
        val before = seals
        val restarted = assertNotNull(pilot())
        assertFalse(restarted.ready(id))
        assertNull(restarted.publish(id, login("third")).receipt)
        assertEquals(1, posts.size)
        onPublish = { commit(it) }
        assertEquals(DeliveryPhase.PENDING, restarted.resume(id).receipt?.phase)
        assertEquals(before, seals)
        assertEquals(2, posts.size)
        assertEquals(posts.first(), posts.last())
        assertFalse(posted().sealedBlob in secure.values.values.single())
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun anInterruptedResponseAfterCommitIsReadNotResentEvenAfterAck() = runTest(worker) {
        val phone = enroll()
        onPublish = { commit(it); throw CancellationException() }
        assertFailsWith<CancellationException> { phone.publish(id, login("second")) }
        acknowledge()
        val restarted = assertNotNull(pilot())
        val accepted = assertNotNull(restarted.resume(id).receipt)
        assertEquals(DeliveryPhase.ACKED, accepted.phase)
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
        assertEquals(accepted, restarted.recover(id)?.receipt)
        assertEquals(listOf(listOf("first")), logins.ended)
    }

    @Test fun aNewerOfferIsNeitherReplayedOverNorMistakenForAcknowledgement() = runTest(worker) {
        val phone = enroll()
        onPublish = {
            slot = slot.copy(receipt = DeliveryReceipt(Uuid.random(), it.expectedVersion + 1, DeliveryPhase.ACKED))
            slot.receipt
        }
        val result = phone.publish(id, login("second"))
        assertIs<AgentDeliveryPilot.Publication.Superseded>(result)
        assertNull(result.receipt)
        assertNull(assertNotNull(pilot()).resume(id).receipt)
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun anOldApprovalCannotRetryAfterRevocation() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("network down before commit") }
        assertIs<AgentDeliveryPilot.Publication.Unknown>(phone.publish(id, login("second")))
        agent = agent.copy(revokedAt = now)
        assertNull(phone.resume(id).receipt)
        assertFalse(phone.ready(id))
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
        assertTrue(secure.values.isEmpty())
    }

    @Test fun anExpiredUncertainRequestCannotReplaceTheNextLogin() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("lost before commit") }
        assertIs<AgentDeliveryPilot.Publication.Unknown>(phone.publish(id, login("second")))
        clock.advanceBy(7.days)
        assertIs<AgentDeliveryPilot.Publication.Superseded>(assertNotNull(pilot()).resume(id))
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun aChangedApprovalBlocksRetryBeforeResendingToTheSamePairing() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("lost before commit") }
        assertIs<AgentDeliveryPilot.Publication.Unknown>(phone.publish(id, login("second")))
        agent = agent.copy(approvedAt = now + 1.days)
        assertIs<AgentDeliveryPilot.Publication.Superseded>(phone.resume(id))
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun retryRequiresAnUnusedSessionAndNoExistingBroaderGrants() = runTest(worker) {
        val phone = enroll()
        onPublish = { error("lost before commit") }
        assertIs<AgentDeliveryPilot.Publication.Unknown>(phone.publish(id, login("second")))
        agent = agent.copy(itmo = posted().itmo)
        assertNull(phone.resume(id).receipt)
        agent = agent.copy(itmo = initial, itmoGrants = listOf(ItmoGrants.REFRESH, ItmoGrants.SSO))
        assertNull(phone.resume(id).receipt)
        agent = agent.copy(itmoGrants = listOf(ItmoGrants.REFRESH))
        slot = slot.copy(pairingId = Uuid.random())
        assertIs<AgentDeliveryPilot.Publication.Superseded>(phone.resume(id))
        assertEquals(1, posts.size)
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun neverNarrowSsoOrOfferThePhoneOrCurrentLogin() = runTest(worker) {
        val phone = enroll()
        assertNull(phone.publish(id, login("phone")).receipt)
        assertNull(phone.publish(id, login(initial.sid)).receipt)
        agent = agent.copy(itmoGrants = listOf(ItmoGrants.REFRESH, ItmoGrants.SSO))
        assertFalse(phone.ready(id))
        assertNull(phone.publish(id, login("second")).receipt)
        assertTrue(posts.isEmpty())
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun aStoreErrorOrMissingPhoneIdentityCannotReleaseAnOffer() = runTest(worker) {
        enroll()
        val broken = object : SecureStore by secure {
            override fun write(name: String, value: String) = error("synthetic write failure")
        }
        assertNull(assertNotNull(pilot(store = broken)).publish(id, login("second")).receipt)
        logins.answer = AppResult.Success(ItmoLogins.NoCookie)
        val phone = assertNotNull(pilot())
        assertFalse(phone.ready(id))
        assertNull(phone.publish(id, login("third")).receipt)
        assertTrue(posts.isEmpty())
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun aReplacedSessionOrDisabledConnectionCannotResumeTheSameRead() = runTest(worker) {
        val phone = enroll()
        afterReceiptRead = { gate.optedIn.value = false }
        assertNull(phone.publish(id, login("second")).receipt)
        gate.optedIn.value = true
        afterReceiptRead = {}
        beforeDevicesReply = {
            sessions.signOut()
            sessions.mutableState.value = owner.copy()
        }
        assertNull(phone.publish(id, login("second")).receipt)
        val count = requests
        assertFalse(phone.ready(id))
        assertEquals(count, requests)
        assertTrue(posts.isEmpty())
        assertTrue(logins.ended.isEmpty())
    }

    @Test fun aSecondCallCannotQueueBehindThePostAndSignOutNeverWaitsForIt() = runTest(worker) {
        val phone = enroll()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        onPublish = { started.complete(Unit); release.await(); commit(it) }
        val first = async { phone.publish(id, login("second")) }
        started.await()
        assertNull(phone.publish(id, login("third")).receipt)
        assertNull(phone.resume(id).receipt)
        phone.clearSessionData()
        assertTrue(secure.values.isEmpty())
        release.complete(Unit)
        assertNull(first.await().receipt)
        assertEquals(1, posts.size)
        assertTrue(secure.values.isEmpty())
        assertTrue(logins.ended.isEmpty())
    }
}
