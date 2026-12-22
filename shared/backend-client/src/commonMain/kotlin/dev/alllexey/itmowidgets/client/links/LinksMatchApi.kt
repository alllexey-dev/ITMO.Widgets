package dev.alllexey.itmowidgets.client.links

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.http.BackendHttp
import dev.alllexey.itmowidgets.client.http.BackendRoute
import dev.alllexey.itmowidgets.client.http.jsonBody
import dev.alllexey.itmowidgets.client.json.UnknownTolerantEnumSerializer
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/** Audience suggestions for a proposed shared link only. Never send a private score connection here. */
interface LinksMatchApi {
    @Throws(BackendException::class, CancellationException::class)
    suspend fun matchSubjectLink(request: LinkMatchRequest): List<LinkMatchOption>
}

internal class KtorLinksMatchApi(private val http: BackendHttp) : LinksMatchApi {
    override suspend fun matchSubjectLink(request: LinkMatchRequest): List<LinkMatchOption> =
        http.call(
            BackendRoute(HttpMethod.Post, listOf("api", "links", "match"), body = jsonBody(request), patience = MATCH_PATIENCE),
            ListSerializer(LinkMatchOption.serializer()),
        )
}

/** Backend reads the whole workbook and the ISU lists first, up to about 20 seconds. */
private val MATCH_PATIENCE = 40.seconds

@Serializable
data class LinkMatchRequest(val subjectId: Long, val periodKey: String, val url: String) {
    override fun toString(): String = "LinkMatchRequest"
}

/** Absent counts are withheld, not zero. A suggestion never grants access. */
@Serializable
data class LinkMatchOption(
    val flowId: Long?,
    val audienceSize: Int?,
    val sheetPeople: Int?,
    val matched: Int?,
    val level: LinkMatchLevel,
    val reason: String?,
    val suggested: Boolean,
    val tie: Boolean,
)

@Serializable(with = LinkMatchLevelSerializer::class)
enum class LinkMatchLevel { STRONG, PARTIAL, NONE, UNKNOWN }

internal object LinkMatchLevelSerializer :
    UnknownTolerantEnumSerializer<LinkMatchLevel>("LinkMatchLevel", LinkMatchLevel.entries, LinkMatchLevel.UNKNOWN)
