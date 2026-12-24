package dev.alllexey.itmowidgets.client.recap

import dev.alllexey.itmowidgets.client.http.BackendHttp
import dev.alllexey.itmowidgets.client.http.BackendRoute
import io.ktor.http.HttpMethod

internal class KtorRecapApi(private val http: BackendHttp) : RecapApi {

    override suspend fun recap2026(): Recap =
        http.call(BackendRoute(HttpMethod.Get, listOf("api", "recap", "2026")), Recap.serializer())
}
