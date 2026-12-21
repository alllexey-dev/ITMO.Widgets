package dev.alllexey.itmowidgets.core.network

import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

class BackendProbeEngineTest {
    @Test
    fun noNativeRedirectsAuthenticationCookiesCacheOrRetries() {
        val client = OkHttpClient.Builder().apply { anonymousProbes() }.build()
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertFalse(client.retryOnConnectionFailure)
        assertSame(Authenticator.NONE, client.authenticator)
        assertSame(Authenticator.NONE, client.proxyAuthenticator)
        assertSame(CookieJar.NO_COOKIES, client.cookieJar)
        assertNull(client.cache)
    }
}
