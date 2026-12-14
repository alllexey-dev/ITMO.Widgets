package dev.alllexey.itmowidgets.feature.qr.widget

import dev.alllexey.itmowidgets.core.coroutines.AppDispatchers
import dev.alllexey.itmowidgets.core.platform.PlacedWidgetKinds
import dev.alllexey.itmowidgets.core.storage.AppGroupDirectory
import dev.alllexey.itmowidgets.core.storage.AppGroupSnapshotWriter
import dev.alllexey.itmowidgets.core.storage.AppearancePreferences
import dev.alllexey.itmowidgets.core.storage.QrSettingsPreferences
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionTokenStore
import dev.alllexey.itmowidgets.core.testing.InMemoryPreferencesDataStore
import dev.alllexey.itmowidgets.core.testing.RecordingAppLog
import dev.alllexey.itmowidgets.core.work.CheckOutcome
import dev.alllexey.itmowidgets.feature.qr.data.local.QrCodeLocalDataSourceImpl
import dev.alllexey.itmowidgets.feature.qr.data.remote.QrCodeRemoteDataSource
import dev.alllexey.itmowidgets.feature.qr.data.repository.QrCodeRepositoryImpl
import dev.alllexey.itmowidgets.testkit.FakeClock
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/**
 * The background runner's QR step ([QrPassRefresh]) on the real repository, cache file and App Group writer, with
 * the remote, WidgetKit's placed widgets, the session, the demo switch and the wall clock stood in.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QrPassRefreshTest {

    private val device = TestDevice()
    private val log = RecordingAppLog()
    private val directory: AppGroupDirectory = device.appGroup(log)
    private val reloads = mutableListOf<String>()
    private val clock = FakeClock(SAVED_AT)
    private val demo = FakeDemoMode(active = false)
    private val tokens = FakeSessionTokenStore(signedIn = true)
    private val remote = FakeRemote()
    private var placed: List<String>? = listOf(QrPassSnapshotWriter.QR_WIDGET_KIND)
    private var widgetQueries = 0

    @AfterTest
    fun deleteDevice() = device.delete()

    @Test
    fun aPassOlderThanAnHourIsFetchedAndTheWidgetGetsItAtOnce() = runTest(UnconfinedTestDispatcher()) {
        val (repository, refresh) = graph()
        repository.refreshQrHex(force = true)
        clock.advanceBy(60.minutes)
        remote.hex = PASS_TWO

        assertEquals(CheckOutcome.DONE, refresh.run())

        assertEquals(2, remote.calls)
        val snapshot = assertNotNull(snapshotWriter().read(QrPassSnapshotWriter.FILE))
        assertEquals(SAVED_AT + 60.minutes, snapshot.savedAt)
        assertEquals(listOf(QrPassSnapshotWriter.QR_WIDGET_KIND), reloads)
    }

    @Test
    fun withoutAPassYetTheFirstOneIsFetched() = runTest(UnconfinedTestDispatcher()) {
        val (_, refresh) = graph()

        assertEquals(CheckOutcome.DONE, refresh.run())

        assertEquals(1, remote.calls)
        assertEquals(SAVED_AT, snapshotWriter().read(QrPassSnapshotWriter.FILE)?.savedAt)
    }

    @Test
    fun aPassYoungerThanAnHourOnTheInjectedClockMakesNoRequest() = runTest(UnconfinedTestDispatcher()) {
        val (repository, refresh) = graph()
        repository.refreshQrHex(force = true)
        clock.advanceBy(59.minutes)

        assertEquals(CheckOutcome.DONE, refresh.run())

        assertEquals(1, remote.calls)
        assertEquals(emptyList(), reloads)
    }

    @Test
    fun aFailedFetchKeepsTheLastPassAndAsksForARetry() = runTest(UnconfinedTestDispatcher()) {
        val (repository, refresh) = graph()
        assertEquals(CheckOutcome.DONE, refresh.run(), "the first pass")
        clock.advanceBy(2.hours)
        val before = assertNotNull(snapshotWriter().read(QrPassSnapshotWriter.FILE))
        reloads.clear()
        remote.failure = IllegalStateException("offline")

        assertEquals(CheckOutcome.RETRY, refresh.run())

        assertEquals(PASS_ONE, repository.lastQr()?.hex)
        assertEquals(before, snapshotWriter().read(QrPassSnapshotWriter.FILE))
        assertEquals(emptyList(), reloads)
    }

    @Test
    fun theDemoIsSkippedWithoutAskingWidgetKitOrMyItmo() = runTest(UnconfinedTestDispatcher()) {
        demo.active.value = true
        val (_, refresh) = graph()

        assertEquals(CheckOutcome.SKIPPED, refresh.run())

        assertEquals(0, widgetQueries)
        assertEquals(0, remote.calls)
        assertNull(snapshotWriter().read(QrPassSnapshotWriter.FILE))
    }

    @Test
    fun withoutASessionTheStepIsSkipped() = runTest(UnconfinedTestDispatcher()) {
        tokens.signedIn = false
        val (_, refresh) = graph()

        assertEquals(CheckOutcome.SKIPPED, refresh.run())

        assertEquals(0, widgetQueries)
        assertEquals(0, remote.calls)
    }

    @Test
    fun withoutAPlacedQrWidgetTheStepIsSkipped() = runTest(UnconfinedTestDispatcher()) {
        placed = listOf("dev.alllexey.itmowidgets.widget.sport", "dev.alllexey.itmowidgets.widget.cards")
        val (_, refresh) = graph()

        assertEquals(CheckOutcome.SKIPPED, refresh.run())

        assertEquals(1, widgetQueries)
        assertEquals(0, remote.calls)
    }

    @Test
    fun aListWidgetKitCouldNotGiveStillRefreshes() = runTest(UnconfinedTestDispatcher()) {
        placed = null
        val (_, refresh) = graph()

        assertEquals(CheckOutcome.DONE, refresh.run())

        assertEquals(1, remote.calls)
    }

    private fun TestScope.graph(): Pair<QrCodeRepositoryImpl, QrPassRefresh> {
        val dispatchers = UnconfinedTestDispatcher(testScheduler).let { AppDispatchers(io = it, default = it, main = it) }
        val repository = QrCodeRepositoryImpl(QrCodeLocalDataSourceImpl(device.directories, clock), remote, dispatchers)
        val writer = QrPassSnapshotWriter(
            repository,
            QrSettingsPreferences(InMemoryPreferencesDataStore()),
            AppearancePreferences(InMemoryPreferencesDataStore()),
            snapshotWriter(),
            demo,
            clock,
            log,
        )
        val widgets = PlacedWidgetKinds { completion ->
            widgetQueries++
            completion(placed)
        }
        return repository to QrPassRefresh(repository, writer, tokens, demo, widgets, clock)
    }

    private fun snapshotWriter() = AppGroupSnapshotWriter(directory, reloader = { kind -> reloads += kind })

    private class FakeRemote : QrCodeRemoteDataSource {
        var hex: String = PASS_ONE
        var failure: Exception? = null
        var calls = 0

        override suspend fun getQrHex(): String {
            calls++
            failure?.let { throw it }
            return hex
        }
    }

    private companion object {
        const val PASS_ONE = "0123456789ABCDEF"
        const val PASS_TWO = "FEDCBA9876543210"

        val SAVED_AT = Instant.parse("2026-09-01T08:00:00Z")
    }
}
