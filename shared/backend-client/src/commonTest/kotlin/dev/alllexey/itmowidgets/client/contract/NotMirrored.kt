package dev.alllexey.itmowidgets.client.contract

import io.ktor.http.HttpMethod

/**
 * Backend operations the client deliberately does not mirror. [path] is an OpenAPI template, or a prefix ending in
 * a double star segment that covers every operation below it; [method] `null` means every method. [fixtures] are the
 * vendored files
 * of those operations, `contract/`-relative, a trailing `/` covering a directory; they count as claimed.
 */
class NotMirroredRoute(
    val method: HttpMethod?,
    val path: String,
    val reason: String,
    val fixtures: List<String>,
) {
    fun covers(operation: Operation): Boolean {
        if (method != null && method != operation.method) return false
        return if (path.endsWith("/**")) {
            operation.path.startsWith(path.removeSuffix("**"))
        } else {
            operation.path == path
        }
    }

    fun claims(file: String): Boolean = fixtures.any { if (it.endsWith("/")) file.startsWith(it) else file == it }

    override fun toString(): String = "${method?.value ?: "*"} $path"
}

/** The not-mirrored list of `CONTRACT.md`; [ContractConformanceTest] fails when an entry no longer matches. */
object NotMirrored {
    val all: List<NotMirroredRoute> = listOf(
        NotMirroredRoute(
            method = null,
            path = "/api/moderation/**",
            reason = "no Kotlin consumer; moderators work in Web, which uses /api/admin",
            // http/moderation/moderationNotices.json is the author's own route, mirrored in `moderation`.
            fixtures = listOf(
                "http/moderation/decide.json",
                "http/moderation/moderationCases.json",
                "http/moderation/moderationSettings.json",
                "http/moderation/revokeRestriction.json",
                "http/moderation/updateModerationSettings.json",
                "http/moderation/userRestrictions.json",
                "requests/ModerationDecisionRequest.json",
                "requests/ModerationSettings.json",
            ),
        ),
        NotMirroredRoute(
            method = null,
            path = "/api/admin/**",
            reason = "Web only: the admin pages",
            fixtures = listOf("http/admin/"),
        ),
        NotMirroredRoute(
            method = null,
            path = "/api/pair/**",
            reason = "the client's side of pairing (create, claim, the identity JWKS); the apps open and approve under /api/users",
            fixtures = listOf(
                "http/connections/createPairChallenge.json",
                "http/connections/claimPairChallenge.json",
                "http/connections/claimPairChallengeIdentity.json",
                "http/connections/pairJwks.json",
            ),
        ),
        NotMirroredRoute(
            method = null,
            path = "/api/client/**",
            reason = "the connected clients' own routes (agent, MCP, web); the app's bearer is refused there",
            fixtures = listOf(
                "http/client/",
                "requests/ClientSignalsRequest.json",
                "requests/DeliveryDecisionRequest.json",
                "requests/RegisterDeliveryRequest.json",
                "requests/SportRejectedAttemptRequest.json",
            ),
        ),
        NotMirroredRoute(
            method = HttpMethod.Get,
            path = "/api/app/stats",
            reason = "the number of accounts, for the site",
            fixtures = listOf("http/app/appStats.json"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Get,
            path = "/api/app/version",
            reason = "the latest Android version as a bare string, kept for 2.0.x; the apps read /api/app/version-info",
            fixtures = listOf("http/app/latestAppVersion.json"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Get,
            path = "/api/schedule/friends",
            reason = "friends' day for the web cabinet; the apps read each friend's schedule",
            fixtures = listOf("http/schedule/friendsOnDay.json"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Get,
            path = "/api/nav",
            reason = "the site's header; the apps have their own navigation",
            fixtures = listOf("http/services/"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Get,
            path = "/api/users/me/roles",
            reason = "Web only: the apps have no role-dependent screen",
            fixtures = listOf("http/users/myRoles.json"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Post,
            path = "/api/sport/free-sign/entry/{id}/mark-satisfied",
            reason = "by entry ID, kept for released clients; the apps mark entries satisfied by lesson",
            fixtures = listOf("http/sport-free-sign/markSportFreeSignEntrySatisfied.json"),
        ),
        NotMirroredRoute(
            method = HttpMethod.Post,
            path = "/api/sport/auto-sign/entry/{id}/mark-satisfied",
            reason = "by entry ID, kept for released clients; the apps mark entries satisfied by lesson",
            fixtures = listOf("http/sport-auto-sign/markSportAutoSignEntrySatisfied.json"),
        ),
    )
}
