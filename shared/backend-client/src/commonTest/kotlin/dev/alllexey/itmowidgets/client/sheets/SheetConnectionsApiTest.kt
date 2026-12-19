package dev.alllexey.itmowidgets.client.sheets

import dev.alllexey.itmowidgets.client.contract.VendoredContract
import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.support.MockBackend
import dev.alllexey.itmowidgets.client.support.RouteCase
import dev.alllexey.itmowidgets.client.support.assertRequest
import dev.alllexey.itmowidgets.client.support.errorEnvelope
import dev.alllexey.itmowidgets.client.support.json
import dev.alllexey.itmowidgets.client.support.ok
import dev.alllexey.itmowidgets.client.support.runSuspend
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

object SheetConnectionsRouteCases {
    const val TAG = "\"00000000-0000-4000-8000-000000000791:0\""
    const val NEXT = "\"00000000-0000-4000-8000-000000000791:1\""
    val request = PutSheetConnectionRequest(
        SheetConnection(
            format = 2,
            sheetId = "synthetic_sheet_id_42",
            linkId = null,
            tabGid = 0,
            keyColumn = 1,
            choice = SheetConnectionChoice.AUTO,
            formula = SheetConnectionFormula("direct", SheetConnectionNode("cell", 0, 3, "1".repeat(64)), null),
            official = null,
        ),
    )
    val get = RouteCase("sheetConnections") { sheetConnections.sheetConnections() }
    val put = RouteCase("putSheetConnection") { sheetConnections.putSheetConnection(42, "2026-1", TAG, request) }
    val delete = RouteCase("deleteSheetConnection") { sheetConnections.deleteSheetConnection(42, "2026-1", NEXT) }
    val all = listOf(get, put, delete)
}

class SheetConnectionsApiTest {
    private val cases = SheetConnectionsRouteCases
    private val path = "/api/sheets/connections"

    @Test
    fun writesSendOneConditionAndOnlyPutHasABody() = runSuspend {
        cases.get.assertRequest(HttpMethod.Get, path)
        cases.put.assertRequest(
            HttpMethod.Put,
            "$path/42/2026-1",
            body = VendoredContract.read("requests/PutSheetConnectionRequest.json"),
        )
        cases.delete.assertRequest(HttpMethod.Delete, "$path/42/2026-1")

        val backend = MockBackend { ok(VendoredContract.read("http/sheets/sheetConnections.json")) }
        cases.all.forEach { it.call(backend.client) }
        assertEquals(
            listOf(null, listOf(cases.TAG), listOf(cases.NEXT)),
            backend.requests.map { it.headers.getAll(HttpHeaders.IfMatch) },
        )
        assertFalse(cases.request.toString().contains(cases.request.connection.sheetId))
    }

    @Test
    fun invalidEditDoesNotLeaveTheDevice() = runSuspend {
        val backend = MockBackend()
        val api = backend.client.sheetConnections
        for (invalid in listOf("*", "W/${cases.TAG}", "${cases.TAG},${cases.NEXT}", cases.TAG + "\r\nX: value")) {
            assertFailsWith<BackendException.Contract> { api.deleteSheetConnection(42, "2026-1", invalid) }
        }
        assertFailsWith<BackendException.Contract> { api.deleteSheetConnection(0, "2026-1", cases.TAG) }
        assertFailsWith<BackendException.Contract> { api.putSheetConnection(42, "../", cases.TAG, cases.request) }
        assertTrue(backend.requests.isEmpty())
    }

    @Test
    fun noAutomaticRetryOnConflict() = runSuspend {
        val backend = MockBackend { json(HttpStatusCode.Conflict, errorEnvelope("conflict")) }
        val error = assertFailsWith<BackendException.Http> { cases.put.call(backend.client) }
        assertEquals(409, error.status)
        assertEquals("conflict", error.code)
        assertEquals(cases.TAG, backend.lastRequest.headers[HttpHeaders.IfMatch])
    }

    @Test
    fun disabledMustBeAnExplicitEmptySnapshot() = runSuspend {
        val off = """{"success":true,"data":{"enabled":false,"generation":null,"revision":0,"entries":[]}}"""
        val snapshot = MockBackend { ok(off) }.client.sheetConnections.sheetConnections()
        assertFalse(snapshot.enabled)
        assertNull(snapshot.generation)
        val valid = VendoredContract.read("http/sheets/sheetConnections.json")
        for (bad in listOf(
            off.replace("false", "true"),
            off.replace(":0,", ":1,"),
            valid.replace("\"enabled\": true", "\"enabled\": false"),
            valid.replace("\"format\": 2", "\"format\": 3"),
            valid.replace("AUTO", "NEW"),
            valid.replace("direct", "unrecognised"),
            valid.replace("cell", "unknown"),
        )) {
            assertFailsWith<BackendException.Contract> { MockBackend { ok(bad) }.client.sheetConnections.sheetConnections() }
        }
    }
}
