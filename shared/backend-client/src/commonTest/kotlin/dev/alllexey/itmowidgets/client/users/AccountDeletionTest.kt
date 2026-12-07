package dev.alllexey.itmowidgets.client.users

import dev.alllexey.itmowidgets.client.AccessTokenSource
import dev.alllexey.itmowidgets.client.contract.VendoredContract
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.support.MockBackend
import dev.alllexey.itmowidgets.client.support.errorEnvelope
import dev.alllexey.itmowidgets.client.support.json
import dev.alllexey.itmowidgets.client.support.runSuspend
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** `DELETE /api/users/me` ([UsersApi.deleteMe]) against Backend's answers. */
class AccountDeletionTest {

    @Test
    fun deletedAccountReturns() = runSuspend {
        val body = VendoredContract.read("http/users/deleteMyAccount.json")
        val backend = MockBackend { json(HttpStatusCode.OK, body) }

        backend.client.users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN)
    }

    @Test
    fun theFreshTokenGoesInsteadOfTheSessionOne() = runSuspend {
        var asked = 0
        val backend = MockBackend(tokens = AccessTokenSource { asked++; "session.token" })

        backend.client.users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN)

        assertEquals("Bearer ${SyntheticUsers.FRESH_ACCESS_TOKEN}", backend.lastRequest.headers[HttpHeaders.Authorization])
        assertEquals(0, asked)
    }

    @Test
    fun aBlankTokenGoesWithoutOneAndIsUnauthorized() = runSuspend {
        val backend = MockBackend(tokens = AccessTokenSource { "session.token" }) {
            json(HttpStatusCode.Unauthorized, errorEnvelope("unauthorized"))
        }

        assertFailsWith<BackendException.Unauthorized> { backend.client.users.deleteMe(" ") }

        assertNull(backend.lastRequest.headers[HttpHeaders.Authorization])
    }

    @Test
    fun staleSignInIsForbiddenWithItsCode() = runSuspend {
        val backend = MockBackend { json(HttpStatusCode.Forbidden, errorEnvelope("recent_sign_in_required")) }

        val error = assertFailsWith<BackendException.Forbidden> {
            backend.client.users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN)
        }

        assertEquals("recent_sign_in_required", error.code)
    }

    @Test
    fun noAccountIsForbiddenAsNotEnrolled() = runSuspend {
        val backend = MockBackend { json(HttpStatusCode.Forbidden, errorEnvelope("not_enrolled")) }

        val error = assertFailsWith<BackendException.Forbidden> {
            backend.client.users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN)
        }

        assertEquals("not_enrolled", error.code)
    }

    @Test
    fun missingCredentialsAreUnauthorized() = runSuspend {
        val body = VendoredContract.read("errors/unauthorized.json")
        val backend = MockBackend { json(HttpStatusCode.Unauthorized, body) }

        assertFailsWith<BackendException.Unauthorized> { backend.client.users.deleteMe(SyntheticUsers.FRESH_ACCESS_TOKEN) }
    }
}
