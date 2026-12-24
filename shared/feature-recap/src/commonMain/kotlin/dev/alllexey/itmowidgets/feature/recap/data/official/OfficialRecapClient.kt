package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmoapi.myitmo.MyItmoClient
import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.network.isCausedByNetworkFailure
import dev.alllexey.itmowidgets.core.network.toMyItmoAppError
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.appResultOf
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.feature.recap.domain.OfficialRecap
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.io.readString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** What ITMO answered: the numbers read so far, and whether nothing failed on the way, so asking again adds nothing. */
internal class OfficialAnswer(val recap: OfficialRecap, val complete: Boolean)

/**
 * Reads the student's numbers from ITMO's own recap: the list of its pages from `actual.itmo.su`, with the My ITMO
 * token, then an animation per number from Yandex Cloud, without the token: the address is personal by itself.
 *
 * The one place outside MyItmoApi that asks ITMO (ADR 0054): the recap lives until January 20, 2027 and leaves the app
 * with this module. Addresses, bodies and Ktor's messages, which quote the address, never reach a log or an [AppError].
 */
class OfficialRecapClient internal constructor(
    private val client: HttpClient,
    private val itmo: MyItmoClient,
    private val demo: DemoMode,
    private val dispatchers: AppDispatchers,
) {

    constructor(itmo: MyItmoClient, demo: DemoMode, dispatchers: AppDispatchers) :
        this(officialRecapHttpClient(officialRecapEngine()), itmo, demo, dispatchers)

    /** Null when ITMO shows no recap to this student now. */
    internal suspend fun read(): AppResult<OfficialAnswer?> {
        if (demo.isActive()) return AppResult.Failure(AppError.DemoUnavailable)
        val token = when (val result = token()) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> return result
        }
        val relevant = get(MAX_LIST_BYTES) {
            url(RELEVANT_URL)
            bearerAuth(token)
            header(HttpHeaders.AcceptLanguage, "ru")
            header("x-app-version", APP_VERSION)
        }
        val addresses = when (relevant) {
            is AppResult.Success -> {
                if (!isCardList(relevant.value)) return AppResult.Failure(AppError.Unknown())
                recapAddresses(relevant.value) ?: return AppResult.Success(null)
            }
            is AppResult.Failure -> return relevant
        }
        val answers = coroutineScope {
            addresses.map { (number, address) ->
                async { number to get(MAX_ANIMATION_BYTES) { url(address.toString()) } }
            }.awaitAll()
        }
        val numbers = withContext(dispatchers.default) {
            answers.associate { (number, answer) -> number to answer.valueOrNull()?.let { recapNumber(number, it) } }
        }
        val failed = answers.firstNotNullOfOrNull { (_, answer) -> answer as? AppResult.Failure }
        // Nothing at all came: the caller says why instead of keeping an empty recap.
        if (failed != null && numbers.values.all { it == null }) return failed
        return AppResult.Success(OfficialAnswer(numbers.toOfficialRecap(), complete = failed == null))
    }

    private suspend fun token(): AppResult<String> {
        val token = appResultOf({ it.toMyItmoAppError() }) {
            withContext(dispatchers.io) { itmo.tokens.run { if (isRefreshTokenExpired()) null else validAccessToken() } }
        }
        return when (token) {
            is AppResult.Success -> token.value?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.Unauthorized)
            is AppResult.Failure -> token
        }
    }

    private suspend fun get(maxBytes: Long, request: HttpRequestBuilder.() -> Unit): AppResult<JsonElement> =
        when (val answer = appResultOf(::withoutAddress) { withContext(dispatchers.io) { exchange(maxBytes, request) } }) {
            is AppResult.Success -> answer.value
            is AppResult.Failure -> answer
        }

    private suspend fun exchange(maxBytes: Long, request: HttpRequestBuilder.() -> Unit): AppResult<JsonElement> =
        client.prepareGet(request).execute { response ->
            val status = response.status
            when {
                status.isSuccess() -> {
                    val channel = response.bodyAsChannel()
                    val body = channel.readBuffer(maxBytes + 1)
                    if (body.size > maxBytes) {
                        // The rest is not drained.
                        channel.cancel()
                        AppResult.Failure(AppError.Unknown())
                    } else {
                        AppResult.Success(Json.parseToJsonElement(body.readString()))
                    }
                }
                status.value == 401 -> AppResult.Failure(AppError.Unauthorized)
                status.value == 429 || status.value >= 500 -> AppResult.Failure(AppError.Network)
                else -> AppResult.Failure(AppError.Unknown())
            }
        }

    private fun withoutAddress(failure: Exception): AppError =
        if (failure.isCausedByNetworkFailure()) AppError.Network else AppError.Unknown()

    private companion object {
        const val RELEVANT_URL = "https://actual.itmo.su/v1/misc/relevant"

        /** The recap needs ITMO's app 4.14; an older or missing version gets a card that asks to update instead. */
        const val APP_VERSION = "4.14.0"
        const val MAX_LIST_BYTES = 2L * 1024 * 1024
        const val MAX_ANIMATION_BYTES = 2L * 1024 * 1024
    }
}

/** No cookies and no redirects: neither the token nor the personal address goes anywhere but to its own host. */
internal fun officialRecapHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 20_000
        requestTimeoutMillis = 40_000
    }
}
