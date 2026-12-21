package dev.alllexey.itmowidgets.core.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.OkHttpClient

internal actual fun backendProbeEngine(): HttpClientEngine = OkHttp.create {
    config { anonymousProbes() }
}

internal fun OkHttpClient.Builder.anonymousProbes() {
    followRedirects(false)
    followSslRedirects(false)
    retryOnConnectionFailure(false)
    authenticator(Authenticator.NONE)
    proxyAuthenticator(Authenticator.NONE)
    cookieJar(CookieJar.NO_COOKIES)
    cache(null)
}
