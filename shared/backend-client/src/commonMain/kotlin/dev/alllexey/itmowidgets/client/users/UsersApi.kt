package dev.alllexey.itmowidgets.client.users

import dev.alllexey.itmowidgets.client.common.UserData
import dev.alllexey.itmowidgets.client.common.UserProfile
import dev.alllexey.itmowidgets.client.error.BackendException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Users (routes under `/api/users`): profiles, lookup, the viewer's privacy settings, identity and consent.
 * Semantics are in Backend's `privacy.md`, `friendships.md` and `connections.md` contracts.
 *
 * Every [UserData] carries capabilities computed for the authenticated viewer, never the owner's audiences; every
 * [UserProfile] is relative to the viewer. Not mirrored: `GET /api/users/me/roles` (the web version reads it, the
 * apps do not); `GET /api/users/me/restrictions` belongs to the links area.
 */
interface UsersApi {

    /** `GET /api/users/{isu}`. A self profile is `NONE` with every capability; 404 for an unregistered ISU. */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun userProfile(isu: Int): UserProfile

    /**
     * `GET /api/users/{isu}/friends`: the owner's accepted friends, each relative to the viewer. 403 when the
     * owner's friends audience excludes the viewer (`canViewFriends`); pending requests are never listed.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun userFriends(isu: Int): List<UserProfile>

    /** `POST /api/users/lookup`; see [UserLookupRequest] for the limits. Creates no account. */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun lookupUsers(request: UserLookupRequest): UserLookupResponse

    /** `GET /api/users/me/privacy`. */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun myPrivacySettings(): UserPrivacySettings

    /**
     * `PUT /api/users/me/privacy`: replaces all three audiences and returns the saved settings. Backend answers a
     * missing, `null` or unknown audience with 400 and changes nothing.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun updateMyPrivacySettings(settings: UserPrivacySettings): UserPrivacySettings

    /**
     * `PUT /api/users/me/id-token`: stores the name, picture and groups of the caller's id token. An id token of
     * another ISU is 409 `business_rule_violation`. Backend's confirmation text is not returned.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun updateIdTokenData(request: IdTokenRequest)

    /**
     * `GET /api/users/me/data`: the viewer's own data with every capability `true`; `name` is empty until
     * [updateIdTokenData] ran.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun myUserData(): UserData

    /**
     * `PUT /api/users/me/consent`: the user turned the services on with consent [request]'s version; enrolls the
     * user. Until then every other bearer route but device registration answers 403 `not_enrolled`.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun updateConsent(request: ConsentRequest)

    /**
     * `DELETE /api/users/me`: deletes the caller's account; Backend's confirmation text is not returned. Backend
     * takes only a recent sign-in (ITMO.ID `auth_time` within `itmowidgets.account.recent-auth`, default 10 minutes),
     * and a refresh keeps the first sign-in's `auth_time`, so the call is sent with [accessToken] of a fresh ITMO.ID
     * sign-in made right before it instead of the session's token; the caller signs out after it. An older sign-in or
     * a token without `auth_time` is 403 `recent_sign_in_required`, an account that does not exist (or never turned
     * the services on) 403 `not_enrolled`, a missing or invalid token [BackendException.Unauthorized]. A blank
     * [accessToken] goes without a token and is that 401; the session's token is never sent instead.
     */
    @Throws(BackendException::class, CancellationException::class)
    suspend fun deleteMe(accessToken: String)
}
