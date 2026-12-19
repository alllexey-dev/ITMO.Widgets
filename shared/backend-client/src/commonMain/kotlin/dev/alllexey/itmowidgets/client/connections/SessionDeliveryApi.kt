package dev.alllexey.itmowidgets.client.connections

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.http.BackendBody
import dev.alllexey.itmowidgets.client.http.BackendHttp
import dev.alllexey.itmowidgets.client.http.BackendRoute
import dev.alllexey.itmowidgets.client.http.jsonBody
import dev.alllexey.itmowidgets.client.json.StrictEnumSerializer
import dev.alllexey.itmowidgets.client.json.UuidSerializer
import dev.alllexey.itmowidgets.client.json.WireInstantSerializer
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Owner routes of the disabled-by-default agent session pilot. A 409 or a lost response means read again,
 * not "retry the login". No delivery receipt establishes that a login is still active.
 */
interface SessionDeliveryApi {
    @Throws(BackendException::class, CancellationException::class)
    suspend fun ownerDelivery(id: Uuid): OwnerDelivery

    @Throws(BackendException::class, CancellationException::class)
    suspend fun publishDelivery(id: Uuid, offer: DeliveryOffer): DeliveryReceipt

    @Throws(BackendException::class, CancellationException::class)
    suspend fun cancelDelivery(id: Uuid, request: CancelDeliveryRequest)

    /** After the exact unused login has been closed. Never substitute the legacy itmo-closed route. */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun closeDeliverySession(id: Uuid, request: DeliveryClosedRequest)
}

internal class KtorSessionDeliveryApi(private val http: BackendHttp) : SessionDeliveryApi {
    override suspend fun ownerDelivery(id: Uuid): OwnerDelivery =
        http.call(BackendRoute(HttpMethod.Get, path(id)), OwnerDelivery.serializer())

    override suspend fun publishDelivery(id: Uuid, offer: DeliveryOffer): DeliveryReceipt =
        http.call(post(id, jsonBody(offer)), DeliveryReceipt.serializer())

    override suspend fun cancelDelivery(id: Uuid, request: CancelDeliveryRequest) =
        http.callUnit(post(id, jsonBody(request), "cancel"))

    override suspend fun closeDeliverySession(id: Uuid, request: DeliveryClosedRequest) =
        http.callUnit(post(id, jsonBody(request), "closed"))

    private fun path(id: Uuid) = listOf("api", "users", "me", "connections", id.toHexDashString(), "itmo-delivery")

    private fun post(id: Uuid, body: BackendBody, vararg suffix: String) =
        BackendRoute(HttpMethod.Post, path(id) + suffix, body = body)
}

@Serializable
data class OwnerDelivery(
    @Serializable(with = UuidSerializer::class) val pairingId: Uuid,
    val receipt: DeliveryReceipt,
    val cleanup: ItmoSession?,
) {
    init {
        require(pairingId != Uuid.NIL)
        if (cleanup != null) require(SID.matches(cleanup.sid))
    }

    override fun toString(): String = "OwnerDelivery(phase=${receipt.phase})"
}

@Serializable
data class DeliveryReceipt(
    @Serializable(with = UuidSerializer::class) val deliveryId: Uuid?,
    val version: Long,
    val phase: DeliveryPhase,
) {
    init {
        if (phase == DeliveryPhase.EMPTY) require(deliveryId == null && version == 0L)
        else require(deliveryId != null && deliveryId != Uuid.NIL && version > 0)
    }
}

@Serializable(with = DeliveryPhaseSerializer::class)
enum class DeliveryPhase { EMPTY, PENDING, ACKED, CANCELLED }

internal object DeliveryPhaseSerializer : StrictEnumSerializer<DeliveryPhase>("DeliveryPhase", DeliveryPhase.entries)

private val SID = Regex("[A-Za-z0-9._:-]{1,64}")

@Serializable
data class DeliveryOffer(
    @Serializable(with = UuidSerializer::class) val deliveryId: Uuid,
    @Serializable(with = UuidSerializer::class) val pairingId: Uuid,
    val expectedVersion: Long,
    @Serializable(with = WireInstantSerializer::class) val expectedApprovedAt: Instant,
    val itmo: ItmoSession,
    val itmoGrants: List<String>,
    val sealedBlob: String,
) {
    init {
        require(deliveryId != Uuid.NIL && pairingId != Uuid.NIL && expectedVersion >= 0)
        require(expectedApprovedAt.nanosecondsOfSecond % 1000 == 0 && itmo.expiresAt.nanosecondsOfSecond % 1000 == 0)
        require(SID.matches(itmo.sid))
        require(itmoGrants == listOf(REFRESH) || itmoGrants == listOf(REFRESH, "itmo:sso"))
        require(sealedBlob.length in 64..21846)
        val bytes = ENCODING.decode(sealedBlob)
        require(bytes.size in 48..16384 && ENCODING.encode(bytes) == sealedBlob)
    }

    override fun toString(): String = "DeliveryOffer(<redacted>)"

    companion object {
        private const val REFRESH = "itmo:refresh:student-personal-cabinet"
        private val ENCODING = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}

@Serializable
data class CancelDeliveryRequest(
    @Serializable(with = UuidSerializer::class) val deliveryId: Uuid,
    val version: Long,
) {
    init {
        require(deliveryId != Uuid.NIL && version > 0)
    }
}

@Serializable
data class DeliveryClosedRequest(val sid: String) {
    init {
        require(SID.matches(sid))
    }

    override fun toString(): String = "DeliveryClosedRequest(<redacted>)"
}
