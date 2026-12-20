package dev.alllexey.itmowidgets.feature.connections.data

import dev.alllexey.itmowidgets.client.connections.ConnectionsApi
import dev.alllexey.itmowidgets.client.connections.UpdateScopesRequest
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.BackendGate
import dev.alllexey.itmowidgets.core.session.SessionDataCleaner
import dev.alllexey.itmowidgets.feature.connections.domain.Connection
import dev.alllexey.itmowidgets.feature.connections.domain.Devices
import dev.alllexey.itmowidgets.feature.connections.domain.DevicesRepository
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoHealth
import kotlin.uuid.Uuid

/**
 * «Устройства» through Core 2.0's connections area. The last answer stays in memory, so the screen, Профиль and the
 * reminder draw it at once; a change applies to it without a reload.
 */
class DevicesRepositoryImpl(
    private val backend: BackendGate,
    private val api: ConnectionsApi,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) : DevicesRepository, SessionDataCleaner {
    private val snapshot = DeviceSnapshot<Devices>()
    override val devices = snapshot.values

    override suspend fun refresh(): AppResult<Devices> = snapshot.read {
        call {
            val answer = api.devices()
            Devices(answer.connections.map { it.toDomain() }, answer.installs.map { it.toDomain() })
        }
    }

    override suspend fun updateScopes(id: Uuid, scopes: List<String>): AppResult<Connection> = snapshot.change(
        save = { call { api.updateScopes(id, UpdateScopesRequest(scopes.map { it.toWireScope() })).toDomain() } },
    ) { changed ->
        copy(connections = connections.map { if (it.id == id) changed else it })
    }

    override suspend fun revoke(id: Uuid) = snapshot.change({ call { api.revokeConnection(id) } }) {
        copy(connections = connections.filterNot { it.id == id })
    }

    override suspend fun itmoEnded(id: Uuid) = snapshot.change({ call { api.connectionItmoEnded(id) } }) {
        copy(connections = connections.filterNot { it.id == id && it.revokedAt != null })
    }

    override suspend fun itmoClosed(id: Uuid) = snapshot.change({ call { api.connectionItmoClosed(id) } }) {
        copy(connections = connections.map {
            if (it.id != id) it else it.copy(itmo = null, health = ItmoHealth.CLOSED, itmoGrants = emptyList())
        })
    }

    override suspend fun signOutInstall(instanceId: Uuid) = snapshot.change({ call { api.signOutInstall(instanceId) } }) {
        copy(installs = installs.filterNot { it.instanceId == instanceId })
    }

    override suspend fun clearSessionData() = snapshot.clear()

    private suspend fun <T> call(request: suspend () -> T): AppResult<T> =
        backendCall(demo, backend, dispatchers, request)
}
