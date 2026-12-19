package dev.alllexey.itmowidgets.feature.schedule.work

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.diagnostics.AppDiagnostics
import dev.alllexey.itmowidgets.core.lesson.LessonDay
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.settings.WidgetTheme
import dev.alllexey.itmowidgets.core.settings.WidgetThemeSource
import dev.alllexey.itmowidgets.core.storage.AppDirectories
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.testing.PreferenceStores
import dev.alllexey.itmowidgets.core.testing.RecordingDiagnostics
import dev.alllexey.itmowidgets.core.testing.testAppDispatchers
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.core.work.unusedPort
import dev.alllexey.itmowidgets.feature.schedule.data.widget.ScheduleWidgetDataProvider
import dev.alllexey.itmowidgets.feature.schedule.data.widget.ScheduleWidgetSnapshotStoreImpl
import dev.alllexey.itmowidgets.feature.schedule.domain.ScheduleDays
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.CardsWidgetPageStore
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewLabels
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.SchedulePreviewScenario
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSelector
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshot
import dev.alllexey.itmowidgets.feature.schedule.domain.widget.ScheduleWidgetSnapshotStore
import dev.alllexey.itmowidgets.feature.schedule.ui.widget.DayTimelineWidgetProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A real day widget, selector, JSON store and alarms. Only the schedule source and the timing are synthetic. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ScheduleWidgetUpdateRaceTest {
    @get:Rule val temporary = TemporaryFolder()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val manager get() = AppWidgetManager.getInstance(context)
    private val time = FixedAcademicTime(LocalDateTime(2026, 9, 7, 8, 30))
    private val selector = ScheduleWidgetSelector()
    private val sample = SchedulePreviewScenario(selector).days(
        SchedulePreviewLabels("Физика", "", "", "", "", "", "", "Иванов И. И."),
    ).first()
    private val lecture = sample.copy(lessons = listOf(sample.lessons.first().copy(room = "1404")))
    private val practice = sample.copy(lessons = listOf(sample.lessons.first().copy(typeId = 3, room = "1506", end = LocalTime(8, 45))))
    private val dispatcher = UnconfinedTestDispatcher()
    private val id = 42
    private lateinit var graph: KoinApplication
    private lateinit var store: ScheduleWidgetSnapshotStoreImpl

    private var cached = practice
    private var beforeEmit: suspend () -> Unit = {}
    private var beforeTheme: suspend () -> Unit = {}
    private var afterWrite: suspend () -> Unit = {}
    private var refreshDays: suspend () -> Unit = { cached = lecture }

    @Before
    fun bind() {
        val prefs = PreferenceStores()
        val gate = FakeBackendGate(optedIn = false)
        val tokens = FakeSessionTokenStore()
        val directories = object : AppDirectories {
            override val noBackup = temporary.root.toOkioPath()
            override val files get() = noBackup
            override val cache get() = noBackup
        }
        store = ScheduleWidgetSnapshotStoreImpl(
            directories, prefs.scheduleChecks, gate, time, tokens, testAppDispatchers(dispatcher),
        )
        val days = object : ScheduleDays {
            override fun observe(userIsu: Int?, from: LocalDate, to: LocalDate): Flow<List<LessonDay>> = flow {
                val captured = cached
                beforeEmit()
                emit(listOf(captured))
            }

            override suspend fun refresh(userIsu: Int?, from: LocalDate, to: LocalDate): AppResult<Unit> {
                refreshDays()
                return AppResult.Success(Unit)
            }
        }
        graph = koinApplication {
            modules(module {
                single { ScheduleWidgetDataProvider(days, prefs.scheduleChecks, prefs.widgetSettings, gate, time, selector, tokens) }
                single<ScheduleWidgetSnapshotStore> {
                    object : ScheduleWidgetSnapshotStore by store {
                        override suspend fun writeIfCurrent(snapshot: ScheduleWidgetSnapshot, generation: Long): Boolean =
                            store.writeIfCurrent(snapshot, generation).also { if (it) afterWrite() }
                    }
                }
                single<AcademicTimeProvider> { time }
                single<AppDiagnostics> { RecordingDiagnostics() }
                single<WidgetThemeSource> { WidgetThemeSource { beforeTheme(); WidgetTheme() } }
                single<CardsWidgetPageStore> { unusedPort() }
            })
        }
        shadowOf(manager).addBoundWidget(id, AppWidgetProviderInfo().apply {
            provider = ComponentName(context, DayTimelineWidgetProvider::class.java)
            initialLayout = R.layout.widget_day
        })
    }

    @After
    fun close() = graph.close()

    private suspend fun update(refresh: Boolean) = ScheduleWidgetUpdate(graph.koin, context).run(refresh)

    private suspend fun assertLesson(type: Int = 1, expectedRoom: String = "1404") {
        assertEquals(type, store.read().day.lessons.single().typeId)
        val room = shadowOf(manager).getViewFor(id).findViewById<TextView>(R.id.lesson_room).text.toString()
        assertTrue("rendered room: $room", expectedRoom in room)
    }

    private fun boundary() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .single { it.getType() == AlarmManager.ELAPSED_REALTIME_WAKEUP }.triggerAtMs

    @Test
    fun lateTickCannotReplaceTheRefreshedSnapshot() = runTest(dispatcher) {
        val tick = PauseOnce()
        beforeEmit = tick::pause
        val old = launch { update(refresh = false) }
        tick.entered.await()
        update(refresh = true)
        assertLesson()
        tick.resume.complete(Unit)
        old.join()
        assertLesson()
    }

    @Test
    fun tickWaitingForThemeCannotRedrawOverARefresh() = runTest(dispatcher) {
        val tick = PauseOnce()
        beforeTheme = tick::pause
        val old = launch { update(refresh = false) }
        tick.entered.await()
        update(refresh = true)
        assertLesson()
        tick.resume.complete(Unit)
        old.join()
        assertLesson()
    }

    @Test
    fun lateFailureCannotReplaceTheNewBoundaryAlarm() = runTest(dispatcher) {
        update(refresh = false)
        val slow = PauseOnce()
        beforeTheme = slow::pause
        refreshDays = { error("synthetic failure") }
        val failed = launch { update(refresh = true) }
        slow.entered.await()
        refreshDays = { cached = lecture }
        update(refresh = true)
        val scheduled = boundary()
        slow.resume.complete(Unit)
        failed.join()
        assertEquals(scheduled, boundary())
        assertLesson()
    }

    @Test
    fun aTickDuringTheFetchDoesNotBlockOrInvalidateIt() = runTest(dispatcher) {
        val fetch = PauseOnce()
        refreshDays = {
            fetch.pause()
            cached = lecture
        }
        val worker = launch { update(refresh = true) }
        fetch.entered.await()
        update(refresh = false)
        assertLesson(3, "1506")
        fetch.resume.complete(Unit)
        worker.join()
        assertLesson()
        assertTrue(boundary() > 0)
    }

    @Test
    fun aRefreshThatOverlapsAnotherPublishesTheLatestCacheAndBoundary() = runTest(dispatcher) {
        val worker = PauseOnce()
        beforeTheme = worker::pause
        var fetches = 0
        refreshDays = { if (++fetches == 2) cached = lecture }
        val old = launch { update(refresh = true) }
        worker.entered.await()
        update(refresh = true)
        val scheduled = boundary()
        worker.resume.complete(Unit)
        old.join()
        assertEquals(2, fetches)
        assertEquals(scheduled, boundary())
        assertLesson()
    }

    @Test
    fun aSlowFetchStillPublishesIfAnotherWorkerReturnedEarlier() = runTest(dispatcher) {
        val fetch = PauseOnce()
        var fetches = 0
        refreshDays = {
            if (++fetches == 1) {
                fetch.pause()
                cached = lecture
            }
        }
        val slow = launch { update(refresh = true) }
        fetch.entered.await()
        update(refresh = true)
        val earlier = boundary()
        assertLesson(3, "1506")
        fetch.resume.complete(Unit)
        slow.join()
        assertLesson()
        assertTrue(boundary() > earlier)
        assertEquals(2, fetches)
    }

    @Test
    fun aTickThatStartsDuringARefreshCannotWinByFinishingLast() = runTest(dispatcher) {
        val fetch = PauseOnce()
        val tick = PauseOnce()
        refreshDays = {
            fetch.pause()
            cached = lecture
        }
        val worker = launch { update(refresh = true) }
        fetch.entered.await()
        beforeEmit = tick::pause
        val late = launch { update(refresh = false) }
        tick.entered.await()
        fetch.resume.complete(Unit)
        worker.join()
        tick.resume.complete(Unit)
        late.join()
        assertLesson()
    }

    @Test
    fun failureWithoutAnotherRefreshKeepsTheSnapshotAndSchedulesAFetch() = runTest(dispatcher) {
        update(refresh = false)
        refreshDays = { error("synthetic failure") }
        update(refresh = true)
        assertLesson(3, "1506")
        assertTrue(boundary() > 0)
    }

    @Test
    fun cancellationBeforePublishingLeavesTheLastRenderedSnapshot() = runTest(dispatcher) {
        update(refresh = false)
        val worker = PauseOnce()
        beforeTheme = worker::pause
        val old = launch { update(refresh = true) }
        worker.entered.await()
        old.cancelAndJoin()
        assertLesson(3, "1506")
    }

    @Test
    fun cancellationAfterSnapshotWriteDoesNotLetAnOldTickRestoreThePractice() = runTest(dispatcher) {
        val tick = PauseOnce()
        val writing = PauseOnce()
        beforeEmit = tick::pause
        val previous = launch { update(refresh = false) }
        tick.entered.await()
        afterWrite = writing::pause
        val latest = launch { update(refresh = true) }
        writing.entered.await()
        latest.cancel()
        writing.resume.complete(Unit)
        latest.join()
        tick.resume.complete(Unit)
        previous.join()
        assertEquals(1, store.read().day.lessons.single().typeId)
    }

    @Test
    fun aNewSessionInvalidatesAnUpdateWaitingForTheme() = runTest(dispatcher) {
        val worker = PauseOnce()
        beforeTheme = worker::pause
        val old = launch { update(refresh = true) }
        worker.entered.await()
        store.clearSessionData()
        cached = practice
        update(refresh = false)
        worker.resume.complete(Unit)
        old.join()
        assertLesson(3, "1506")
    }

    private class PauseOnce {
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()

        suspend fun pause() {
            if (entered.complete(Unit)) resume.await()
        }
    }
}
