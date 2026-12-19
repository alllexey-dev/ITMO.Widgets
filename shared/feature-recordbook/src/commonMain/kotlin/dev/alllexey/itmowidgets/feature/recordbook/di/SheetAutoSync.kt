package dev.alllexey.itmowidgets.feature.recordbook.di

import dev.alllexey.itmowidgets.client.BackendClient
import dev.alllexey.itmowidgets.client.sheets.SheetConnectionsApi
import dev.alllexey.itmowidgets.core.connections.AgentChanges
import dev.alllexey.itmowidgets.core.platform.AppForeground
import dev.alllexey.itmowidgets.core.session.SessionRepository
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.BackendSheetSyncExchange
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.PublicSheetClient
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.SheetConnectionSync
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.SheetSyncExchange
import dev.alllexey.itmowidgets.feature.recordbook.data.sheets.SheetSyncReader
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module
import org.koin.dsl.onClose

private val syncQualifier = named("sheet-connection-sync")

/** Installed in the Android and iOS apps, not the notification extension. */
val sheetAutoSyncModule = module {
    single<SheetConnectionsApi> { get<BackendClient>().sheetConnections }
    singleOf(::BackendSheetSyncExchange) { bind<SheetSyncExchange>() }
    sheetAutoSync()
}

/** The app process starts this once, after installing its crash handler. A graph check never starts it. */
fun Koin.startSheetAutoSync() {
    get<Job>(syncQualifier)
}

/** Keep the graph lazy on a cold widget or silent push wake. */
internal fun Module.sheetAutoSync(network: Scope.() -> Flow<Boolean> = Scope::sheetConnectivity) {
    single<Job>(syncQualifier) {
        val foreground = get<AppForeground>()
        get<CoroutineScope>().launch {
            foreground.awaitActive()
            val recordbook = get<RecordbookRepository>()
            val client = get<PublicSheetClient>()
            val sync = SheetConnectionSync(
                get(), get(), get(), get<SessionRepository>().state, get(), get(),
            ) { allowed -> SheetSyncReader(recordbook, client, allowed) }
            val refresh = merge(
                foreground.returns(),
                get<AgentChanges>().changes(),
                network().distinctUntilChanged().drop(1).filter { it }.map { },
            )
            sync.run(refresh)
        }
    } onClose { it?.cancel() }
}

/** Initial connectivity followed by changes. The initial fetch comes from the repository, not this monitor. */
internal expect fun Scope.sheetConnectivity(): Flow<Boolean>
