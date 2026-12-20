package dev.alllexey.itmowidgets.feature.connections.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.connections.domain.ClientType
import dev.alllexey.itmowidgets.feature.connections.domain.Connection
import dev.alllexey.itmowidgets.feature.connections.domain.DeviceUnlock
import dev.alllexey.itmowidgets.feature.connections.domain.DeviceUnlockResult
import dev.alllexey.itmowidgets.feature.connections.domain.DevicesRepository
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoGrants
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLoginsRepository
import dev.alllexey.itmowidgets.feature.connections.domain.SignInAlert
import dev.alllexey.itmowidgets.feature.connections.domain.endRevokedLogins
import dev.alllexey.itmowidgets.feature.connections.domain.hasItmoSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.holdsItmo
import dev.alllexey.itmowidgets.feature.connections.domain.signInAlert
import dev.alllexey.itmowidgets.shared.feature.account.AccountPlurals
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One connected client: its ITMO sign-in, scopes as switches (narrowing at once, widening behind the screen lock),
 * the facts and «Отключить», which ends Backend access and then the client's ITMO session with the phone's own cookie
 * (plan 6.2). A client holding `itmo:sso` has «Забрать»: the phone ends its ITMO session the same way and reports
 * `itmo-closed`; the connection stays without ITMO grants (ADR 0040). The client comes from [DevicesRepository]'s last
 * answer, refreshed on open. A client granted no Widgets scope (an `app` client with only `identity` or ITMO grants)
 * has no scope switches: Backend refuses to narrow nothing; `identity` is a row without a switch.
 */
