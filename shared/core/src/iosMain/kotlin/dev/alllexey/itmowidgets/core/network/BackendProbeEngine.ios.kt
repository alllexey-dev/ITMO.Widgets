package dev.alllexey.itmowidgets.core.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSURLSessionConfiguration

/** Use Ktor's own Darwin delegate, which refuses native redirects, not a preconfigured URLSession. */
internal actual fun backendProbeEngine(): HttpClientEngine = Darwin.create {
    configureSession { anonymousProbes() }
}

internal fun NSURLSessionConfiguration.anonymousProbes() {
    statelessSession()
    URLCredentialStorage = null
    HTTPAdditionalHeaders = null
}
