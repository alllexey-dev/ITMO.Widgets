package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ApprovePairingRequest
import dev.alllexey.itmowidgets.client.connections.ClientDeployment
import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.ItmoSession
import dev.alllexey.itmowidgets.client.connections.PairingKind as WireKind
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.core.connections.PairLink
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.url.HttpsNavigationPolicy
import dev.alllexey.itmowidgets.feature.connections.domain.ClientType
import dev.alllexey.itmowidgets.feature.connections.domain.Grant
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.PairingApproval
import dev.alllexey.itmowidgets.feature.connections.domain.PairingCrypto
import dev.alllexey.itmowidgets.feature.connections.domain.PairingError
import dev.alllexey.itmowidgets.feature.connections.domain.PairingKind
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRepository
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRequest
import dev.alllexey.itmowidgets.feature.connections.domain.PairingResult
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

/**
 * Pairing through Core 2.0. A client's key never comes from Backend: an opened pairing is shown only when Backend's
 * commitment equals the one of the scanned [PairLink]. Backend's 409 (five live connections of the type) is
 * [PairingError.TooManyDevices]; 409 update_required or an unknown kind or client type is [PairingError.Unsupported], and
 * so is a protocol-2 pairing that requires an ITMO grant this version cannot mint (ADR 0040). The registry's
 * `returnUrl` is kept only when it is https.
 */
class PairingRepositoryImpl(
    private val backend: BackendGate,
    private val api: ConnectionsApi,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : PairingRepository {

    override suspend fun open(link: PairLink): PairingResult<PairingRequest> = open(link, requireSelfHosted = false)

    internal suspend fun open(link: PairLink, requireSelfHosted: Boolean): PairingResult<PairingRequest> {
        val preview = when (val opened = call { api.openPairing(link.code) }) {
            is PairingResult.Success -> opened.value
            is PairingResult.Failure -> return opened
        }
        if (!preview.keyCommitment.matches(link)) return PairingResult.Failure(PairingError.LinkMismatch)
        if (requireSelfHosted && preview.app?.deployment != ClientDeployment.SELF_HOSTED) {
            return PairingResult.Failure(PairingError.Unsupported)
        }
        val kind = when (preview.kind) {
            WireKind.CONNECT -> PairingKind.CONNECT
            WireKind.RENEW -> PairingKind.RENEW
            WireKind.UNKNOWN -> return PairingResult.Failure(PairingError.Unsupported)
        }
        val client = preview.client.toDomain()
        val protocol = preview.protocol ?: 1
        val grants = preview.grants.orEmpty().map {
            Grant(it.id, it.required, it.title?.trim(), it.description?.trim(), it.purpose?.trim(), it.granted)
        }
        when {
            protocol > PROTOCOL -> return PairingResult.Failure(PairingError.Unsupported)
            protocol == PROTOCOL -> {
                if (preview.app == null || grants.isEmpty()) return PairingResult.Failure(PairingError.Unsupported)
                if (grants.any { it.required && it.itmo && !ItmoGrants.isKnown(it.id) }) {
                    return PairingResult.Failure(PairingError.Unsupported)
                }
                // A stale agent preview must never bypass the owner's choice, even during rollout.
                if (client == ClientType.AGENT && grants.any { it.required && (it.id == ItmoGrants.SSO || it.watchSession != null) }) {
                    return PairingResult.Failure(PairingError.Unsupported)
                }
            }
            client == ClientType.OTHER -> return PairingResult.Failure(PairingError.Unsupported)
        }
        return PairingResult.Success(
            PairingRequest(
                challengeId = preview.challengeId,
                kind = kind,
                client = client,
                name = preview.name.trim(),
                version = preview.version?.trim()?.ifEmpty { null },
                platform = preview.platform?.trim()?.ifEmpty { null },
                scopes = preview.requestedScopes.map { it.toDomain() },
                connectionId = preview.connectionId,
                protocol = protocol,
                clientId = preview.app?.id,
                appName = preview.app?.name?.trim()?.ifEmpty { null },
                grants = if (protocol == PROTOCOL) grants else emptyList(),
                verified = preview.app?.verified == true,
                returnUrl = preview.app?.returnUrl?.trim()?.takeIf(HttpsNavigationPolicy::isNavigable),
            ),
        )
    }

    override suspend fun approve(request: PairingRequest, approval: PairingApproval): PairingResult<Uuid> = call {
        api.approvePairing(
            request.challengeId,
            ApprovePairingRequest(
                sealedBundle = approval.sealedBundle,
                scopes = approval.scopes?.map { it.toWireScope() },
                itmo = approval.session?.let { ItmoSession(it.sid, it.expiresAt) },
                granted = approval.granted,
            ),
        ).connectionId
    }

    private suspend fun <T> call(request: suspend () -> T): PairingResult<T> =
        when (val result = backendCall(demo, backend, dispatchers, request)) {
            is AppResult.Success -> PairingResult.Success(result.value)
            is AppResult.Failure -> PairingResult.Failure(result.error.pairingError())
        }

    private fun AppError.pairingError(): PairingError {
        val http = (this as? AppError.Unknown)?.cause as? BackendException.Http
        if (http?.status != CONFLICT) return PairingError.Failed(this)
        return if (http.code == "update_required") PairingError.Unsupported else PairingError.TooManyDevices
    }

    /** Backend's base64url commitment against the one of the link's key and secret; a malformed one never matches. */
    private fun String.matches(link: PairLink): Boolean {
        val stored = try {
            BASE64.decode(this)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return stored.contentEquals(PairingCrypto.keyCommitment(link.publicKey, link.secret))
    }

    private companion object {
        const val CONFLICT = 409

        /** The newest pairing protocol this version speaks; it opens every code with it. */
        const val PROTOCOL = 2
        val BASE64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}
