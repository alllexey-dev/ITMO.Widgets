package dev.alllexey.itmowidgets.core.session

import dev.alllexey.itmoapi.itmoid.TokenManager
import dev.alllexey.itmoapi.itmoid.TokenStorage
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.users.ConsentRequest
import dev.alllexey.itmowidgets.client.users.IdTokenRequest
import dev.alllexey.itmowidgets.client.users.UsersApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Publishes the id token of the MyItmoApi 2.x session through Core 2.0. [tokens] refreshes an expiring session first,
 * so the id token read back from [storage] is the one of the current access token; [tokens] stays the only writer.
 *
 * The consent to the services goes first and until Backend confirms it, for every account that signs in with the
 * switch on: it enrolls the user, and one lost request used to leave the phone connected to a Backend that refused
 * everything. An account Backend confirmed once and does not know any more was deleted, on the site or on another
 * phone. The switch goes off then, so nothing here creates the account again.
 */
class DefaultBackendIdentitySync(
    private val gate: BackendGate,
    private val tokens: TokenManager,
    private val storage: TokenStorage,
    private val currentUser: CurrentUserProvider,
    private val servicesOptIn: ServicesOptInPreferences,
    private val users: UsersApi,
    private val diagnostics: AppDiagnostics,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
    private val retry: () -> Unit = {},
) : BackendIdentitySync {

    override suspend fun sync(scheduleRetry: Boolean): Boolean {
        if (demo.isActive() || !gate.mayCallBackend()) return true

        return try {
            withContext(dispatchers.io) {
                val idToken = currentIdToken()
                if (idToken == null) {
                    diagnostics.warn(TAG, "No id token in storage; identity not published")
                    return@withContext true
                }
                val isu = currentUser.getCurrentUser()?.isu
                if (isu != null && !servicesOptIn.isConsentConfirmed(isu)) {
                    users.updateConsent(ConsentRequest(CONSENT_VERSION))
                    servicesOptIn.confirmConsent(isu)
                }
                try {
                    users.updateIdTokenData(IdTokenRequest(idToken))
                } catch (error: BackendException.Forbidden) {
                    if (error.code != NOT_ENROLLED || isu == null) throw error
                    diagnostics.warn(TAG, "The account is gone from Backend; the services are switched off")
                    servicesOptIn.setCustomServicesEnabled(false)
                }
                true
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // Best effort: a stale profile must never block the application.
            diagnostics.warn(TAG, "Failed to publish identity to backend", error)
            if (scheduleRetry) retry()
            false
        }
    }

    private suspend fun currentIdToken(): String? {
        if (tokens.isRefreshTokenExpired()) return null
        tokens.validAccessToken()
        return storage.read()?.idToken
    }

    private companion object {
        const val TAG = "BackendIdentitySync"
        const val NOT_ENROLLED = "not_enrolled"

        /** The version of the services consent the app shows (`ServicesConsentSheet`). */
        const val CONSENT_VERSION = 1
    }
}
