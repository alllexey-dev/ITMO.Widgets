package dev.alllexey.itmowidgets.feature.connections.di

import dev.alllexey.itmoapi.itmoid.ItmoIdSessions
import dev.alllexey.itmowidgets.core.bell.BellSource
import dev.alllexey.itmowidgets.core.connections.AgentChanges
import dev.alllexey.itmowidgets.core.connections.DevicesOverview
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.connections.data.AccountDeletionImpl
import dev.alllexey.itmowidgets.feature.connections.data.ClientSignInImpl
import dev.alllexey.itmowidgets.feature.connections.data.DevicesOverviewImpl
import dev.alllexey.itmowidgets.feature.connections.data.DevicesRepositoryImpl
import dev.alllexey.itmowidgets.feature.connections.data.ItmoLoginsRepositoryImpl
import dev.alllexey.itmowidgets.feature.connections.data.ItmoOidcClients
import dev.alllexey.itmowidgets.feature.connections.data.PairingRepositoryImpl
import dev.alllexey.itmowidgets.feature.connections.data.bell.ConnectionsBellSource
import dev.alllexey.itmowidgets.feature.connections.domain.AccountDeletion
import dev.alllexey.itmowidgets.feature.connections.domain.ClientSignIn
import dev.alllexey.itmowidgets.feature.connections.domain.ClientType
import dev.alllexey.itmowidgets.feature.connections.domain.DevicesRepository
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLoginsRepository
import dev.alllexey.itmowidgets.feature.connections.domain.PairingRepository
import dev.alllexey.itmowidgets.feature.connections.domain.PairingSealer
import dev.alllexey.itmowidgets.feature.connections.presentation.AccountDeletionViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.ConnectedClientViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.DevicesViewModel
import dev.alllexey.itmowidgets.feature.connections.presentation.PairingViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** The 7-day reminder's place in the open set of `BellSource`s that Сегодня reads. */
val connectionsQualifier: Qualifier = named("connections")

/**
 * «Устройства» and pairing over Core 2.0's connections area and MyItmoApi's ITMO.ID sessions; the gate, the demo
 * switch, the dispatchers, the clock, the engine, `MyItmoClient` (with the engine, the ITMO OIDC clients of refresh
 * grants, `ItmoOidcClients`), the phone's ITMO.ID cookies (`ItmoIdCookies`), the label switch
 * (`SignInLabelPreferences`) and the notifier come from the platform, as does `HpkeSender` (Tink on Android,
 * CryptoKit on iOS). The account deletion also takes `UsersApi`, the stored opt-in (`ServicesOptInPreferences`) and the
 * session (`SessionRepository`).
 */
val connectionsDataModule = module {
    single { ItmoIdSessions(get(), get()) }
    singleOf(::ItmoOidcClients)
    singleOf(::DevicesRepositoryImpl) { bind<DevicesRepository>() }
    single<SessionDataCleaner>(named("devices")) { get<DevicesRepositoryImpl>() }
    single<AgentChanges> {
        val devices = get<DevicesRepository>().devices
        AgentChanges {
            devices.map { current ->
                current?.liveConnections.orEmpty().filter { it.client == ClientType.AGENT }.map { it.id }.toSet()
            }.distinctUntilChanged().drop(1).map { }
        }
    }
    singleOf(::PairingRepositoryImpl) { bind<PairingRepository>() }
    singleOf(::ItmoLoginsRepositoryImpl) { bind<ItmoLoginsRepository>() }
    single<SessionDataCleaner>(named("itmo-logins")) { get<ItmoLoginsRepositoryImpl>() }
    singleOf(::ClientSignInImpl) { bind<ClientSignIn>() }
    singleOf(::AccountDeletionImpl) { bind<AccountDeletion>() }
    singleOf(::PairingSealer)
    singleOf(::DevicesOverviewImpl) { bind<DevicesOverview>() }
    single<BellSource>(connectionsQualifier) { ConnectionsBellSource(get(), get(), get(), get()) }
}

/**
 * «Устройства», a client, the pairing sheet and the account deletion; the pairing link field survives in the
 * `SavedStateHandle`.
 */
val connectionsModule = module {
    viewModelOf(::DevicesViewModel)
    viewModelOf(::ConnectedClientViewModel)
    viewModelOf(::PairingViewModel)
    viewModelOf(::AccountDeletionViewModel)
}
