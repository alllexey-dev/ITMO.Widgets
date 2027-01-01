package dev.alllexey.itmowidgets.client.http

import io.ktor.http.HttpMethod
import io.ktor.util.reflect.TypeInfo
import io.ktor.util.reflect.typeInfo
import kotlin.time.Duration

/**
 * One Backend call. [segments] are the absolute path's raw segments, each percent-encoded on its own like a
 * Retrofit `@Path` (a `/` inside a segment stays inside it). [query] pairs with a `null` value are omitted.
 * [bearer] replaces the client's token source for this call only (the account deletion's fresh sign-in). [patience] is
 * how long an answer Backend takes its time over may be waited for; without it the engine's own timeouts apply.
 * [anonymous] routes answer everyone; any other is not sent without a token.
 */
internal class BackendRoute(
    val method: HttpMethod,
    val segments: List<String>,
    val query: List<Pair<String, String?>> = emptyList(),
    val body: BackendBody? = null,
    val bearer: String? = null,
    val ifMatch: String? = null,
    val patience: Duration? = null,
    val anonymous: Boolean = false,
) {
    override fun toString(): String = "BackendRoute($method /${segments.joinToString("/")})"
}

/** A JSON request body, encoded by [dev.alllexey.itmowidgets.client.json.BackendJson]; nulls are omitted. */
internal class BackendBody(val value: Any, val type: TypeInfo)

internal inline fun <reified T : Any> jsonBody(value: T): BackendBody = BackendBody(value, typeInfo<T>())
