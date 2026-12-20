package dev.alllexey.itmowidgets.feature.connections.presentation

import dev.alllexey.itmowidgets.core.connections.SignInLabel
import dev.alllexey.itmowidgets.core.connections.ThisPhone
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeBackendGate
import dev.alllexey.itmowidgets.core.testing.FixedAcademicTime
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.connections.data.DevicesOverviewImpl
import dev.alllexey.itmowidgets.feature.connections.domain.Devices
import dev.alllexey.itmowidgets.feature.connections.domain.ItmoLogins
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class DevicesViewModelTest {

    private val main = TestMainDispatcher()
    private val revoked = Samples.agent(id = Samples.revokedId, sid = "sid-revoked", revokedAt = Instant.parse("2026-10-04T09:00:00Z"))
    private val backend = Devices(
        connections = listOf(Samples.agent(), Samples.web(), revoked),
        installs = listOf(
            Samples.install(Samples.phoneId, current = true, sid = "sid-phone"),
            Samples.install(Samples.tabletId, current = false, sid = "sid-gone"),
        ),
    )
    private val devices = FakeDevicesRepository().apply { next = backend }
    private val logins = FakeItmoLogins(
        AppResult.Success(
            ItmoLogins.Listed(
                sessions = listOf(
                    Samples.login("sid-phone", "Chrome Mobile WebView, Android"),
                    Samples.login("sid-agent", "Chrome 155, Linux"),
                    Samples.login("sid-revoked"),
                    Samples.login("sid-other-1"),
                    Samples.login("sid-other-2", "Safari, iOS"),
                ),
                ownSid = "sid-phone",
            ),
        ),
    )
    private val gate = FakeBackendGate(optedIn = true)
    private val label = object : SignInLabel {
        val value = MutableStateFlow(true)
        override fun observeBrowserLike(): Flow<Boolean> = value
        override suspend fun isBrowserLike() = value.value
        override suspend fun setBrowserLike(browserLike: Boolean) { value.value = browserLike }
    }
    private val phone = ThisPhone("Google Pixel 8", "2.4.0")

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun viewModel() = DevicesViewModel(devices, logins, gate, label, phone, FixedAcademicTime())

    @Test
    fun installsClientsAndOtherSessionsAreJoinedBySid() = runTest(main.dispatcher) {
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(UiText.Dynamic("Google Pixel 8"), state.thisPhone?.title)
        val tablet = state.installs.single()
        assertTrue(tablet.subtitle.toString().contains("devices_sign_in_ended"), "a sid ITMO.ID no longer lists")
        assertEquals(listOf(Samples.agentId.toString(), Samples.webId.toString()), state.clients.map { it.connectionId })
        val pill = assertNotNull(state.clients.first().pill, "the agent's sign-in ends in 4 days")
        assertFalse(pill.error)
        val others = assertIs<OtherLogins.Content>(state.others)
        assertEquals(listOf("session:sid-other-1", "session:sid-other-2"), others.rows.map { it.key })
    }

    @Test
    fun earlierSignInsOfAPhoneWithoutARegistrationAreHidden() = runTest(main.dispatcher) {
        val live = Samples.install(Uuid.random(), current = false, sid = "sid-other-1", name = null)
        val ended = Samples.install(Uuid.random(), current = false, sid = "sid-ended", name = null)
        val noSid = Samples.install(Uuid.random(), current = false, sid = null, name = null)
        devices.next = backend.copy(installs = backend.installs + listOf(live, ended, noSid))

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(listOf("install:${Samples.tabletId}", "install:${live.instanceId}"), state.installs.map { it.key })
    }

    @Test
    fun profileCountsExactlyTheDeviceAndClientRows() = runTest(main.dispatcher) {
        // Hidden rows of each kind: earlier sign-ins without a registration (ended session, no session) and a revoked
        // client waiting for its ITMO session to end ([backend]); a nameless install whose session is open is shown.
        val earlier = listOf(
            Samples.install(Uuid.random(), current = false, sid = "sid-ended", name = null),
            Samples.install(Uuid.random(), current = false, sid = null, name = null),
            Samples.install(Uuid.random(), current = false, sid = "sid-other-2", name = null),
        )
        devices.next = backend.copy(installs = backend.installs + earlier)
        val overview = DevicesOverviewImpl(devices, logins, FixedAcademicTime())

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(listOfNotNull(state.thisPhone).size + state.installs.size + state.clients.size, overview.observe().first().count)
        assertEquals(5, overview.observe().first().count, "this phone, the tablet, the open nameless install, the agent, the web")
    }

    @Test
    fun anEndedSessionIsReloadedOnceMoreAMomentLater() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()
        val before = devices.calls.count { it == "refresh" }

        model.askEndAllOthers()
        model.confirm()
        advanceUntilIdle()

        assertEquals(before + 2, devices.calls.count { it == "refresh" })
    }

    @Test
    fun aChangeMadeElsewhereShowsAtOnceAndSettles() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()
        val before = devices.calls.count { it == "refresh" }

        devices.state.value = backend.copy(connections = listOf(Samples.web()))
        advanceUntilIdle()

        assertEquals(before + 2, devices.calls.count { it == "refresh" })
        assertTrue(model.uiState.value.clients.isNotEmpty())
    }

    @Test
    fun aRevokedClientsOpenSessionIsEndedAndReported() = runTest(main.dispatcher) {
        viewModel()
        advanceUntilIdle()

        assertTrue(listOf("sid-revoked") in logins.ended)
        assertTrue("ended ${Samples.revokedId}" in devices.calls)
    }

    @Test
    fun aLaggingItmoListIsNotProofThatTheRevokedLoginEnded() = runTest(main.dispatcher) {
        logins.answer = AppResult.Success(ItmoLogins.Listed(emptyList(), "sid-phone"))
        logins.endFailure = AppError.Network
        val model = viewModel()
        advanceUntilIdle()
        assertFalse("ended ${Samples.revokedId}" in devices.calls)

        logins.endFailure = null
        model.refresh()
        advanceUntilIdle()
        assertTrue(listOf("sid-revoked") in logins.ended)
        assertTrue("ended ${Samples.revokedId}" in devices.calls)
    }

    @Test
    fun anInconsistentRevokedRowCannotEndADevicesOrLiveClientsLogin() = runTest(main.dispatcher) {
        val blocked = listOf("sid-phone", "sid-gone", "sid-agent").map { sid ->
            Samples.agent(id = Uuid.random(), revokedAt = revoked.revokedAt, sid = sid)
        }
        devices.next = backend.copy(connections = backend.liveConnections + blocked)
        viewModel()
        advanceUntilIdle()
        assertTrue(logins.ended.isEmpty())
        assertFalse(devices.calls.any { it.startsWith("ended ") })
    }

    @Test
    fun aPreviousDeviceListCannotTriggerLogoutAfterAFailedRefresh() = runTest(main.dispatcher) {
        devices.state.value = backend
        devices.failure = AppError.Network
        viewModel()
        advanceUntilIdle()
        assertTrue(logins.ended.isEmpty())
        assertFalse("ended ${Samples.revokedId}" in devices.calls)
    }

    @Test
    fun endingAllOtherSessionsAsksFirstAndEndsOnlyThem() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()
        logins.ended.clear()

        model.askEndAllOthers()
        assertNotNull(model.uiState.value.confirm)
        model.confirm()
        advanceUntilIdle()

        assertEquals(listOf("sid-other-1", "sid-other-2"), logins.ended.first())
        assertNull(model.uiState.value.confirm)
        assertNotNull(model.uiState.value.message)
    }

    @Test
    fun signingOutAnInstallEndsItsSessionThenItsPush() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()
        logins.ended.clear()

        model.open("install:${Samples.tabletId}")
        assertNotNull(model.uiState.value.sheet?.action)
        model.askSheetAction()
        model.confirm()
        advanceUntilIdle()

        assertEquals(listOf("sid-gone"), logins.ended.first())
        assertTrue("signOut ${Samples.tabletId}" in devices.calls)
        assertNull(model.uiState.value.sheet)
    }

    @Test
    fun thisPhonesSheetHasNoButton() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()

        model.open("install:${Samples.phoneId}")

        val sheet = assertNotNull(model.uiState.value.sheet)
        assertNull(sheet.action)
        assertNotNull(sheet.note)
    }

    @Test
    fun withoutTheServerOnlyTheItmoPartShows() = runTest(main.dispatcher) {
        gate.optedIn.value = false
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertFalse(state.backend)
        assertTrue(state.clients.isEmpty() && state.installs.isEmpty())
        assertEquals(UiText.Dynamic("Google Pixel 8"), state.thisPhone?.title)
        assertFalse("refresh" in devices.calls)
        assertIs<OtherLogins.Content>(state.others)
    }

    @Test
    fun withoutACookieTheSectionIsANote() = runTest(main.dispatcher) {
        logins.answer = AppResult.Success(ItmoLogins.NoCookie)

        assertEquals(OtherLogins.NoCookie, viewModel().also { advanceUntilIdle() }.uiState.value.others)
    }

    @Test
    fun theLabelSwitchWritesTheSetting() = runTest(main.dispatcher) {
        val model = viewModel()
        advanceUntilIdle()

        model.setBrowserLike(false)
        advanceUntilIdle()

        assertFalse(label.value.value)
        assertFalse(model.uiState.value.browserLike)
    }
}
