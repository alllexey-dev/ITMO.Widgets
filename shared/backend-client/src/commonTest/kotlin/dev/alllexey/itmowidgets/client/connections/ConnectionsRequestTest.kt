package dev.alllexey.itmowidgets.client.connections

import dev.alllexey.itmowidgets.client.contract.VendoredContract
import dev.alllexey.itmowidgets.client.support.assertJsonEquals
import dev.alllexey.itmowidgets.client.support.assertRequest
import dev.alllexey.itmowidgets.client.support.recordRequest
import dev.alllexey.itmowidgets.client.support.runSuspend
import io.ktor.http.HttpMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The method, path and body of every [ConnectionsApi] call ([ConnectionsRouteCases]). */
class ConnectionsRequestTest {

    private val cases = ConnectionsRouteCases

    @Test
    fun everyPublicFunctionHasOneCase() {
        assertEquals(12, cases.all.size)
        assertEquals(cases.all.size, cases.all.map { it.name }.toSet().size)
    }

    @Test
    fun deliveryAndLogoutUseTheExactConnectionAndNeverTheLegacyPath() = runSuspend {
        val path = "/api/users/me/connections/${cases.connectionId}/itmo-delivery"
        cases.ownerDelivery.assertRequest(HttpMethod.Get, path)
        cases.publishDelivery.assertRequest(
            HttpMethod.Post, path, body = VendoredContract.read("requests/DeliveryOffer.json"),
        )
        cases.cancelDelivery.assertRequest(
            HttpMethod.Post, "$path/cancel", body = VendoredContract.read("requests/CancelDeliveryRequest.json"),
        )
        cases.closeDeliverySession.assertRequest(
            HttpMethod.Post, "$path/closed", body = VendoredContract.read("requests/DeliveryClosedRequest.json"),
        )
    }

    @Test
    fun openPairingSendsTheCodeAsOneSegmentAndProtocol2WithoutABody() = runSuspend {
        cases.openPairing.assertRequest(
            HttpMethod.Post,
            "/api/users/me/pair/K7M2QX9P/open",
            query = listOf("protocol" to "2", "watch" to "1"),
        )
    }

    @Test
    fun approvePairingSendsTheBundleTheWireScopesAndTheSession() = runSuspend {
        cases.approvePairing.assertRequest(
            HttpMethod.Post,
            "/api/users/me/pair/${cases.challengeId}/approve",
            query = listOf("watch" to "1"),
            body = """{"sealedBundle":"BwcH","scopes":["sport","friends:read"],
                "itmo":{"sid":"sid-1","expiresAt":"2026-12-30T09:00:00Z"}}""",
        )
    }

    @Test
    fun aWebApprovalSendsNothingButNulls() = runSuspend {
        val request = recordRequest("approveWeb") {
            client.connections.approvePairing(cases.challengeId, ApprovePairingRequest(null, null, null, null))
        }

        assertEquals("{}", request.body)
    }

    @Test
    fun aProtocol2ApprovalSendsTheGrantedIdsAndNoScopes() = runSuspend {
        val request = recordRequest("approveGranted") {
            client.connections.approvePairing(
                cases.challengeId,
                ApprovePairingRequest(
                    sealedBundle = "BwcH",
                    scopes = null,
                    itmo = ItmoSession("sid-1", Instant.parse("2026-12-30T09:00:00Z")),
                    granted = listOf("widgets:reviews:read", "itmo:sso"),
                ),
            )
        }

        assertJsonEquals(
            """{"sealedBundle":"BwcH","itmo":{"sid":"sid-1","expiresAt":"2026-12-30T09:00:00Z"},
                "granted":["widgets:reviews:read","itmo:sso"]}""",
            checkNotNull(request.body),
        )
    }

    @Test
    fun devices() = runSuspend {
        cases.devices.assertRequest(HttpMethod.Get, "/api/users/me/devices", query = listOf("watch" to "1"))
    }

    @Test
    fun updateScopes() = runSuspend {
        cases.updateScopes.assertRequest(
            HttpMethod.Put,
            "/api/users/me/connections/${cases.connectionId}/scopes",
            query = listOf("watch" to "1"),
            body = """{"scopes":["sport"]}""",
        )
    }

    @Test
    fun revokeConnection() = runSuspend {
        cases.revokeConnection.assertRequest(HttpMethod.Post, "/api/users/me/connections/${cases.connectionId}/revoke")
    }

    @Test
    fun connectionItmoEnded() = runSuspend {
        cases.connectionItmoEnded.assertRequest(
            HttpMethod.Post,
            "/api/users/me/connections/${cases.connectionId}/itmo-ended",
        )
    }

    @Test
    fun connectionItmoClosed() = runSuspend {
        cases.connectionItmoClosed.assertRequest(
            HttpMethod.Post,
            "/api/users/me/connections/${cases.connectionId}/itmo-closed",
        )
    }

    @Test
    fun signOutInstall() = runSuspend {
        cases.signOutInstall.assertRequest(HttpMethod.Post, "/api/users/me/installs/${cases.instanceId}/sign-out")
    }
}
