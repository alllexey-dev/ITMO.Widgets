package dev.alllexey.itmowidgets.client.sheets

import dev.alllexey.itmowidgets.client.contract.RequestClaim
import dev.alllexey.itmowidgets.client.contract.ResponseClaim
import dev.alllexey.itmowidgets.client.contract.assertAreaClaims
import dev.alllexey.itmowidgets.client.support.runSuspend
import kotlin.test.Test

/** Backend's vendored sheet rules fixtures (`claims/sheets.txt`): every answer decodes and re-encodes to its `data`. */
class SheetRulesVendoredFixturesTest {

    private val cases = SheetConnectionsRouteCases

    private val responses = listOf(
        ResponseClaim("http/sheets/sheetRule.json", SheetRuleResponse.serializer()) {
            sheets.sheetRule(SheetRulesRouteCases.linkId)
        },
        ResponseClaim("http/sheets/requestSheetRule.json", SheetRuleResponse.serializer()) {
            sheets.requestSheetRule(SheetRulesRouteCases.linkId)
        },
        ResponseClaim("http/sheets/sheetConnections.json", SheetConnections.serializer()) {
            sheetConnections.sheetConnections()
        },
        ResponseClaim("http/sheets/putSheetConnection.json", SheetConnections.serializer()) {
            sheetConnections.putSheetConnection(42, "2026-1", cases.TAG, cases.request)
        },
        ResponseClaim("http/sheets/deleteSheetConnection.json", SheetConnections.serializer()) {
            sheetConnections.deleteSheetConnection(42, "2026-1", cases.NEXT)
        },
    )

    private val requests = listOf(
        RequestClaim("requests/PutSheetConnectionRequest.json", PutSheetConnectionRequest.serializer()),
    )

    @Test
    fun everyClaimDecodesAndRoundTrips() = runSuspend { assertAreaClaims("sheets", responses, requests) }
}
