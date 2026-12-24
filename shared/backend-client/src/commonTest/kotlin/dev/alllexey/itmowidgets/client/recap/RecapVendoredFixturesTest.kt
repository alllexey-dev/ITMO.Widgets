package dev.alllexey.itmowidgets.client.recap

import dev.alllexey.itmowidgets.client.contract.ResponseClaim
import dev.alllexey.itmowidgets.client.contract.assertAreaClaims
import dev.alllexey.itmowidgets.client.support.runSuspend
import kotlin.test.Test

/**
 * Backend's vendored answers of the year recap (`claims/recap.txt`), shown and hidden: they decode through [RecapApi]
 * and re-encode to the fixture's `data`.
 */
class RecapVendoredFixturesTest {

    private val responses = listOf("http/recap/recap2026.json", "http/recap/recap2026Hidden.json").map { path ->
        ResponseClaim(path, Recap.serializer()) { recap.recap2026() }
    }

    @Test
    fun everyClaimDecodesAndRoundTrips() = runSuspend { assertAreaClaims("recap", responses, emptyList()) }
}
