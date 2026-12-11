package dev.alllexey.itmowidgets.feature.web.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.session.ownGroups
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * `Сервисы ИТМО` (docs/features/itmo-web.md). The sites are `ItmoSite`. Two things are read: whether the phone's web
 * store has ITMO.ID's session cookie, never its value, and the names of the user's groups, which decide the VT
 * department's entries (`ItmoSites.isVtStudent`). The groups are [ownGroups], what the profile's header shows: those
 * of the id token the phone holds, so the entries need no ITMO.Widgets server, and those of the own profile in the
 * social cache ([SocialRepository.observeCurrentUser]) only when the token names none. The screen asks Backend for
 * nothing itself and sends the groups nowhere. The demo session opens no site and is never asked to sign in; its
 * user's group follows the same rule.
 */
class ItmoServicesViewModel(
    private val cookies: ItmoIdCookies,
    private val demo: DemoMode,
    sessions: SessionRepository,
    social: SocialRepository,
) : ViewModel() {
    private val signInNeeded = MutableStateFlow(false)

    val uiState: StateFlow<ItmoServicesUiState> = combine(
        signInNeeded,
        sessions.state,
        social.observeCurrentUser(),
    ) { signIn, session, backendUser ->
        val groups = ownGroups((session as? SessionState.SignedIn)?.user, backendUser)
        ItmoServicesUiState(signInNeeded = signIn, vtStudent = ItmoSites.isVtStudent(groups.map { it.name }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ItmoServicesUiState())

    init {
        refresh()
    }

    /** Looks again: the screen shows, the ITMO.ID sign-in or the browser closes. */
    fun refresh() {
        viewModelScope.launch {
            val signedIn = demo.isActive() || hasSession(readCookies())
            signInNeeded.value = !signedIn
        }
    }

    /** A store that cannot be read counts as no session: the sign-in is offered, the sites still open. */
    private suspend fun readCookies(): String? = try {
        cookies.cookieHeader(SESSION_URL)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    internal companion object {
        /** Where ITMO.ID keeps its session cookie: the realm's path on id.itmo.ru. */
        const val SESSION_URL = "https://id.itmo.ru/auth/realms/itmo/"
        private const val SESSION_COOKIE = "KEYCLOAK_IDENTITY"

        fun hasSession(cookieHeader: String?): Boolean = cookieHeader.orEmpty().split(';').any {
            val cookie = it.trim()
            cookie.startsWith("$SESSION_COOKIE=") && cookie.length > SESSION_COOKIE.length + 1
        }
    }
}
