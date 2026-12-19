package dev.alllexey.itmowidgets.feature.schedule.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.settings.WidgetThemeSource
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.schedule.data.widget.ScheduleWidgetDataProvider
import dev.alllexey.itmowidgets.feature.schedule.data.widget.ScheduleWidgetLoadResult
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.CardsWidgetPageStore
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelection
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshot
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshotStore
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.currentPages
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.nextReset
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.ScheduleWidgetProviders
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.Koin

class ScheduleWidgetUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // WorkManager can run a worker before `Application.onCreate()` has started Koin.
        ScheduleWidgetUpdate(KoinStarter.ensureStarted(applicationContext), applicationContext).run(refresh = true)
        return Result.success()
    }
}

/**
 * One update of the schedule widgets: select (after a fetch with [run]'s `refresh`), store, draw, and plan the next
 * one: the next boundary through the worker and, while a countdown or the `сейчас` line runs, the next minute from
 * the cache.
 */
internal class ScheduleWidgetUpdate(koin: Koin, private val context: Context) {
    // Resolved on first use: without placed widgets the update stops before it reads the graph.
    private val dataProvider: ScheduleWidgetDataProvider by lazy { koin.get() }
    private val store: ScheduleWidgetSnapshotStore by lazy { koin.get() }
    private val diagnostics: AppDiagnostics by lazy { koin.get() }
    private val themes: WidgetThemeSource by lazy { koin.get() }
    private val time: AcademicTimeProvider by lazy { koin.get() }
    private val cardsPages: CardsWidgetPageStore by lazy { koin.get() }

    suspend fun run(refresh: Boolean) {
        val singleIds = ScheduleWidgetProviders.singleLessonIds(context)
        val dayIds = ScheduleWidgetProviders.dayIds(context)
        // The classic list draws no clock: a minute tick (refresh = false) leaves it alone.
        val listIds = if (refresh) ScheduleWidgetProviders.listIds(context) else ScheduleWidgetProviders.NONE
        val cardsIds = ScheduleWidgetProviders.cardsIds(context)
        if (singleIds.isEmpty() && dayIds.isEmpty() && listIds.isEmpty() && cardsIds.isEmpty()) {
            ScheduleWidgetWork.cancelIfUnused(context)
            return
        }

        val generation = store.currentGeneration()
        var observed = publication.withLock { refreshRevision }
        var selection = load(refresh)
        while (true) {
            val theme = themes.current()
            val now = time.now()
            val pages = cardsPages.currentPages(cardsIds, now, time.timeZone)
            val reset = cardsPages.nextReset(cardsIds, now, time.timeZone)
            publication.withLock {
                if (store.currentGeneration() != generation) return
                if (observed != refreshRevision) {
                    // A completed refresh owns both the snapshot and the alarms. Never replace it with a
                    // delayed minute tick or fallback. A second worker may have fetched newer data, though.
                    if (!refresh || selection == null) return
                    observed = refreshRevision
                    return@withLock
                }

                val selected = selection?.snapshot ?: fallbackSnapshot()
                currentCoroutineContext().ensureActive()
                // The old tick must see this revision even if the worker is cancelled
                // on the way back from the IO dispatcher after replacing the file.
                val written = withContext(NonCancellable) {
                    store.writeIfCurrent(selected, generation).also { saved ->
                        if (saved && refresh && selection != null) refreshRevision++
                    }
                }
                if (!written) return
                currentCoroutineContext().ensureActive()
                // Re-check persisted gates/expiry immediately before either widget type renders.
                val snapshot = store.read()
                currentCoroutineContext().ensureActive()
                if (store.currentGeneration() != generation) return
                ScheduleWidgetProviders.render(context, snapshot, theme, now, singleIds, dayIds, listIds, cardsIds, pages)
                if (refresh) {
                    ScheduleWidgetWork.scheduleNext(context, selection?.nextUpdateDelay ?: ScheduleWidgetSelector.PERIODIC_UPDATE_DELAY)
                }
                // A turned cards widget needs one more tick to return to its first page.
                when {
                    snapshot.isLive && (singleIds.isNotEmpty() || dayIds.isNotEmpty() || cardsIds.isNotEmpty()) ->
                        ScheduleWidgetWork.scheduleTick(context, untilNextMinute(now.toEpochMilliseconds()))
                    reset != null -> ScheduleWidgetWork.scheduleTick(context, reset + TICK_LATENESS_MILLIS.milliseconds)
                    else -> ScheduleWidgetWork.cancelTick(context)
                }
                return
            }
            // Overlapping workers: reselect from the current cache, including the boundary delay, without
            // repeating the network request or blocking another publication.
            selection = load(refresh = false) ?: return
        }
    }

    private suspend fun load(refresh: Boolean): ScheduleWidgetSelection? = try {
        when (val result = dataProvider.load(refresh)) {
            is ScheduleWidgetLoadResult.Available -> result.selection
            ScheduleWidgetLoadResult.Unavailable -> {
                diagnostics.warn(TAG, "Schedule refresh failed and nothing is cached; keeping the last snapshot")
                null
            }
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        diagnostics.warn(TAG, "Widget update failed; keeping the last snapshot", error)
        null
    }

    private suspend fun fallbackSnapshot(): ScheduleWidgetSnapshot {
        val previous = try {
            store.read().withoutPendingSport()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
        return previous?.takeIf { it.canBeShownWhenRefreshFails() } ?: ScheduleWidgetSnapshot.error()
    }

    /** Just past the next whole minute, so the text changes with the clock in the status bar. */
    private fun untilNextMinute(nowMillis: Long): Duration {
        val minute = 1.minutes.inWholeMilliseconds
        return (minute - nowMillis % minute + TICK_LATENESS_MILLIS).milliseconds
    }

    private companion object {
        // The minute receiver and WorkManager create different instances for the same file and launcher.
        val publication = Mutex()
        var refreshRevision = 0L

        const val TAG = "ScheduleWidget"
        const val TICK_LATENESS_MILLIS = 500L
    }
}
