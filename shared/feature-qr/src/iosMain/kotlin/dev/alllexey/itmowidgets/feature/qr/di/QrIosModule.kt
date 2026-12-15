package dev.alllexey.itmowidgets.feature.qr.di

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.platform.PlacedWidgetKinds
import dev.alllexey.itmowidgets.core.work.RefreshStep
import dev.alllexey.itmowidgets.core.work.RefreshStepKeys
import dev.alllexey.itmowidgets.feature.qr.widget.QrPassRefresh
import dev.alllexey.itmowidgets.feature.qr.widget.QrPassSnapshotWriter
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * The iOS side of the QR pass, beside [qrModule]: the App Group snapshot the QR widget reads. The writer starts with
 * the graph and follows the pass and the QR widget options for the life of the app process, on the main queue
 * (WidgetKit reloads are asked there); the repository does its own file work on the IO dispatcher.
 *
 * The background runner's step under [RefreshStepKeys.QR_PASS] fetches a stale pass while WidgetKit lists a QR widget
 * among [widgets] ([QrPassRefresh]). It runs on every wake with [Duration.ZERO]: the pass's own age limits the requests.
 */
fun qrIosModule(widgets: PlacedWidgetKinds): Module = module {
    single(createdAtStart = true) {
        QrPassSnapshotWriter(get(), get(), get(), get(), get(), get(), get()).also { writer ->
            writer.launchIn(CoroutineScope(SupervisorJob() + get<AppDispatchers>().main))
        }
    }
    single { QrPassRefresh(get(), get(), get(), get(), widgets, get()) }
    single(named(RefreshStepKeys.QR_PASS)) {
        val refresh = get<QrPassRefresh>()
        RefreshStep(RefreshStepKeys.QR_PASS, Duration.ZERO) { refresh.run() }
    }
}
