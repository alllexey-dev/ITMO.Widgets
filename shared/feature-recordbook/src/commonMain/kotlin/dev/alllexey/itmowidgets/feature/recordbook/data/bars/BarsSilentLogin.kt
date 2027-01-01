package dev.alllexey.itmowidgets.feature.recordbook.data.bars

/**
 * Re-issues a BARS authorization code from the ITMO.ID session the app's WebView already holds. The platform supplies
 * it (Android: the headless `BarsWebSilentLogin`).
 */
interface BarsSilentLogin {
    /**
     * Null when ITMO.ID wants the user: its session ended.
     *
     * @throws BarsFailure when the network or ITMO.ID failed, or the flow did not finish in time: the session may still
     * be alive, so a retry can succeed.
     */
    suspend fun authorizationCode(state: String): String?
}
