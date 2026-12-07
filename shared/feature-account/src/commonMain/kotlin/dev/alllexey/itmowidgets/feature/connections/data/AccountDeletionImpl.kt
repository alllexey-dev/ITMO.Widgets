package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmoapi.itmoid.CallbackUrl
import dev.alllexey.itmoapi.itmoid.ItmoIdClient
import dev.alllexey.itmoapi.itmoid.Pkce
import dev.alllexey.itmoapi.itmoid.TokenSet
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.users.UsersApi
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.network.asAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.storage.ServicesOptInPreferences
import dev.alllexey.itmowidgets.feature.connections.domain.AccountDeletion
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionResult
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.DeletionSignInResult
import dev.alllexey.itmowidgets.feature.connections.domain.FreshSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The account deletion (docs/settings.md, Account and services). The confirming sign-in is PKCE for the app's own
 * ITMO OIDC client (`student-personal-cabinet`, [ItmoGrants.MY_ITMO]) on the official page with `prompt=login`, which
 * the host shows in an isolated, empty browser store: ITMO.ID asks for the credentials again and puts a new
 * `auth_time` into the tokens, which is what Backend checks (`itmowidgets.account.recent-auth`, 10 minutes). The app's
 * own session and web store are not touched. The tokens must name the phone's ISU, else that session ends at once; a
 * fresh sign-in is used for one `DELETE /api/users/me` and then logged out.
 *
 * The demo session never starts a sign-in. The custom-services opt-in is deliberately not required: the account may
 * remain from an earlier connection, and this call only removes data. It sends nothing but the fresh token, and
 * Backend creates no account for it (an unknown ISU is 403 `not_enrolled`). Once Backend has no account (deleted now
 * or before), the opt-in is turned off, so the app's next device registration does not enroll the ISU again.
 */
class AccountDeletionImpl(
    private val oidc: ItmoOidcClients,
    private val users: UsersApi,
    private val currentUser: CurrentUserProvider,
    private val gate: BackendGate,
    private val servicesOptIn: ServicesOptInPreferences,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
    private val diagnostics: AppDiagnostics,
) : AccountDeletion {

    override suspend fun begin(): AppResult<DeletionSignIn> {
        if (demo.isActive()) return AppResult.Failure(AppError.DemoUnavailable)
        val client = client() ?: return AppResult.Failure(AppError.DemoUnavailable)
        val verifier = Pkce.newVerifier()
        val state = Pkce.newState()
        val url = client.loginUrl(Pkce.challenge(verifier), state) + "&$LOGIN"
        val callback = CallbackUrl(client.configuration.redirectUri, client.configuration.issuer)
        return AppResult.Success(Page(callback, url, verifier, state))
    }

    override suspend fun finish(page: DeletionSignIn, callbackUrl: String): DeletionSignInResult {
        if (demo.isActive()) return DeletionSignInResult.Failed(AppError.DemoUnavailable)
        val signing = page as? Page ?: return DeletionSignInResult.Failed(AppError.Unauthorized)
        val code = signing.code(callbackUrl) ?: return DeletionSignInResult.Failed(AppError.Unauthorized)
        val client = client() ?: return DeletionSignInResult.Failed(AppError.DemoUnavailable)
        val tokens = when (val exchanged = io { client.exchange(code, signing.verifier) }) {
            is AppResult.Success -> exchanged.value
            is AppResult.Failure -> return DeletionSignInResult.Failed(exchanged.error)
        }
        val signedIn = Fresh(tokens)
        val phone = currentUser.getCurrentUser()?.isu
        val isu = IdTokenClaims.isu(tokens.idToken)
        return when {
            phone != null && isu == phone -> DeletionSignInResult.Confirmed(signedIn)
            phone != null && isu != null -> {
                end(signedIn)
                DeletionSignInResult.OtherAccount
            }
            else -> {
                end(signedIn)
                DeletionSignInResult.Failed(AppError.Unauthorized)
            }
        }
    }

    override suspend fun delete(signIn: FreshSignIn): DeletionResult = withContext(NonCancellable) {
        // Once sent, the answer is seen through: a screen closed meanwhile must not leave the opt-in on.
        val fresh = signIn as? Fresh ?: return@withContext DeletionResult.Failed(AppError.Unauthorized, uncertain = false)
        if (demo.isActive()) return@withContext DeletionResult.Failed(AppError.DemoUnavailable, uncertain = false)
        val result = try {
            withContext(dispatchers.io) { users.deleteMe(fresh.tokens.accessToken) }
            DeletionResult.Deleted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: BackendException) {
            error.toDeletionResult()
        }
        end(fresh)
        val gone = result == DeletionResult.Deleted || result == DeletionResult.NoAccount
        if (gone && gate.isOptedIn()) servicesOptIn.setCustomServicesEnabled(false)
        result
    }

    override suspend fun discard(signIn: FreshSignIn) {
        (signIn as? Fresh)?.let { withContext(NonCancellable) { end(it) } }
    }

    private fun BackendException.toDeletionResult(): DeletionResult = when (this) {
        is BackendException.Forbidden -> when (code) {
            NOT_ENROLLED -> DeletionResult.NoAccount
            RECENT_SIGN_IN_REQUIRED -> DeletionResult.SignInExpired
            else -> DeletionResult.Failed(asAppError(), uncertain = false)
        }
        is BackendException.Unauthorized -> DeletionResult.SignInExpired
        is BackendException.Transport, is BackendException.Contract -> DeletionResult.Failed(asAppError(), uncertain = true)
        is BackendException.Http -> DeletionResult.Failed(asAppError(), uncertain = status >= SERVER_ERROR)
        is BackendException.NotFound -> DeletionResult.Failed(asAppError(), uncertain = false)
    }

    /** Ends the fresh session at ITMO.ID; best effort, its tokens are dropped either way. */
    private suspend fun end(signIn: Fresh) {
        val client = client() ?: return
        val ended = io { client.logout(signIn.tokens.refreshToken) }
        if (ended is AppResult.Failure) diagnostics.warn(TAG, "The confirming sign-in was not logged out")
    }

    /** The app's own ITMO OIDC client; none in the demo session. */
    private suspend fun client(): ItmoIdClient? = oidc.client(ItmoGrants.MY_ITMO)

    private suspend fun <T> io(block: suspend () -> T): AppResult<T> =
        appResultOf(::backendAppError) { withContext(dispatchers.io) { block() } }

    /** One authorize: its PKCE secrets and the client's callback. */
    private class Page(
        private val callback: CallbackUrl,
        override val url: String,
        val verifier: String,
        private val state: String,
    ) : DeletionSignIn {
        override fun isCallback(url: String): Boolean = callback.isCallback(url)

        /** The code, or null for an error callback or a wrong state. */
        fun code(url: String): String? = callback.extractCode(url, state)

        override fun toString(): String = "DeletionSignIn(redacted)"
    }

    private class Fresh(val tokens: TokenSet) : FreshSignIn {
        override fun toString(): String = "FreshSignIn(redacted)"
    }

    private companion object {
        const val TAG = "AccountDeletion"

        /** OIDC's forced sign-in: ITMO.ID asks for the credentials even with a live SSO session. */
        const val LOGIN = "prompt=login"

        const val NOT_ENROLLED = "not_enrolled"
        const val RECENT_SIGN_IN_REQUIRED = "recent_sign_in_required"
        const val SERVER_ERROR = 500
    }
}