class ConnectedClientViewModel(
    private val id: String,
    private val devices: DevicesRepository,
    private val logins: ItmoLoginsRepository,
    private val time: AcademicTimeProvider,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ConnectedClientUiState())
    val uiState: StateFlow<ConnectedClientUiState> = _uiState.asStateFlow()

    private val uuid = runCatching { Uuid.parse(id) }.getOrNull()
    private var itmo: ItmoLogins? = null
    private var pending: Pending? = null

    init {
        devices.devices.onEach { render() }.launchIn(viewModelScope)
        viewModelScope.launch {
            val refreshed = devices.refresh()
            itmo = (logins.list() as? AppResult.Success)?.value
            if (refreshed is AppResult.Failure && devices.devices.value == null) {
                _uiState.update { it.copy(loading = false, message = refreshed.error.toUiText()) }
            }
            render()
        }
    }

    /** Off applies at once; on asks for [unlock] first. At least one scope stays on. */
    fun onScopeChanged(scopeId: String, checked: Boolean, unlock: DeviceUnlock) {
        val connection = connection() ?: return
        if (_uiState.value.busy) return
        val granted = connection.scopes.filter { it.granted }.mapNotNull { it.scope.id }.toSet()
        val next = if (checked) granted + scopeId else granted - scopeId
        if (next.isEmpty() || next == granted) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            if (checked && unlock.unlock() != DeviceUnlockResult.UNLOCKED) {
                _uiState.update { it.copy(busy = false) }
                return@launch
            }
            val ordered = connection.scopes.mapNotNull { it.scope.id }.filter { it in next }
            val result = devices.updateScopes(connection.id, ordered)
            _uiState.update {
                it.copy(
                    busy = false,
                    message = when (result) {
                        is AppResult.Success -> UiText.Res(AccountStrings.connection_scopes_changed)
                        is AppResult.Failure -> result.error.toUiText()
                    },
                )
            }
        }
    }

    fun askRenew() {
        val connection = connection() ?: return
        if (!connection.holdsItmo) return
        _uiState.update {
            it.copy(
                renew = RenewSheet(
                    title = UiText.Res(
                        if (connection.hasItmoSignIn) AccountStrings.connection_renew_title else AccountStrings.connection_sign_in_give_title,
                        listOf(connection.name),
                    ),
                    command = if (connection.client == ClientType.MCP) MCP_RENEW else AGENT_RENEW,
                    note = UiText.Res(
                        if (connection.hasItmoSignIn) AccountStrings.connection_renew_note else AccountStrings.connection_sign_in_give_note,
                        listOf(connection.name),
                    ),
                ),
            )
        }
    }

    fun closeRenew() = _uiState.update { it.copy(renew = null) }

    fun askRevoke() {
        val connection = connection() ?: return
        val web = connection.client == ClientType.WEB
        val noCookie = itmo !is ItmoLogins.Listed
        pending = Pending.REVOKE
        _uiState.update {
            it.copy(
                confirm = ConfirmAsk(
                    title = UiText.Res(
                        if (web) AccountStrings.connection_sign_out_web_title else AccountStrings.connection_revoke_title,
                        listOf(connection.displayName),
                    ),
                    text = UiText.Res(
                        when {
                            web -> AccountStrings.connection_revoke_web_text
                            !connection.hasItmoSignIn -> AccountStrings.connection_revoke_widgets_text
                            noCookie -> AccountStrings.connection_revoke_text_later
                            else -> AccountStrings.connection_revoke_text
                        },
                    ),
                    confirm = it.revoke,
                ),
            )
        }
    }

    /** «Забрать доступ к ИТМО»: ends the client's ITMO sign-in, with full access if it has that too. */
    fun askTakeBackItmo() {
        val connection = connection() ?: return
        if (!connection.hasItmoSignIn) return
        pending = Pending.TAKE_BACK_ITMO
        _uiState.update {
            it.copy(
                confirm = ConfirmAsk(
                    title = UiText.Res(AccountStrings.connection_take_back_title),
                    text = UiText.Res(
                        when {
                            ItmoGrants.SSO in connection.itmoGrants -> AccountStrings.connection_take_back_full_text
                            // The agent's whole job runs through My ITMO (its registry grant is required).
                            connection.client == ClientType.AGENT -> AccountStrings.connection_take_back_agent_text
                            else -> AccountStrings.connection_take_back_text
                        },
                        listOf(connection.displayName),
                    ),
                    confirm = UiText.Res(AccountStrings.connection_take_back),
                ),
            )
        }
    }

    /** The confirmed action of [ConnectedClientUiState.confirm]. */
    fun confirm() {
        when (pending) {
            Pending.REVOKE -> revoke()
            Pending.TAKE_BACK_ITMO -> takeBackItmo()
            null -> Unit
        }
    }

    fun dismissConfirm() {
        if (!_uiState.value.busy) {
            pending = null
            _uiState.update { it.copy(confirm = null) }
        }
    }

    /**
     * Ends the client's ITMO session with the phone's cookie, as «Отключить» does, then reports `itmo-closed` and
     * reloads. The ITMO grants share that session, so taking them back ends it; a renewal brings them back.
     */
    fun takeBackItmo() {
        val connection = connection() ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            val ended = connection.itmo?.sid?.let { logins.end(listOf(it)) } ?: AppResult.Success(Unit)
            val closed = if (ended is AppResult.Success) devices.itmoClosed(connection.id) else ended
            pending = null
            _uiState.update {
                it.copy(
                    busy = false,
                    confirm = null,
                    message = when (closed) {
                        is AppResult.Success -> UiText.Res(AccountStrings.connection_scopes_changed)
                        is AppResult.Failure -> closed.error.toUiText()
                    },
                )
            }
            if (closed is AppResult.Success) devices.refresh()
        }
    }

    fun revoke() {
        val connection = connection() ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (val result = devices.revoke(connection.id)) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(busy = false, confirm = null, message = result.error.toUiText())
                }
                is AppResult.Success -> {
                    // Revoke first. A failed follow-up leaves the login for Devices to reconcile.
                    val listed = itmo as? ItmoLogins.Listed
                    if (listed != null && connection.client != ClientType.WEB) {
                        devices.refresh().valueOrNull()?.endRevokedLogins(devices, logins, listed, only = connection.id)
                    }
                    _uiState.update { it.copy(busy = false, confirm = null, closed = true) }
                }
            }
        }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    private fun connection(): Connection? = devices.devices.value?.connections?.firstOrNull { it.id == uuid }

    private fun render() {
        val known = devices.devices.value ?: return
        val connection = known.connections.firstOrNull { it.id == uuid && it.revokedAt == null }
        if (connection == null) {
            if (pending == Pending.REVOKE && _uiState.value.busy) return
            if (!_uiState.value.closed) _uiState.update { it.copy(loading = false, gone = true) }
            return
        }
        val now = time.now()
        val zone = time.timeZone
        val session = (itmo as? ItmoLogins.Listed)?.sessions?.firstOrNull { it.sid == connection.itmo?.sid }
        val web = connection.client == ClientType.WEB
        _uiState.update { state ->
            state.copy(
                loading = false,
                gone = false,
                title = UiText.Dynamic(connection.displayName),
                subtitle = if (connection.verified) {
                    UiText.Res(AccountStrings.pair_verified)
                } else {
                    clientSubtitle(connection.client, connection.version, connection.platform)
                },
                verified = connection.verified,
                icon = connection.client.icon(),
                signIn = if (connection.holdsItmo) signIn(connection) else null,
                fullItmoAccess = ItmoGrants.SSO in connection.itmoGrants,
                takeBack = connection.hasItmoSignIn && connection.signInAlert(now) != SignInAlert.Closed,
                identity = connection.identity,
                scopes = if (web || connection.scopes.none { it.granted }) {
                    emptyList()
                } else {
                    connection.scopes.map {
                        ScopeSwitch(it.scope.id, UiText.Dynamic(it.scope.title), UiText.Dynamic(it.scope.description), it.granted)
                    }
                },
                facts = buildList {
                    add(Fact(UiText.Res(AccountStrings.connection_fact_connected), dayMonth(connection.createdAt, zone)))
                    connection.lastUsedAt?.let {
                        add(Fact(UiText.Res(AccountStrings.devices_fact_activity), activityText(it, now, zone)))
                    }
                    session?.let { add(Fact(UiText.Res(AccountStrings.connection_fact_label), UiText.Dynamic(it.label))) }
                    session?.ipAddress?.let { add(Fact(UiText.Res(AccountStrings.devices_fact_ip), UiText.Dynamic(it))) }
                    if (web) add(Fact(UiText.Res(AccountStrings.connection_fact_approved), dayMonth(connection.approvedAt, zone)))
                },
                revoke = UiText.Res(if (web) AccountStrings.connection_sign_out_web else AccountStrings.connection_revoke),
            )
        }
    }

    private fun signIn(connection: Connection): SignInStatus {
        val now = time.now()
        val ends = connection.itmo?.expiresAt
        if (!connection.hasItmoSignIn) {
            return SignInStatus(
                tone = SignInTone.OK,
                title = UiText.Res(AccountStrings.connection_sign_in_none),
                text = UiText.Res(AccountStrings.connection_sign_in_none_text, listOf(connection.displayName)),
                action = UiText.Res(AccountStrings.connection_sign_in_give),
                signedIn = false,
            )
        }
        return when (val alert = connection.signInAlert(now)) {
            SignInAlert.Closed -> SignInStatus(
                tone = SignInTone.ERROR,
                title = UiText.Res(AccountStrings.connection_sign_in_closed),
                text = UiText.Res(AccountStrings.connection_sign_in_closed_text, listOf(connection.displayName)),
                action = UiText.Res(AccountStrings.connection_sign_in_again),
            )
            is SignInAlert.Ending -> SignInStatus(
                tone = SignInTone.WARNING,
                title = UiText.Res(AccountStrings.connection_sign_in_until, listOf(dayMonth(alert.at, time.timeZone))),
                text = (alert.at - now).inWholeDays.toInt().coerceAtLeast(1).let { days ->
                    UiText.Plural(AccountPlurals.connection_sign_in_ending, days, listOf(days, connection.displayName))
                },
                action = UiText.Res(AccountStrings.connection_renew),
            )
            null -> SignInStatus(
                tone = SignInTone.OK,
                title = UiText.Res(AccountStrings.connection_sign_in_until, listOf(dayMonth(checkNotNull(ends), time.timeZone))),
                text = null,
                action = UiText.Res(AccountStrings.connection_renew).takeIf { ends - now <= RENEW_WINDOW },
            )
        }
    }

    /** What [confirm] does. */
    private enum class Pending { REVOKE, TAKE_BACK_ITMO }

    private companion object {
        const val AGENT_RENEW = "itmo-widgets-agent renew"
        const val MCP_RENEW = "itmo-mcp renew"
    }
}
