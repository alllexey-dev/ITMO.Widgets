package dev.alllexey.itmowidgets.client

/**
 * The ITMO.ID access token for Backend, asked once per request.
 *
 * With `null` or a blank token (the signed-out state, an ended session) a public route goes without an
 * `Authorization` header, and every other call fails with
 * [dev.alllexey.itmowidgets.client.error.BackendException.Unauthorized] without a request. The client never refreshes on 401: a source that refreshes does so before it returns. A source that throws
 * sends no request; the call fails with [dev.alllexey.itmowidgets.client.error.BackendException.Transport] keeping
 * the thrown exception as the cause, and a `CancellationException` passes through unchanged.
 */
fun interface AccessTokenSource {
    @Throws(Exception::class)
    suspend fun accessToken(): String?
}
