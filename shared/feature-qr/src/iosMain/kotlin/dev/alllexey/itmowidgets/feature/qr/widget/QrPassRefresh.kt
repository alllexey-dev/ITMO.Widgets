package dev.alllexey.itmowidgets.feature.qr.widget

import dev.alllexey.itmowidgets.core.demo.DemoMode
import dev.alllexey.itmowidgets.core.platform.PlacedWidgetKinds
import dev.alllexey.itmowidgets.core.platform.placedKinds
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.SessionTokenStore
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.core.work.outcomeOf
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeRepository
import dev.alllexey.itmowidgets.feature.qr.domain.QrCodeSnapshot
import kotlin.time.Clock

/**
 * The background runner's QR step, what Android's hourly `QrWidgetUpdateWorker` does: while a QR widget is placed, a
 * pass older than [QrCodeSnapshot.FRESH_MILLIS] on the wall [clock] (or no pass yet) is fetched again and published to
 * the widget at once ([QrPassSnapshotWriter.publish]). A failed fetch keeps the last pass on the widget and asks for a
 * retry.
 *
 * Skipped in the demo, without a session, and when WidgetKit lists no QR widget among the placed ones; a list
 * WidgetKit could not give does not skip, since one request an hour costs less than a stale pass at the turnstile.
 * The pass's age is the step's own period: a fresh pass makes no request, so My ITMO sees at most one an hour.
 */
class QrPassRefresh(
    private val repository: QrCodeRepository,
    private val writer: QrPassSnapshotWriter,
    private val sessionTokens: SessionTokenStore,
    private val demo: DemoMode,
    private val widgets: PlacedWidgetKinds,
    private val clock: Clock,
) {
    suspend fun run(): CheckOutcome {
        if (demo.isActive() || !sessionTokens.hasRefreshToken()) return CheckOutcome.SKIPPED
        val placed = widgets.placedKinds()
        if (placed != null && QrPassSnapshotWriter.QR_WIDGET_KIND !in placed) return CheckOutcome.SKIPPED
        val last = repository.lastQr()
        if (last != null && clock.now().toEpochMilliseconds() - last.savedAtMillis < QrCodeSnapshot.FRESH_MILLIS) {
            return CheckOutcome.DONE
        }
        return when (val result = repository.refreshQrHex(force = true)) {
            is AppResult.Success -> {
                writer.publish()
                CheckOutcome.DONE
            }
            is AppResult.Failure -> outcomeOf(listOf(result.error))
        }
    }
}
