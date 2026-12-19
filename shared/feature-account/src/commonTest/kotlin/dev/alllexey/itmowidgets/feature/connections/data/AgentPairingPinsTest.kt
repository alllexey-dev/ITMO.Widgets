package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.ApprovedPairing
import dev.alllexey.itmowidgets.client.connections.ClientAppInfo
import dev.alllexey.itmowidgets.client.connections.ClientDeployment
import dev.alllexey.itmowidgets.client.connections.ConnectionClient
import dev.alllexey.itmowidgets.client.connections.ConnectionInfo
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.ItmoStatus
import dev.alllexey.itmowidgets.client.connections.PairingGrant
import dev.alllexey.itmowidgets.client.connections.PairingKind
import dev.alllexey.itmowidgets.client.connections.PairingPreview
import dev.alllexey.itmowidgets.client.connections.UpdateScopesRequest
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.navigation.AppLinks
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.InstallIdPreferences
import dev.alllexey.itmowidgets.core.storage.SecureStore
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.InMemorySecureStore
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoSessionRef
import dev.alllexey.itmowidgets.feature.connections.domain.PairingApproval
import dev.alllexey.itmowidgets.feature.connections.domain.PairingCrypto
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRequest
import dev.alllexey.itmowidgets.feature.connections.domain.PairingResult
import dev.alllexey.itmowidgets.feature.connections.domain.PairingVectors
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class AgentPairingPinsTest {
    private val dispatcher = StandardTestDispatcher()
    private val dispatchers = AppDispatchers(dispatcher, dispatcher, dispatcher)
    private val secure = InMemorySecureStore()
    private val installs = InstallIdPreferences(InMemoryPreferencesDataStore())
    private val demo = FakeDemoMode()
    private val gate = FakeBackendGate(true, demo)
    private var isu: Int? = 100001
    private val users = object : CurrentUserProvider {
        override suspend fun getCurrentUser() = isu?.let { CurrentUser(it, "Synthetic owner", null) }
    }
    private val id = Uuid.parse("00000000-0000-4000-8000-000000000601")
    private val other = Uuid.parse("00000000-0000-4000-8000-000000000602")
    private val challenge = PairingVectors.CHALLENGE_ID
    private val at = Instant.parse("2026-10-05T09:10:00Z")
    private val app = ClientAppInfo("itmo-widgets-agent", "Synthetic agent", deployment = ClientDeployment.SELF_HOSTED)
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val link = PairingVectors.link()
    private val preview = PairingPreview(
        challenge, PairingKind.CONNECT, ConnectionClient.AGENT, "Synthetic client", null, null, emptyList(),
        base64.encode(PairingCrypto.keyCommitment(link.publicKey, link.secret)), null, at,
        protocol = 2, app = app, grants = listOf(PairingGrant(ItmoGrants.REFRESH, true)),
    )
    private val approval = PairingApproval(
        "synthetic-bundle", null, ItmoSessionRef("synthetic-session", at), listOf(ItmoGrants.REFRESH),
    )
    private val device = ConnectionInfo(
        id, ConnectionClient.AGENT, "Synthetic client", null, null, emptyList(), at, at, null,
        live = false, itmo = null, itmoStatus = ItmoStatus.CLOSED, revokedAt = null, clientId = app.id, app = app,
    )
    private val api = Api(preview, id)
    private fun pins(
        host: String = AppLinks.DEV_HOST,
        preferences: InstallIdPreferences = installs,
        storage: SecureStore = secure,
    ) = AgentPairingPins(
        storage, preferences, users, host, PairingRepositoryImpl(gate, api, demo, dispatchers), gate, demo, dispatchers,
    )
    private val pins = pins()
    private fun confirmed() = AgentPairingPins.Registration(device, challenge)
    private suspend fun open() = assertIs<PairingResult.Success<PairingRequest>>(pins.open(link)).value
    private suspend fun approved() = assertEquals(PairingResult.Success(id), pins.approve(open(), approval))
    private suspend fun pin() {
        approved()
        assertTrue(pins.pin { confirmed() })
    }

    @Test fun onlyAnApprovedAndRegisteredQrCanPinAndOfflineReadsNeverReturnAKey() = runTest(dispatcher) {
        val scanned = PairingVectors.link()
        val request = assertIs<PairingResult.Success<PairingRequest>>(pins.open(scanned)).value
        scanned.publicKey.fill(0)
        assertEquals(PairingResult.Success(id), pins.approve(request, approval))
        assertEquals(listOf(challenge), api.approved)
        assertFalse(pins.pin { null })
        assertTrue(secure.values.isEmpty())
        assertTrue(pins.pin { confirmed() })
        assertFalse(pins.pin { confirmed() })
        assertEquals(listOf(challenge), api.approved)
        assertNull(pins.key(id) { null })
        val key = assertNotNull(pins().key(id) { confirmed() })
        assertContentEquals(link.publicKey, key)
        key.fill(0)
        assertContentEquals(link.publicKey, pins.key(id) { confirmed() })
        assertNull(pins.key(other) { AgentPairingPins.Registration(device.copy(id = other), challenge) })
        val stored = secure.values.values.single()
        for (text in listOf(
            link.code, link.toUrl(), base64.encode(link.secret), preview.keyCommitment, "synthetic-session",
            "synthetic-bundle", "Synthetic client", "Synthetic owner", ItmoGrants.REFRESH,
        )) assertFalse(text in stored)
    }

    @Test fun failedCommitmentWrongClientsAndFailedOrCancelledApprovalsCannotPin() = runTest(dispatcher) {
        api.preview = preview.copy(keyCommitment = "bad")
        assertIs<PairingResult.Failure>(pins.open(link))
        assertFalse(pins.pin { confirmed() })
        for (invalid in listOf(
            preview.copy(protocol = 1),
            preview.copy(client = ConnectionClient.MCP), preview.copy(app = app.copy(id = "another-agent")),
            preview.copy(kind = PairingKind.RENEW), preview.copy(connectionId = id),
            preview.copy(app = app.copy(verified = true)), preview.copy(challengeId = Uuid.NIL),
        )) {
            api.preview = invalid
            // Ordinary and legacy approvals can still succeed, but never register a key.
            approved()
            assertFalse(pins.pin { confirmed() })
        }
        api.preview = preview
        assertIs<PairingResult.Failure>(pins(AppLinks.PROD_HOST).open(link))
        open()
        assertFalse(pins.pin { confirmed() })
        assertEquals(PairingResult.Success(id), pins.approve(open(), PairingApproval(null, null, null)))
        assertFalse(pins.pin { confirmed() })
        api.fail = true
        assertIs<PairingResult.Failure>(pins.approve(open(), approval))
        assertFalse(pins.pin { confirmed() })
        assertNull(pins.key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
    }

    @Test fun registrationMustNameTheSameActiveOfficialConnectionAndChallenge() = runTest(dispatcher) {
        for (invalid in listOf(
            device.copy(revokedAt = at), device.copy(id = other), device.copy(clientId = "other"),
            device.copy(client = ConnectionClient.APP), device.copy(app = app.copy(deployment = ClientDeployment.HOSTED)),
        )) {
            approved()
            assertFalse(pins.pin { AgentPairingPins.Registration(invalid, challenge) })
        }
        approved()
        assertFalse(pins.pin { AgentPairingPins.Registration(device, other) })
        assertTrue(secure.values.isEmpty())
    }

    @Test fun replacingThePreviewOrTheOwnerCannotPinEvenIfApprovalSucceeds() = runTest(dispatcher) {
        assertEquals(PairingResult.Success(id), pins.approve(open().copy(), approval))
        assertFalse(pins.pin { confirmed() })
        val request = open()
        isu = 100002
        assertEquals(PairingResult.Success(id), pins.approve(request, approval))
        assertFalse(pins.pin { confirmed() })
        isu = 100001
        assertFalse(pins.pin { confirmed() })
        assertTrue(secure.values.isEmpty())
    }

    @Test fun unavailableSecureStorageDoesNotRepeatOrFailTheExistingQrFlow() = runTest(dispatcher) {
        val failedStorage = object : SecureStore by secure {
            override fun read(name: String): String = error("not available")
        }
        val subject = pins(storage = failedStorage)
        val request = assertIs<PairingResult.Success<PairingRequest>>(subject.open(link)).value
        assertEquals(PairingResult.Success(id), subject.approve(request, approval))
        assertFalse(subject.pin { confirmed() })
        assertEquals(listOf(challenge), api.approved)
        assertTrue(secure.values.isEmpty())
    }

    @Test fun aNewInstallCannotAdoptAKeychainItemAndNeitherCanAnotherAccountOrHost() = runTest(dispatcher) {
        pin()
        val reinstalled = pins(preferences = InstallIdPreferences(InMemoryPreferencesDataStore()))
        assertNull(reinstalled.key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
        pin()
        isu = 100002
        assertNull(pins.key(id) { confirmed() })
        isu = 100001
        assertNull(pins.key(id) { confirmed() })
        pin()
        assertNull(pins(AppLinks.PROD_HOST).key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
        pin()
        installs.clearSessionData()
        assertNull(pins.key(id) { confirmed() })
    }

    @Test fun aRenewalRetiresTheOldKeyAndNeedsItsOwnMatchingRegistration() = runTest(dispatcher) {
        pin()
        api.preview = preview.copy(challengeId = other, kind = PairingKind.RENEW, connectionId = id)
        approved()
        assertNull(pins.key(id) { confirmed() })
        assertTrue(pins.pin { AgentPairingPins.Registration(device, other) })
        assertContentEquals(link.publicKey, pins.key(id) { AgentPairingPins.Registration(device, other) })
        assertNull(pins.key(id) { confirmed() })
        assertNull(pins.key(id) { AgentPairingPins.Registration(device, other) })
        api.preview = preview.copy(kind = PairingKind.RENEW, connectionId = other)
        approved()
        assertFalse(pins.pin { confirmed() })
    }

    @Test fun aRevocationWhileWaitingForConfirmationCannotBeUndoneByTheDelayedReply() = runTest(dispatcher) {
        approved()
        val started = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val response = async {
            pins.pin {
                started.complete(Unit)
                resume.await()
                confirmed()
            }
        }
        started.await()
        pins.forget(id)
        resume.complete(Unit)
        assertFalse(response.await())
        assertNull(pins.key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
    }

    @Test fun endingTheSessionOrOpeningAnotherQrInvalidatesOldPreviews() = runTest(dispatcher) {
        val stale = open()
        val latest = open()
        pins.approve(stale, approval)
        assertFalse(pins.pin { confirmed() })
        pins.approve(latest, approval)
        assertTrue(pins.pin { confirmed() })
        approved() // A replay of this challenge does not restore an old pin.
        assertFalse(pins.pin { confirmed() })
        assertNull(pins.key(id) { confirmed() })
        approved()
        pins.clearSessionData()
        assertFalse(pins.pin { confirmed() })
        assertTrue(secure.values.isEmpty())
        demo.active.value = true
        assertIs<PairingResult.Failure>(pins.open(link))
        demo.active.value = false
        gate.optedIn.value = false
        assertIs<PairingResult.Failure>(pins.open(link))
    }

    @Test fun aDelayedCheckCannotRetireAnApprovedRenewal() = runTest(dispatcher) {
        pin()
        api.preview = preview.copy(challengeId = other, kind = PairingKind.RENEW, connectionId = id)
        val late = CompletableDeferred<AgentPairingPins.Registration>()
        val started = CompletableDeferred<Unit>()
        val renewed = open()
        val stale = async {
            pins.key(id) {
                started.complete(Unit)
                late.await()
            }
        }
        started.await()
        pins.approve(renewed, approval)
        assertTrue(pins.pin { AgentPairingPins.Registration(device, other) })
        late.complete(confirmed())
        assertNull(stale.await())
        assertContentEquals(link.publicKey, pins.key(id) { AgentPairingPins.Registration(device, other) })
    }

    @Test fun anOfflineCheckKeepsThePinButFailedCleanupBlocksReuse() = runTest(dispatcher) {
        pin()
        assertNull(pins.key(id) { throw BackendException.Transport(IllegalStateException("synthetic-offline")) })
        assertContentEquals(link.publicKey, pins.key(id) { confirmed() })
        var failing = true
        val broken = object : SecureStore by secure {
            override fun delete(name: String) {
                if (failing) error("synthetic-platform-message")
                secure.delete(name)
            }
        }
        val subject = pins(storage = broken)
        val error = assertFailsWith<IllegalStateException> { subject.forget(id) }
        assertFalse(error.message.orEmpty().contains("synthetic-platform-message"))
        failing = false
        assertNull(subject.key(id) { confirmed() })
        subject.clearSessionData()
        assertTrue(secure.values.isEmpty())
    }

    @Test fun malformedStorageIsNotAKeySource() = runTest(dispatcher) {
        pin()
        val name = secure.values.keys.single()
        secure.values[name] = secure.values.getValue(name).replace(base64.encode(link.publicKey), "AAAA")
        assertNull(pins.key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
        secure.values[name] = "not-json"
        assertNull(pins.key(id) { confirmed() })
        assertTrue(secure.values.isEmpty())
    }

    private class Api(var preview: PairingPreview, val id: Uuid) : ConnectionsApi {
        val approved = mutableListOf<Uuid>()
        var fail = false
        override suspend fun openPairing(code: String) = preview
        override suspend fun approvePairing(challengeId: Uuid, request: ApprovePairingRequest): ApprovedPairing {
            if (fail) throw BackendException.Http(409, "business_rule_violation")
            approved += challengeId
            return ApprovedPairing(id)
        }

        override suspend fun devices(): Nothing = error("not used")
        override suspend fun updateScopes(id: Uuid, request: UpdateScopesRequest): Nothing = error("not used")
        override suspend fun revokeConnection(id: Uuid): Nothing = error("not used")
        override suspend fun connectionItmoEnded(id: Uuid): Nothing = error("not used")
        override suspend fun connectionItmoClosed(id: Uuid): Nothing = error("not used")
        override suspend fun signOutInstall(instanceId: Uuid): Nothing = error("not used")
    }
}
