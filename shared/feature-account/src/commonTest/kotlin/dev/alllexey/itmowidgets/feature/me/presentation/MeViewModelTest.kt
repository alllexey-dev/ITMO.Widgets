package dev.alllexey.itmowidgets.feature.me.presentation

import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.model.StudyGroup
import dev.alllexey.itmowidgets.core.model.UserGroup
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.model.UserSharing
import dev.alllexey.itmowidgets.core.model.UserSummary
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.profile.ProfileEntry
import dev.alllexey.itmowidgets.core.profile.ProfileEntrySource
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.social.FriendRequests
import dev.alllexey.itmowidgets.core.social.PersonContactKind
import dev.alllexey.itmowidgets.core.testing.FakeCustomServicesRepository
import dev.alllexey.itmowidgets.core.testing.FakeDevicesOverview
import dev.alllexey.itmowidgets.core.testing.FakePersonContactsRepository
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class MeViewModelTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun rendersUserFromTheSharedSession() = runTest(main.dispatcher) {
        val user = CurrentUser(123456, "Иванов Иван", null)
        val repository = FakeSessionRepository(SessionState.SignedIn(user))

        val viewModel = MeViewModel(repository, FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview())
        advanceUntilIdle()

        val header = viewModel.uiState.value.header
        assertEquals(UiText.Dynamic("Иванов Иван"), header.name)
        assertEquals("ИИ", header.initials)
        assertEquals(123456, header.isu)
        assertEquals(true, header.shareable)
    }

    @Test
    fun theHeaderFallsBackToBackendAndTakesTheGroupFromIt() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { currentUser.value = friendProfile(9).user }
        val viewModel = MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(true), FakeDevicesOverview())
        advanceUntilIdle()

        val header = viewModel.uiState.value.header
        assertEquals(UiText.Dynamic("Пользователь 9"), header.name)
        assertEquals(UiText.Res(AccountStrings.me_group_format, listOf("M3100", 1, "ФИТиП")), header.group)
        assertEquals(9, header.isu)
    }

    @Test
    fun theGroupComesFromTheIdTokenWithoutBackend() = runTest(main.dispatcher) {
        val user = CurrentUser(123456, "Иванов Иван", null, groups = listOf(StudyGroup("P3219", 2, "ФПИиКТ")))
        val social = FakeSocialRepository()
        val viewModel = MeViewModel(
            FakeSessionRepository(SessionState.SignedIn(user)),
            social,
            FakeCustomServicesRepository(false),
            FakeDevicesOverview(),
        )
        advanceUntilIdle()

        assertEquals(UiText.Res(AccountStrings.me_group_format, listOf("P3219", 2, "ФПИиКТ")), viewModel.uiState.value.header.group)
        assertNull(social.currentUser.value)
    }

    @Test
    fun theGroupOfTheIdTokenComesBeforeBackendsAndTheHighestCourseIsShown() = runTest(main.dispatcher) {
        val groups = listOf(
            StudyGroup("P3119", 1, "ФПИиКТ"),
            StudyGroup("P3200"),
            StudyGroup("P3219", 2, "ФПИиКТ"),
            StudyGroup("P3210", 2, "ФПИиКТ"),
        )
        val session = FakeSessionRepository(SessionState.SignedIn(CurrentUser(123456, "Иванов Иван", null, groups = groups)))
        val social = FakeSocialRepository().apply { currentUser.value = friendProfile(9).user }
        val viewModel = MeViewModel(session, social, FakeCustomServicesRepository(true), FakeDevicesOverview())
        advanceUntilIdle()

        // UserSummary.primaryGroup's choice: the highest course, then the name.
        assertEquals(UiText.Res(AccountStrings.me_group_format, listOf("P3210", 2, "ФПИиКТ")), viewModel.uiState.value.header.group)

        // The token names no group (an employee, an old token): Backend's primary group is the line.
        session.mutableState.value = SessionState.SignedIn(CurrentUser(123456, "Иванов Иван", null))
        advanceUntilIdle()
        assertEquals(UiText.Res(AccountStrings.me_group_format, listOf("M3100", 1, "ФИТиП")), viewModel.uiState.value.header.group)

        social.currentUser.value = null
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.header.group)
    }

    @Test
    fun aTokenGroupWithoutTheCourseOrTheFacultyShowsOnlyItsName() = runTest(main.dispatcher) {
        for (group in listOf(StudyGroup("P3219"), StudyGroup("P3219", course = 2), StudyGroup("P3219", facultyShortName = "ФПИиКТ"))) {
            val user = CurrentUser(123456, "Иванов Иван", null, groups = listOf(group))
            val viewModel = MeViewModel(
                FakeSessionRepository(SessionState.SignedIn(user)),
                FakeSocialRepository(),
                FakeCustomServicesRepository(true),
                FakeDevicesOverview(),
            )
            advanceUntilIdle()

            assertEquals(UiText.Dynamic("P3219"), viewModel.uiState.value.header.group, group.toString())
        }
    }

    @Test
    fun theFriendsRowEndsWithTheCountOrTheFailureAndOffersTheConnectionWithoutTheServer() {
        fun state(friends: MeFriendsSummary) = MeUiState(friends = friends)
        assertEquals(UiText.Dynamic("3"), state(MeFriendsSummary.Content(3, 1)).friendsStatus)
        assertEquals(1, state(MeFriendsSummary.Content(3, 1)).incomingRequests)
        assertEquals(null, state(MeFriendsSummary.Content(0, 0)).friendsStatus)
        assertEquals(null, state(MeFriendsSummary.Loading).friendsStatus)
        assertEquals(UiText.Res(AccountStrings.me_friends_error), state(MeFriendsSummary.Error).friendsStatus)
        assertEquals(false, state(MeFriendsSummary.Error).friendsNeedServer)

        assertEquals(null, state(MeFriendsSummary.Disabled).friendsStatus)
        assertEquals(true, state(MeFriendsSummary.Disabled).friendsNeedServer)
    }

    @Test
    fun theHeaderOpensTheOwnPersonCardOnlyWithARealIsu() {
        assertEquals(AppRoutes.UserProfile(284731), MeHeader(isu = 284731).card)
        assertEquals(null, MeHeader(isu = null).card)
        assertEquals(null, MeHeader(isu = 0).card)
    }

    @Test
    fun theContactsRowMarksEachKindOnceAndOffersToAddOnlyWhenTheDirectoryListsNone() {
        val listed = MeContacts(
            listOf(PersonContactKind.TELEGRAM, PersonContactKind.EMAIL, PersonContactKind.PHONE, PersonContactKind.VK, PersonContactKind.OTHER),
        )
        assertEquals(
            listOf(AppIcon.BRAND_TELEGRAM, AppIcon.MAIL, AppIcon.CALL, AppIcon.BRAND_VK, AppIcon.LINK),
            listed.icons,
        )
        assertEquals(UiText.Res(AccountStrings.me_contacts_edit), listed.action)
        assertEquals(listOf(AppIcon.LINK), MeContacts(listOf(PersonContactKind.OTHER, PersonContactKind.OTHER)).icons)

        assertEquals(emptyList(), MeContacts(emptyList()).icons)
        assertEquals(UiText.Res(AccountStrings.me_contacts_add), MeContacts(emptyList()).action)

        // Before the directory answered, and after a failed read: no marks, and nothing claims there are no contacts.
        assertEquals(emptyList(), MeContacts().icons)
        assertEquals(UiText.Res(AccountStrings.me_contacts_edit), MeContacts().action)
        assertEquals(AppRoutes.MyContacts, MeContacts().route)
    }

    @Test
    fun ownContactsAreReadFromTheDirectoryOnceTheIsuIsKnown() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply {
            kinds = mapOf(123456 to listOf(PersonContactKind.TELEGRAM, PersonContactKind.EMAIL))
        }
        val viewModel = viewModel(contacts = contacts)
        advanceUntilIdle()

        assertEquals(listOf(123456), contacts.calls)
        assertEquals(MeContacts(listOf(PersonContactKind.TELEGRAM, PersonContactKind.EMAIL)), viewModel.uiState.value.contacts)
    }

    @Test
    fun theIsuOfBackendServesTheContactsWhenTheSessionHasNone() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply { kinds = mapOf(9 to emptyList()) }
        val social = FakeSocialRepository().apply { currentUser.value = friendProfile(9).user }
        val viewModel = MeViewModel(
            FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(true), FakeDevicesOverview(),
            personContacts = contacts,
        )
        advanceUntilIdle()

        assertEquals(listOf(9), contacts.calls)
        assertEquals(MeContacts(emptyList()), viewModel.uiState.value.contacts)
    }

    @Test
    fun aPendingReadShowsWhatTheSessionKnowsAndNeverHoldsTheRestOfTheTab() = runTest(main.dispatcher) {
        val answer = CompletableDeferred<List<PersonContactKind>?>()
        val contacts = FakePersonContactsRepository().apply {
            cached = mapOf(123456 to listOf(PersonContactKind.VK))
            read = { answer.await() }
        }
        val social = FakeSocialRepository().apply { friends.value = LoadState.Content(listOf(friendProfile(1))) }
        val viewModel = viewModel(social = social, contacts = contacts)
        advanceUntilIdle()

        assertEquals(MeContacts(listOf(PersonContactKind.VK)), viewModel.uiState.value.contacts)
        assertEquals(MeFriendsSummary.Content(friends = 1, incomingRequests = 0), viewModel.uiState.value.friends)
        assertEquals(false, viewModel.isRefreshing)

        answer.complete(listOf(PersonContactKind.VK, PersonContactKind.PHONE))
        advanceUntilIdle()
        assertEquals(MeContacts(listOf(PersonContactKind.VK, PersonContactKind.PHONE)), viewModel.uiState.value.contacts)
    }

    @Test
    fun aFailedReadLeavesTheRowWithoutMarksAndALaterFailureKeepsTheKnownOnes() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply { read = { null } }
        val viewModel = viewModel(contacts = contacts)
        advanceUntilIdle()
        assertEquals(MeContacts(), viewModel.uiState.value.contacts)

        contacts.read = { listOf(PersonContactKind.EMAIL) }
        viewModel.refresh(RefreshMode.Pull)
        advanceUntilIdle()
        assertEquals(MeContacts(listOf(PersonContactKind.EMAIL)), viewModel.uiState.value.contacts)

        contacts.read = { null }
        viewModel.refresh(RefreshMode.Pull)
        advanceUntilIdle()
        assertEquals(MeContacts(listOf(PersonContactKind.EMAIL)), viewModel.uiState.value.contacts)
        assertEquals(3, contacts.calls.size)
    }

    @Test
    fun onlyARefreshTheUserAskedForAndTheReturnFromTheEditorReadTheContactsAgain() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply { kinds = mapOf(123456 to emptyList()) }
        val viewModel = viewModel(contacts = contacts)
        advanceUntilIdle()
        assertEquals(1, contacts.calls.size)

        // A return to the tab that followed nothing, and the tab's own silent refresh, cost no read.
        viewModel.shown()
        viewModel.refresh(RefreshMode.Silent)
        advanceUntilIdle()
        assertEquals(1, contacts.calls.size)

        contacts.kinds = mapOf(123456 to listOf(PersonContactKind.TELEGRAM))
        viewModel.contactsEditorOpened()
        advanceUntilIdle()
        assertEquals(MeContacts(emptyList()), viewModel.uiState.value.contacts)
        viewModel.shown()
        advanceUntilIdle()
        assertEquals(2, contacts.calls.size)
        assertEquals(MeContacts(listOf(PersonContactKind.TELEGRAM)), viewModel.uiState.value.contacts)

        viewModel.shown()
        advanceUntilIdle()
        assertEquals(2, contacts.calls.size)
    }

    @Test
    fun returningFromTheOwnCardPicksUpItsFreshContactKindsWithoutPolling() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply { kinds = mapOf(123456 to emptyList()) }
        val viewModel = viewModel(contacts = contacts)
        advanceUntilIdle()
        assertEquals(MeContacts(emptyList()), viewModel.uiState.value.contacts)

        contacts.cached = mapOf(123456 to listOf(PersonContactKind.PHONE), 456 to listOf(PersonContactKind.VK))
        viewModel.shown()
        advanceUntilIdle()
        assertEquals(MeContacts(listOf(PersonContactKind.PHONE)), viewModel.uiState.value.contacts)

        contacts.cached = mapOf(123456 to emptyList())
        viewModel.shown()
        advanceUntilIdle()
        assertEquals(MeContacts(emptyList()), viewModel.uiState.value.contacts)
        assertEquals(listOf(123456), contacts.calls)
    }

    @Test
    fun aContactLookupCannotBringBackThePreviousAccountsMarksAfterSignOut() = runTest(main.dispatcher) {
        val answer = CompletableDeferred<List<PersonContactKind>>()
        val contacts = FakePersonContactsRepository().apply { read = { answer.await() } }
        val session = FakeSessionRepository(SessionState.SignedIn(CurrentUser(123456, "Иванов Иван", null)))
        val viewModel = MeViewModel(
            session, FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview(), personContacts = contacts,
        )
        advanceUntilIdle()
        assertEquals(listOf(123456), contacts.calls)
        session.mutableState.value = SessionState.SignedOut
        advanceUntilIdle()
        answer.complete(listOf(PersonContactKind.PHONE))
        advanceUntilIdle()
        assertEquals(MeContacts(), viewModel.uiState.value.contacts)
    }

    @Test
    fun anotherAccountStartsWithoutThePreviousOnesMarks() = runTest(main.dispatcher) {
        val contacts = FakePersonContactsRepository().apply {
            kinds = mapOf(123456 to listOf(PersonContactKind.TELEGRAM))
            read = { isu -> if (isu == 123456) kinds[isu] else null }
        }
        val session = FakeSessionRepository(SessionState.SignedIn(CurrentUser(123456, "Иванов Иван", null)))
        val viewModel = MeViewModel(
            session, FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview(), personContacts = contacts,
        )
        advanceUntilIdle()
        assertEquals(MeContacts(listOf(PersonContactKind.TELEGRAM)), viewModel.uiState.value.contacts)

        session.mutableState.value = SessionState.SignedIn(CurrentUser(777, "Петров Пётр", null))
        advanceUntilIdle()

        assertEquals(listOf(123456, 777), contacts.calls)
        assertEquals(MeContacts(), viewModel.uiState.value.contacts)
    }

    @Test
    fun withoutADirectoryReaderTheRowShowsNoMarks() = runTest(main.dispatcher) {
        val viewModel = viewModel(contacts = null)
        viewModel.contactsEditorOpened()
        viewModel.shown()
        viewModel.refresh(RefreshMode.Pull)
        advanceUntilIdle()

        assertEquals(MeContacts(), viewModel.uiState.value.contacts)
    }

    @Test
    fun summarizesFriendsAndIncomingRequestsFromTheSocialRepository() =
        runTest(main.dispatcher) {
            val social = FakeSocialRepository().apply {
                friends.value = LoadState.Content(listOf(friendProfile(1), friendProfile(2)))
                requests.value = LoadState.Content(FriendRequests(listOf(friendProfile(3)), emptyList()))
                currentUser.value = friendProfile(9).user
            }

            val viewModel = MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(true), FakeDevicesOverview())
            advanceUntilIdle()

            assertEquals(MeFriendsSummary.Content(friends = 2, incomingRequests = 1), viewModel.uiState.value.friends)
            assertEquals(1, viewModel.uiState.value.incomingRequests)
            assertEquals(1, social.refreshes)
        }

    @Test
    fun disabledServicesAndErrorsAreReportedAsSuch() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { friends.value = LoadState.Disabled }
        val viewModel = MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(false), FakeDevicesOverview())
        advanceUntilIdle()
        assertEquals(MeFriendsSummary.Disabled, viewModel.uiState.value.friends)

        social.friends.value = LoadState.Error(AppError.Network)
        advanceUntilIdle()
        assertEquals(MeFriendsSummary.Error, viewModel.uiState.value.friends)
    }

    @Test
    fun reEnablingServicesRefreshesTheSocialData() = runTest(main.dispatcher) {
        val social = FakeSocialRepository()
        val services = FakeCustomServicesRepository(false)
        MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, services, FakeDevicesOverview())
        advanceUntilIdle()
        assertEquals(1, social.refreshes)

        services.enabled.value = true
        advanceUntilIdle()

        assertEquals(2, social.refreshes)
    }

    @Test
    fun aSilentRefreshOnReturnJoinsTheOneInFlightAndALaterOneReachesTheRepository() =
        runTest(main.dispatcher) {
            val social = FakeSocialRepository()
            val viewModel = MeViewModel(FakeSessionRepository(SessionState.SignedIn(null)), social, FakeCustomServicesRepository(true), FakeDevicesOverview())

            viewModel.refresh(RefreshMode.Silent)
            advanceUntilIdle()
            assertEquals(1, social.refreshes)

            viewModel.refresh(RefreshMode.Silent)
            advanceUntilIdle()
            assertEquals(2, social.refreshes)
        }

    @Test
    fun delegatesSignOutOnce() = runTest(main.dispatcher) {
        val repository = FakeSessionRepository(SessionState.SignedIn(null))
        val viewModel = MeViewModel(repository, FakeSocialRepository(), FakeCustomServicesRepository(true), FakeDevicesOverview())

        viewModel.signOut()
        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(1, repository.signOutRequests)
        assertEquals(false, viewModel.uiState.value.signOutInProgress)
    }

    @Test
    fun featureRowsShowWhileTheirSourceHasOneInAStableOrder() = runTest(main.dispatcher) {
        val payments = ProfileEntry("payments", AppIcon.TABLE, UiText.Dynamic("Оплата"), status = null, AppRoutes.Bell)
        val dormitory = ProfileEntry("dormitory", AppIcon.SCHOOL, UiText.Dynamic("Общежитие"), UiText.Dynamic("Заселён"), AppRoutes.Friends)
        val dormitoryRow = MutableStateFlow<ProfileEntry?>(null)
        val sources = listOf(ProfileEntrySource { flowOf(payments) }, ProfileEntrySource { dormitoryRow })

        val viewModel = MeViewModel(
            FakeSessionRepository(SessionState.SignedIn(null)), FakeSocialRepository(), FakeCustomServicesRepository(true),
            FakeDevicesOverview(), sources,
        )
        advanceUntilIdle()
        assertEquals(listOf(payments), viewModel.uiState.value.entries)

        dormitoryRow.value = dormitory
        advanceUntilIdle()
        assertEquals(listOf(dormitory, payments), viewModel.uiState.value.entries)

        dormitoryRow.value = null
        advanceUntilIdle()
        assertEquals(listOf(payments), viewModel.uiState.value.entries)
    }

    private fun viewModel(
        social: FakeSocialRepository = FakeSocialRepository(),
        contacts: FakePersonContactsRepository?,
    ) = MeViewModel(
        FakeSessionRepository(SessionState.SignedIn(CurrentUser(123456, "Иванов Иван", null))),
        social,
        FakeCustomServicesRepository(true),
        FakeDevicesOverview(),
        personContacts = contacts,
    )

    private fun friendProfile(isu: Int) = UserProfile(
        UserSummary(isu, "Пользователь $isu", null, listOf(UserGroup("M3100", 1, "ФИТиП")), UserSharing(true, true)),
        RelationshipState.FRIENDS
    )
}
