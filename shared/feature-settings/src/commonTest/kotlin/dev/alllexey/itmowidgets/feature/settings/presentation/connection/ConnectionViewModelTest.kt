package dev.alllexey.itmowidgets.feature.settings.presentation.connection

import dev.alllexey.itmowidgets.core.recordbook.SheetSyncSettings
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.services.CustomServicesRepository
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.feature.settings.domain.LocalSettings
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettings
import dev.alllexey.itmowidgets.feature.settings.domain.SharingSettingsState
import dev.alllexey.itmowidgets.feature.settings.domain.SharingVisibility
import dev.alllexey.itmowidgets.feature.settings.presentation.FakeSettingsRepository
import dev.alllexey.itmowidgets.feature.settings.presentation.FakeWidgetRefreshRequester
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** «Сервер ITMO.Widgets»: the consent-gated switch and the audiences with their minimum loading time. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionViewModelTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private class Fixture(connected: Boolean, sharing: SharingSettingsState, sync: SheetSyncSettings? = null) {
        val services = FakeCustomServicesRepository(enabled = connected)
        val settings = FakeSettingsRepository(LocalSettings(customServicesEnabled = connected), sharing, true, MutableStateFlow(true))
        val refresher = FakeWidgetRefreshRequester()
        val viewModel = ConnectionViewModel(services, settings, refresher, sync)
    }

    private class Sync : SheetSyncSettings {
        private class Choice(override val enabled: Boolean) : SheetSyncSettings.Choice

        private var choice = Choice(false)
        var reads = 0
        val writes = mutableListOf<Boolean>()
        var pause: CompletableDeferred<Unit>? = null
        var lostAnswer = false

        override suspend fun read(): AppResult<SheetSyncSettings.Choice> {
            reads++
            return AppResult.Success(choice)
        }

        override suspend fun change(previous: SheetSyncSettings.Choice, enabled: Boolean): AppResult<SheetSyncSettings.Choice> {
            check(previous === choice)
            writes += enabled
            pause?.await()
            choice = Choice(enabled)
            return if (lostAnswer) AppResult.Failure(AppError.Network) else AppResult.Success(choice)
        }
    }

    private fun fixture(connected: Boolean = true, sharing: SharingSettingsState = Audiences) = Fixture(connected, sharing)

    @Test
    fun notConnectedShowsOnlyYouAndForgetsTheAudiences() = runTest(main.dispatcher) {
        val fixture = fixture(connected = false)
        advanceUntilIdle()

        val state = fixture.viewModel.uiState.value
        assertTrue(state.loaded)
        assertEquals(false, state.connected)
        assertEquals(ConnectionPrivacy.OnlyYou, state.privacy)
        assertEquals(0, fixture.settings.refreshSharingCount)
        assertEquals(1, fixture.settings.disableSharingCount)
    }

    @Test
    fun connectingLoadsTheAudiencesForAtLeast300Ms() = runTest(main.dispatcher) {
        val fixture = fixture()
        runCurrent()
        assertEquals(1, fixture.settings.refreshSharingCount)
        assertEquals(ConnectionPrivacy.Loading, fixture.viewModel.uiState.value.privacy)
        advanceTimeBy(299)
        runCurrent()
        assertEquals(ConnectionPrivacy.Loading, fixture.viewModel.uiState.value.privacy)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(
            ConnectionPrivacy.Audiences(SharingVisibility.FRIENDS, SharingVisibility.NOBODY, SharingVisibility.ALL),
            fixture.viewModel.uiState.value.privacy,
        )
    }

    @Test
    fun theSwitchTurnsOnAndOffAndRedrawsTheWidgets() = runTest(main.dispatcher) {
        val fixture = fixture(connected = false)
        advanceUntilIdle()

        fixture.viewModel.setConnected(true)
        advanceUntilIdle()
        assertEquals(true, fixture.viewModel.uiState.value.connected)
        fixture.viewModel.setConnected(false)
        advanceUntilIdle()

        assertEquals(listOf(true, false), fixture.services.requests)
        assertEquals(2, fixture.refresher.refreshCount)
        assertEquals(ConnectionPrivacy.OnlyYou, fixture.viewModel.uiState.value.privacy)
    }

    @Test
    fun aFailedSwitchSaysSoAndChangesNothing() = runTest(main.dispatcher) {
        val fixture = fixture(connected = false)
        fixture.services.failing = true
        advanceUntilIdle()

        fixture.viewModel.setConnected(true)
        advanceUntilIdle()

        assertTrue(fixture.viewModel.events.first() is ConnectionEvent.ShowError)
        assertEquals(false, fixture.viewModel.uiState.value.connected)
        assertEquals(0, fixture.refresher.refreshCount)
    }

    @Test
    fun anAudienceIsSavedOnceAndAFailureSaysSo() = runTest(main.dispatcher) {
        val fixture = fixture()
        advanceUntilIdle()

        fixture.viewModel.setAudience(PrivacyTopic.SCHEDULE, SharingVisibility.FRIENDS)
        fixture.viewModel.setAudience(PrivacyTopic.SPORT, SharingVisibility.ALL)
        advanceUntilIdle()
        assertEquals(emptyList(), fixture.settings.scheduleSharingRequests, "the same audience is no change")
        assertEquals(listOf(SharingVisibility.ALL), fixture.settings.sportSharingRequests)

        fixture.settings.sportSharingResult = AppResult.Failure(AppError.Network)
        fixture.viewModel.setAudience(PrivacyTopic.FRIENDS, SharingVisibility.NOBODY)
        advanceUntilIdle()
        assertEquals(listOf(SharingVisibility.NOBODY), fixture.settings.friendsSharingRequests)
        assertEquals(ConnectionEvent.ShowError(AppError.Network), fixture.viewModel.events.first())
    }

    @Test
    fun theBirthdayAudienceStartsUnchosenAndIsNeverForEveryone() = runTest(main.dispatcher) {
        val fixture = fixture()
        advanceUntilIdle()
        assertNull((fixture.viewModel.uiState.value.privacy as ConnectionPrivacy.Audiences).birthday)
        assertEquals(listOf(SharingVisibility.FRIENDS, SharingVisibility.NOBODY), PrivacyTopic.BIRTHDAY.options)
        assertEquals(SharingVisibility.entries, PrivacyTopic.FRIENDS.options)

        fixture.viewModel.setAudience(PrivacyTopic.BIRTHDAY, SharingVisibility.ALL)
        advanceUntilIdle()
        assertEquals(emptyList(), fixture.settings.birthdaySharingRequests, "a birthday has no ALL")

        // `Никто` on an unchosen audience is an answer, not a repeat of what the row shows.
        fixture.viewModel.setAudience(PrivacyTopic.BIRTHDAY, SharingVisibility.NOBODY)
        advanceUntilIdle()
        assertEquals(listOf(SharingVisibility.NOBODY), fixture.settings.birthdaySharingRequests)
        assertEquals(SharingVisibility.NOBODY, (fixture.viewModel.uiState.value.privacy as ConnectionPrivacy.Audiences).birthday)

        fixture.viewModel.setAudience(PrivacyTopic.BIRTHDAY, SharingVisibility.NOBODY)
        fixture.viewModel.setAudience(PrivacyTopic.BIRTHDAY, SharingVisibility.FRIENDS)
        advanceUntilIdle()
        assertEquals(listOf(SharingVisibility.NOBODY, SharingVisibility.FRIENDS), fixture.settings.birthdaySharingRequests)
    }

    @Test
    fun aFailedLoadCanBeRetried() = runTest(main.dispatcher) {
        val fixture = fixture(sharing = SharingSettingsState.Error)
        advanceUntilIdle()
        assertEquals(ConnectionPrivacy.Failed, fixture.viewModel.uiState.value.privacy)

        fixture.viewModel.retryPrivacy()
        runCurrent()
        assertEquals(ConnectionPrivacy.Loading, fixture.viewModel.uiState.value.privacy)
        fixture.settings.sharing.value = Audiences
        advanceUntilIdle()
        assertTrue(fixture.viewModel.uiState.value.privacy is ConnectionPrivacy.Audiences)
        assertEquals(2, fixture.settings.refreshSharingCount)
    }

    @Test
    fun syncIsNotOfferedWithoutTheProviderOrInDemoAndWaitsForTheConnection() = runTest(main.dispatcher) {
        val sync = Sync()
        val missing = fixture()
        val f = Fixture(false, Audiences, sync)
        val demo = object : CustomServicesRepository by FakeCustomServicesRepository(enabled = true) {
            override suspend fun isChangeable() = false
        }
        val demoModel = ConnectionViewModel(demo, f.settings, f.refresher, sync)
        advanceUntilIdle()
        assertNull(missing.viewModel.uiState.value.sheetSync)
        assertNull(f.viewModel.uiState.value.sheetSync)
        assertNull(demoModel.uiState.value.sheetSync)
        assertEquals(0, sync.reads)
        f.viewModel.setConnected(true)
        advanceUntilIdle()
        assertEquals(ConnectionSheetSync.Ready(false), f.viewModel.uiState.value.sheetSync)
        assertEquals(1, sync.reads)
        assertTrue(sync.writes.isEmpty())
    }

    @Test
    fun bothDirectionsAskFirstAndWaitForTheConfirmedValue() = runTest(main.dispatcher) {
        val sync = Sync()
        val vm = Fixture(true, Audiences, sync).viewModel
        advanceUntilIdle()
        for (next in listOf(true, false)) {
            val before = sync.writes.size
            vm.requestSheetSync(next)
            advanceUntilIdle()
            assertEquals(ConnectionSheetSync.Ready(!next, confirming = true), vm.uiState.value.sheetSync)
            vm.dismissSheetSync()
            vm.confirmSheetSync()
            advanceUntilIdle()
            assertEquals(before, sync.writes.size)
            assertEquals(ConnectionSheetSync.Ready(!next), vm.uiState.value.sheetSync)

            sync.pause = CompletableDeferred()
            vm.requestSheetSync(next)
            vm.confirmSheetSync()
            vm.confirmSheetSync()
            runCurrent()
            assertEquals(ConnectionSheetSync.Ready(!next, saving = true), vm.uiState.value.sheetSync)
            sync.pause?.complete(Unit)
            advanceUntilIdle()
            assertEquals(ConnectionSheetSync.Ready(next), vm.uiState.value.sheetSync)
        }
        assertEquals(listOf(true, false), sync.writes)
    }

    @Test
    fun retryAfterLosingTheWriteResponseOnlyReadsTheAuthoritativeSetting() = runTest(main.dispatcher) {
        val sync = Sync().apply { lostAnswer = true }
        val vm = Fixture(true, Audiences, sync).viewModel
        advanceUntilIdle()
        vm.requestSheetSync(true)
        vm.confirmSheetSync()
        advanceUntilIdle()
        assertEquals(ConnectionSheetSync.Failed, vm.uiState.value.sheetSync)
        assertEquals(ConnectionEvent.ShowError(AppError.Network), vm.events.first())
        vm.retrySheetSync()
        vm.retrySheetSync()
        advanceUntilIdle()
        assertEquals(ConnectionSheetSync.Ready(true), vm.uiState.value.sheetSync)
        assertEquals(listOf(true), sync.writes)
        assertEquals(2, sync.reads)
    }

    @Test
    fun leavingTheServerDiscardsAPendingConfirmation() = runTest(main.dispatcher) {
        val sync = Sync()
        val vm = Fixture(true, Audiences, sync).viewModel
        advanceUntilIdle()
        vm.requestSheetSync(true)
        vm.setConnected(false)
        advanceUntilIdle()
        vm.confirmSheetSync()
        vm.retrySheetSync()
        advanceUntilIdle()
        assertNull(vm.uiState.value.sheetSync)
        assertTrue(sync.writes.isEmpty())
        assertEquals(1, sync.reads)
    }

    @Test
    fun deletingTheAccountOpensItsScreenEvenWhileNotConnected() = runTest(main.dispatcher) {
        val fixture = fixture(connected = false)
        advanceUntilIdle()

        fixture.viewModel.deleteAccount()

        assertEquals(ConnectionEvent.OpenAccountDeletion, fixture.viewModel.events.first())
    }

    private companion object {
        val Audiences = SharingSettingsState.Content(
            SharingSettings(SharingVisibility.FRIENDS, SharingVisibility.NOBODY, SharingVisibility.ALL),
        )
    }
}
