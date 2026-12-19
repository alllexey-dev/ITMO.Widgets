package dev.alllexey.itmowidgets.client.sheets

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.http.BackendBody
import dev.alllexey.itmowidgets.client.http.BackendHttp
import dev.alllexey.itmowidgets.client.http.BackendRoute
import dev.alllexey.itmowidgets.client.http.jsonBody
import io.ktor.http.HttpMethod
import kotlin.coroutines.cancellation.CancellationException

/**
 * Private settings, not shared links or analysis requests (`sheet-connections.md`). Each success carries
 * the complete snapshot. A 409 requires a new read: never resend with a different tag inside this client.
 */
interface SheetConnectionsApi {
    @Throws(BackendException::class, CancellationException::class)
    suspend fun sheetConnections(): SheetConnections

    @Throws(BackendException::class, CancellationException::class)
    suspend fun putSheetConnection(
        subjectId: Long,
        periodKey: String,
        ifMatch: String,
        request: PutSheetConnectionRequest,
    ): SheetConnections

    @Throws(BackendException::class, CancellationException::class)
    suspend fun deleteSheetConnection(subjectId: Long, periodKey: String, ifMatch: String): SheetConnections
}

internal class KtorSheetConnectionsApi(private val http: BackendHttp) : SheetConnectionsApi {
    private val path = listOf("api", "sheets", "connections")

    override suspend fun sheetConnections(): SheetConnections =
        http.call(BackendRoute(HttpMethod.Get, path), SheetConnections.serializer())

    override suspend fun putSheetConnection(
        subjectId: Long,
        periodKey: String,
        ifMatch: String,
        request: PutSheetConnectionRequest,
    ): SheetConnections = edit(HttpMethod.Put, subjectId, periodKey, ifMatch, jsonBody(request))

    override suspend fun deleteSheetConnection(subjectId: Long, periodKey: String, ifMatch: String): SheetConnections =
        edit(HttpMethod.Delete, subjectId, periodKey, ifMatch, null)

    private suspend fun edit(
        method: HttpMethod,
        subjectId: Long,
        periodKey: String,
        ifMatch: String,
        body: BackendBody?,
    ): SheetConnections {
        if (subjectId <= 0 || !SHEET_PERIOD.matches(periodKey) || !STRONG_TAG.matches(ifMatch)) {
            throw BackendException.Contract(IllegalArgumentException("Invalid sheet edit condition"))
        }
        val route = BackendRoute(method, path + subjectId.toString() + periodKey, body = body, ifMatch = ifMatch)
        return http.call(route, SheetConnections.serializer())
    }

    private companion object {
        val STRONG_TAG = Regex("\"[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}:(0|[1-9][0-9]{0,18})\"")
    }
}
