package dev.alllexey.itmowidgets.client.connections

import dev.alllexey.itmowidgets.client.support.RouteCase
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** One [RouteCase] per public function of [ConnectionsApi], with synthetic arguments. */
object ConnectionsRouteCases {
    val challengeId: Uuid = Uuid.parse("00000000-0000-4000-8000-000000000501")
    val connectionId: Uuid = Uuid.parse("00000000-0000-4000-8000-000000000601")
    val instanceId: Uuid = Uuid.parse("00000000-0000-4000-8000-000000000702")
    val approval = ApprovePairingRequest(
        sealedBundle = "BwcH",
        scopes = listOf(ConnectionScope.SPORT, ConnectionScope.FRIENDS_READ),
        itmo = ItmoSession("sid-1", Instant.parse("2026-12-30T09:00:00Z")),
        granted = null,
    )
    val narrowed = UpdateScopesRequest(listOf(ConnectionScope.SPORT))
    val offer = DeliveryOffer(
        deliveryId = Uuid.parse("00000000-0000-4000-8000-000000000790"),
        pairingId = Uuid.parse("00000000-0000-4000-8000-000000000789"),
        expectedVersion = 0,
        expectedApprovedAt = Instant.parse("2026-10-12T09:00:00Z"),
        itmo = ItmoSession("synthetic-new", Instant.parse("2026-12-11T09:00:00Z")),
        itmoGrants = listOf("itmo:refresh:student-personal-cabinet"),
        sealedBlob = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8gISIjJCUmJygpKissLS4v",
    )
    val cancel = CancelDeliveryRequest(offer.deliveryId, 1)
    val closed = DeliveryClosedRequest("synthetic-current")

    val openPairing = RouteCase("openPairing") { connections.openPairing("K7M2QX9P") }
    val approvePairing = RouteCase("approvePairing") { connections.approvePairing(challengeId, approval) }
    val devices = RouteCase("devices") { connections.devices() }
    val updateScopes = RouteCase("updateScopes") { connections.updateScopes(connectionId, narrowed) }
    val revokeConnection = RouteCase("revokeConnection") { connections.revokeConnection(connectionId) }
    val connectionItmoEnded = RouteCase("connectionItmoEnded") { connections.connectionItmoEnded(connectionId) }
    val connectionItmoClosed = RouteCase("connectionItmoClosed") { connections.connectionItmoClosed(connectionId) }
    val signOutInstall = RouteCase("signOutInstall") { connections.signOutInstall(instanceId) }
    val ownerDelivery = RouteCase("ownerDelivery") { sessionDelivery.ownerDelivery(connectionId) }
    val publishDelivery = RouteCase("publishDelivery") { sessionDelivery.publishDelivery(connectionId, offer) }
    val cancelDelivery = RouteCase("cancelDelivery") { sessionDelivery.cancelDelivery(connectionId, cancel) }
    val closeDeliverySession = RouteCase("closeDeliverySession") { sessionDelivery.closeDeliverySession(connectionId, closed) }

    val all: List<RouteCase> = listOf(
        openPairing,
        approvePairing,
        devices,
        updateScopes,
        revokeConnection,
        connectionItmoEnded,
        connectionItmoClosed,
        signOutInstall,
        ownerDelivery,
        publishDelivery,
        cancelDelivery,
        closeDeliverySession,
    )
}
