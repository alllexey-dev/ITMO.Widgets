package dev.alllexey.itmowidgets.feature.web.presentation

import dev.alllexey.itmowidgets.core.demo.DemoPeople
import dev.alllexey.itmowidgets.core.model.StudyGroup
import dev.alllexey.itmowidgets.core.model.UserGroup
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.ItmoIdCookies
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.testing.FakeDemoMode
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSite
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class ItmoServicesViewModelTest {

    private val main = TestMainDispatcher()
    private val cookies = FakeCookies()
    private val sessions = FakeSessionRepository(SessionState.SignedIn(tokenUser()))
    private val social = FakeSocialRepository()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun asksToSignInOnlyWhileThePhoneHasNoItmoIdSession() = runTest(main.dispatcher) {
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.signInNeeded)
        assertEquals(listOf("https://id.itmo.ru/auth/realms/itmo/"), cookies.asked)

        cookies.header = "KEYCLOAK_LOCALE=ru; KEYCLOAK_IDENTITY=value; KEYCLOAK_SESSION=itmo/1/2"
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.signInNeeded)
    }

    @Test
    fun otherCookiesAndAnEmptyOneAreNoSession() {
        for (header in listOf(null, "", "KEYCLOAK_SESSION=1", "KEYCLOAK_IDENTITY=", "XKEYCLOAK_IDENTITY=1", "KEYCLOAK_IDENTITY_LEGACY=1")) {
            assertFalse(ItmoServicesViewModel.hasSession(header), header)
        }
        assertTrue(ItmoServicesViewModel.hasSession("a=1;KEYCLOAK_IDENTITY=x"))
    }

    @Test
    fun aFailedReadAsksToSignIn() = runTest(main.dispatcher) {
        cookies.failure = IllegalStateException("store")
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.signInNeeded)
    }

    @Test
    fun theDemoIsNeverAskedAndReadsNoCookies() = runTest(main.dispatcher) {
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(active = true), sessions, social)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.signInNeeded)
        assertEquals(emptyList(), cookies.asked)
    }

    @Test
    fun theVtEntriesFollowTheGroupsOfTheIdTokenWithoutBackend() = runTest(main.dispatcher) {
        cookies.header = "KEYCLOAK_IDENTITY=value"
        // The faculty's name is not what decides, and a group without one counts too.
        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("M3105", 1, "ФПИиКТ"), StudyGroup(" p3219")))
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        val common = listOf(ItmoSite.BARS, ItmoSite.HELPDESK, ItmoSite.PHYSICS)
        assertEquals(ItmoServicesUiState(vtStudent = true), viewModel.uiState.value)
        assertEquals(common + listOf(ItmoSite.SE, ItmoSite.SE_LMS), viewModel.uiState.value.more)

        // Another account signs in on the same screen.
        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("M3205", 2, "ФПИиКТ")))
        advanceUntilIdle()
        assertEquals(ItmoServicesUiState(), viewModel.uiState.value)
        assertEquals(common, viewModel.uiState.value.more)

        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("P3219", 2, "ФПИиКТ")))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.vtStudent)

        sessions.mutableState.value = SessionState.SignedOut
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.vtStudent)
        assertEquals(null, social.currentUser.value, "Backend knew nothing all along")
        assertEquals(0, social.refreshes, "the hub asks Backend for nothing")
    }

    @Test
    fun theGroupsOfTheIdTokenDecideBeforeThoseOfTheProfile() = runTest(main.dispatcher) {
        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("M3205", 2, "ФИТиП")))
        social.currentUser.value = user(UserGroup("P3119", 1, "ФПИиКТ"))
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.vtStudent)

        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("P3219", 2, "ФПИиКТ")))
        social.currentUser.value = user(UserGroup("M3105", 1, "ФИТиП"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.vtStudent)
    }

    @Test
    fun aTokenWithoutGroupsLeavesTheVtEntriesToTheProfileAlreadyLoaded() = runTest(main.dispatcher) {
        cookies.header = "KEYCLOAK_IDENTITY=value"
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        val common = listOf(ItmoSite.BARS, ItmoSite.HELPDESK, ItmoSite.PHYSICS)
        assertEquals(ItmoServicesUiState(), viewModel.uiState.value)
        assertEquals(common, viewModel.uiState.value.more)

        // The profile arrives while the screen is open; the faculty's name is not what decides.
        social.currentUser.value = user(UserGroup("M3105", 1, "ФПИиКТ"), UserGroup(" p3219", 2, "ФИТиП"))
        advanceUntilIdle()
        assertEquals(ItmoServicesUiState(vtStudent = true), viewModel.uiState.value)
        assertEquals(common + listOf(ItmoSite.SE, ItmoSite.SE_LMS), viewModel.uiState.value.more)

        social.currentUser.value = user(UserGroup("M3205", 2, "ФПИиКТ"))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.vtStudent)

        social.currentUser.value = user(UserGroup("P3219", 2, "ФПИиКТ"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.vtStudent)

        // A refresh that failed to load the profile, an opt-out or a sign-out leave no profile.
        social.currentUser.value = null
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.vtStudent)
        assertEquals(0, social.refreshes, "the hub asks Backend for nothing")
    }

    @Test
    fun aRefreshOfTheSessionKeepsTheVtEntries() = runTest(main.dispatcher) {
        sessions.mutableState.value = SessionState.SignedIn(tokenUser(StudyGroup("P3219", 2, "ФПИиКТ")))
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(), sessions, social)
        advanceUntilIdle()
        assertEquals(ItmoServicesUiState(signInNeeded = true, vtStudent = true), viewModel.uiState.value)

        cookies.header = "KEYCLOAK_IDENTITY=value"
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(ItmoServicesUiState(vtStudent = true), viewModel.uiState.value)
    }

    @Test
    fun theDemoUserIsNoVtStudent() = runTest(main.dispatcher) {
        sessions.mutableState.value = SessionState.SignedIn(DemoPeople.ME, demo = true)
        social.currentUser.value = DemoPeople.ME_PERSON.summary()
        val viewModel = ItmoServicesViewModel(cookies, FakeDemoMode(active = true), sessions, social)
        advanceUntilIdle()
        assertEquals(listOf(StudyGroup(DemoPeople.ME_GROUP, DemoPeople.ME_COURSE, "ФИКТ")), DemoPeople.ME.groups)
        assertEquals(ItmoServicesUiState(), viewModel.uiState.value)
    }

    private fun tokenUser(vararg groups: StudyGroup) =
        CurrentUser(isu = 100001, name = "Иванов Иван", pictureUrl = null, groups = groups.toList())

    private fun user(vararg groups: UserGroup) = UserSummary(
        isu = 100001,
        name = "Иванов Иван",
        pictureUrl = null,
        groups = groups.toList(),
        sharing = UserSharing(sport = false, schedule = false),
    )

    private class FakeCookies : ItmoIdCookies {
        var header: String? = null
        var failure: Throwable? = null
        val asked = mutableListOf<String>()

        override suspend fun cookieHeader(url: String): String? {
            asked += url
            failure?.let { throw it }
            return header
        }

        override suspend fun store(url: String, setCookies: List<String>) = error("the hub stores no cookies")
    }
}
