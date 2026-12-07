package dev.alllexey.itmowidgets.feature.sport.data.repository

import dev.alllexey.itmowidgets.client.error.BackendException
import dev.alllexey.itmowidgets.client.sport.SportApi
import dev.alllexey.itmowidgets.client.sport.model.SportAttemptReportRequest
import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.services.BackendGate
import kotlinx.coroutines.CancellationException

/**
 * Sends one queued sport attempt report to Backend (`POST /api/sport/attempts/report`). The demo and a missing
 * opt-in send nothing and drop it. Backend's answer decides what is left to do: stored or refused for good is done,
 * no answer (or a server error or a missing bearer, which a later run may not hit) is tried again.
 */
class SportAttemptReportSender(
    private val api: SportApi,
    private val backend: BackendGate,
    private val demo: DemoMode,
    private val diagnostics: AppDiagnostics,
) {
    enum class Delivery { SENT, DROPPED, RETRY }

    suspend fun send(report: SportAttemptReportRequest): Delivery {
        if (demo.isActive() || !backend.mayCallBackend()) return Delivery.DROPPED
        return try {
            api.reportSportAttempt(report)
            Delivery.SENT
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: BackendException) {
            when {
                error is BackendException.Transport || error is BackendException.Unauthorized -> Delivery.RETRY
                error is BackendException.Http && (error.status >= 500 || error.status == 429) -> Delivery.RETRY
                else -> {
                    // 400, 403, 404 or a broken answer: the same report would fail again.
                    diagnostics.warn(TAG, "Sport attempt report refused: ${error.message}")
                    Delivery.DROPPED
                }
            }
        }
    }

    private companion object {
        const val TAG = "SportAttemptReport"
    }
}
