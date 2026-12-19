package dev.alllexey.itmowidgets.feature.social.presentation

import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.model.Gender
import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.model.UserProfile
import dev.alllexey.itmowidgets.core.navigation.UserScreenArgs
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.reviews.OwnReviewStatus
import dev.alllexey.itmowidgets.core.reviews.ReviewOrigin
import dev.alllexey.itmowidgets.core.reviews.TeacherReview
import dev.alllexey.itmowidgets.core.reviews.TeacherReviews
import dev.alllexey.itmowidgets.core.reviews.TeacherReviewsRepository
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.social.SocialRepository
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.core.testing.FakeTeacherReviewsRepository
import dev.alllexey.itmowidgets.core.testing.communityReview
import dev.alllexey.itmowidgets.core.testing.ownReview
import dev.alllexey.itmowidgets.core.testing.profile
import dev.alllexey.itmowidgets.core.testing.teacherReviews
import dev.alllexey.itmowidgets.core.testing.teacherSummary
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.social.domain.PersonRepository
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonEducation
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonPosition
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.core.result.LoadState
import dev.alllexey.itmowidgets.shared.feature.social.SocialPlurals
import dev.alllexey.itmowidgets.shared.feature.social.SocialStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import dev.alllexey.itmowidgets.core.schedule.TeacherLessons
import dev.alllexey.itmowidgets.core.schedule.TeacherLessonsGateway
import dev.alllexey.itmowidgets.core.schedule.TeacherNowGateway
import dev.alllexey.itmowidgets.core.schedule.TeacherNowLesson
import kotlinx.datetime.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModelTest {

    private val main = TestMainDispatcher()
    /** The viewer's own lessons with the person: none, answered at once. */
    private val lessons = TaughtBy()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun loadsTheProfileAndMarksTheSignedInUsersOwnPage() = runTest(main.dispatcher) {
        val repository = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val other = viewModel(repository)
        val otherEvents = events(other)
        runCurrent()
        assertEquals(backendContent(), other.uiState.value)
        val self = viewModel(repository, currentIsu = 5)
        val selfEvents = events(self)
        runCurrent()
        assertEquals(true, self.content().social?.isSelf)
        assertEquals(emptyList<UserProfileEvent>(), otherEvents)
        assertEquals(emptyList<UserProfileEvent>(), selfEvents)
    }

    @Test
    fun aPullShowsTheNewPhoneWhenTheDirectoryReturnsItAndRemovesItWhenItDisappears() = runTest(main.dispatcher) {
        val people = personRepository()
        val viewModel = viewModel(people = people)
        runCurrent()
        assertTrue(viewModel.content().contactLines.all.isEmpty())

        val phone = PersonContact(ContactKind.PHONE, "phone", "+7 812 000-00-00", "tel:+78120000000")
        val gate = CompletableDeferred<Unit>()
        people.people = mapOf(5 to AppResult.Success(samplePerson(5).copy(contacts = listOf(phone))))
        people.gate = { gate.await() }
        viewModel.refresh(RefreshMode.Pull)
        runCurrent()
        assertTrue(viewModel.refreshing.value)
        assertTrue(viewModel.content().contactLines.all.isEmpty())
        gate.complete(Unit)
        runCurrent()
        assertEquals(false, viewModel.refreshing.value)
        assertEquals(phone.value, viewModel.content().contactLines.all.single().contact?.value)

        people.people = mapOf(5 to AppResult.Success(samplePerson(5)))
        viewModel.refresh(RefreshMode.Pull)
        runCurrent()
        assertTrue(viewModel.content().contactLines.all.isEmpty())
        assertEquals(3, people.calls)
    }

    @Test
    fun aPullOnAPartialCardGetsContactsNowInsteadOfWaitingForOneMoreRetry() = runTest(main.dispatcher) {
        val slow = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val people = personRepository().apply { gate = { slow.await() } }
        val model = viewModel(social, people)
        val events = events(model)
        runCurrent()
        expireDeadline()
        assertTrue(model.content().contactLines.all.isEmpty())

        val newPhone = PersonContact(ContactKind.PHONE, "phone", "+7 812 000-00-01", "tel:+78120000001")
        people.people = mapOf(5 to AppResult.Success(samplePerson(5).copy(contacts = listOf(newPhone))))
        people.gate = {}
        model.refresh(RefreshMode.Pull)
        runCurrent()
        slow.complete(Unit)
        advanceUntilIdle()

        assertEquals(newPhone.value, model.content().contactLines.all.singleOrNull()?.contact?.value)
        assertEquals(2, people.calls)
        assertTrue(events.isEmpty())
        assertEquals(false, model.isRefreshing)
    }

    @Test
    fun repeatedPullsOnACachedCardReplaceTheEntryReadOnlyOnce() = runTest(main.dispatcher) {
        val first = CompletableDeferred<Unit>()
        val fresh = CompletableDeferred<Unit>()
        val people = personRepository().apply { cached = mapOf(5 to samplePerson(5)); gate = { first.await() } }
        val model = viewModel(people = people)
        runCurrent()
        assertTrue(model.content().contactLines.all.isEmpty())
        people.gate = { fresh.await() }
        repeat(3) {
            model.refresh(RefreshMode.Pull)
            runCurrent()
        }
        val callsBeforeReply = people.calls
        assertTrue(model.isRefreshing)
        first.complete(Unit)
        fresh.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, callsBeforeReply)
        assertEquals(2, people.calls)
        assertEquals(false, model.isRefreshing)
    }

    @Test
    fun aPersonSeenInAListOpensWithContentAndTheNetworkOnlyUpdatesIt() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeSocialRepository().apply {
            cachedProfiles = mapOf(5 to profile(5, RelationshipState.FRIENDS))
            profiles = mapOf(5 to profile(5, RelationshipState.NONE))
            profileGate = { gate.await() }
        }
        val viewModel = viewModel(repository)
        val events = events(viewModel)
        runCurrent()
        assertEquals(backendContent(RelationshipState.FRIENDS), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun aFailedRefreshKeepsTheSeededPageUnlessAccessWasRevoked() = runTest(main.dispatcher) {
        val repository = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val revoked = viewModel(repository)
        val revokedEvents = events(revoked)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.NotFound), revoked.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), revokedEvents)

        repository.profileError = AppError.Network
        val offline = viewModel(repository)
        val offlineEvents = events(offline)
        runCurrent()
        assertEquals(backendContent(RelationshipState.FRIENDS), offline.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), offlineEvents)
    }

    @Test
    fun theHeaderActionsFollowTheRelationshipState() = runTest(main.dispatcher) {
        val repository = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val viewModel = viewModel(repository)
        val events = events(viewModel)
        runCurrent()
        assertEquals(listOf(CardAction.ADD_FRIEND), viewModel.content().actions)
        viewModel.onAction(CardAction.ADD_FRIEND)
        runCurrent()
        assertEquals(RelationshipState.OUTGOING, viewModel.relationship())
        assertEquals(listOf(CardAction.CANCEL_REQUEST), viewModel.content().actions)
        viewModel.onAction(CardAction.CANCEL_REQUEST)
        runCurrent()
        assertEquals(RelationshipState.NONE, viewModel.relationship())
        assertEquals(listOf("send:5", "cancel:5"), repository.actions)
        repository.profiles = mapOf(5 to profile(5, RelationshipState.INCOMING))
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        viewModel.onAction(CardAction.REJECT_REQUEST)
        runCurrent()
        assertEquals(listOf("send:5", "cancel:5", "reject:5"), repository.actions)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun removingAFriendRequiresConfirmationAndFailuresRestoreTheProfile() = runTest(main.dispatcher) {
        val repository = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val viewModel = viewModel(repository)
        val events = events(viewModel)
        runCurrent()
        viewModel.requestRemoveFriend()
        runCurrent()
        assertEquals(emptyList<String>(), repository.actions)
        repository.actionError = AppError.Network
        viewModel.removeFriend()
        runCurrent()
        assertEquals(RelationshipState.FRIENDS, viewModel.relationship())
        assertEquals(false, viewModel.content().busy)
        assertEquals(listOf(confirmRemove(UiText.Dynamic("Пользователь 5")), UserProfileEvent.ActionFailed(AppError.Network)), events)
    }

    @Test
    fun unknownUsersAreReportedAsNotFound() = runTest(main.dispatcher) {
        val viewModel = viewModel()
        val events = events(viewModel)
        advanceUntilIdle()
        assertEquals(UserProfileUiState.Error(AppError.NotFound), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun teacherProfileCombinesMyITMOIdentityAndReviewsWithoutASocialAccount() = runTest(main.dispatcher) {
        val viewModel = viewModel(people = personRepository(), reviews = reviewsRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(reviews = sampleReviews()), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun missingMyITMOIdentityQuietlyFallsBackToTheBackendIncludingAfterRetry() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val viewModel = viewModel(social)
        val events = events(viewModel)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun myITMONotFoundReplacesItsCachedIdentityWithBackendIdentityQuietly() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val people = FakePersonRepository().apply { cached = mapOf(5 to samplePerson(5)) }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun lostCachedIdentityKeepsVisibleContentUntilTheFinalReviewsResponse() = runTest(main.dispatcher) {
        val personGate = CompletableDeferred<Unit>()
        val reviewsGate = CompletableDeferred<Unit>()
        val people = FakePersonRepository().apply { cached = mapOf(5 to samplePerson(5)); gate = { personGate.await() } }
        val reviews = FakeTeacherReviewsRepository().apply { cached = mapOf(5 to sampleReviews()); gate = { reviewsGate.await() } }
        val viewModel = viewModel(people = people, reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        val initial = personContent(reviews = sampleReviews())
        assertEquals(initial, viewModel.uiState.value)
        personGate.complete(Unit)
        runCurrent()
        assertEquals(initial, viewModel.uiState.value)
        reviewsGate.complete(Unit)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.NotFound), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun disabledServicesProduceOneCompletePersonOnlyPageWithoutASnackbar() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profileError = AppError.CustomServicesDisabled }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        advanceUntilIdle()
        assertEquals(listOf(UserProfileUiState.Loading, personContent()), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun aFriendsProfileRetainsItsRelationshipAndIdentifiesTheCurrentUser() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val viewModel = viewModel(social, personRepository(), currentIsu = 5)
        val events = events(viewModel)
        runCurrent()
        assertEquals(SocialBlock(profile(5, RelationshipState.FRIENDS), isSelf = true, busy = false), viewModel.content().social)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun cachedOwnProfileWaitsForCurrentIdentityBeforeItsFirstContent() = runTest(main.dispatcher) {
        val currentGate = CompletableDeferred<Unit>()
        val profileGate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply {
            cachedProfiles = mapOf(5 to profile(5, RelationshipState.NONE))
            profiles = cachedProfiles
            this.profileGate = { profileGate.await() }
        }
        val current = object : CurrentUserProvider {
            override suspend fun getCurrentUser(): CurrentUser { currentGate.await(); return CurrentUser(5, "Я", null) }
        }
        val viewModel = UserProfileViewModel(handle(5), social, FakePersonRepository(), FakeTeacherReviewsRepository(), current, lessons)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        currentGate.complete(Unit)
        runCurrent()
        assertEquals(true, states.filterIsInstance<UserProfileUiState.Content>().single().social?.isSelf)
        profileGate.complete(Unit)
        runCurrent()
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun myITMONetworkFailureKeepsBackendContentAndReportsOnePartialFailure() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val people = FakePersonRepository().apply { this.people = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun myITMONetworkErrorWithoutIdentityCanBeRetriedFromFullScreenError() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { this.people = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(people = people)
        val events = events(viewModel)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.Network), viewModel.uiState.value)
        people.people = mapOf(5 to AppResult.Success(samplePerson(5)))
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun backendNetworkErrorWithoutMyITMOIdentityCanBeRetried() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profileError = AppError.Network }
        val viewModel = viewModel(social)
        val events = events(viewModel)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.Network), viewModel.uiState.value)
        social.profileError = null
        social.profiles = mapOf(5 to profile(5))
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun threeCachedPartsShowContentWhileAllRequestsArePending() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply {
            cachedProfiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profiles = cachedProfiles; profileGate = { gate.await() }
        }
        val people = personRepository().apply { cached = mapOf(5 to samplePerson(5)); this.gate = { gate.await() } }
        val reviews = reviewsRepository().apply { cached = mapOf(5 to sampleReviews()); this.gate = { gate.await() } }
        val viewModel = viewModel(social, people, reviews)
        val events = events(viewModel)
        runCurrent()
        val expected = personContent(social = SocialBlock(profile(5, RelationshipState.FRIENDS), false, false), reviews = sampleReviews())
        assertEquals(expected, viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(expected, viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun socialResponseBeforeDeadlineIsIncludedInTheOnlyInitialContent() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profileGate = { gate.await() } }
        val viewModel = viewModel(social, personRepository(), reviewsRepository())
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(1_000)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(personContent(social = SocialBlock(profile(5, RelationshipState.FRIENDS), false, false), reviews = sampleReviews())),
            states.filterIsInstance<UserProfileUiState.Content>())
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun personResponseBeforeDeadlineOverridesCachedBackendNameInFirstContent() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.NONE)); profiles = cachedProfiles }
        val people = personRepository().apply { this.gate = { gate.await() } }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(1_000)
        gate.complete(Unit)
        runCurrent()
        assertEquals("Персона 5", states.filterIsInstance<UserProfileUiState.Content>().single().name)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun reviewsArrivingAfterTheExactDeadlineOnlyAppendTheLastSection() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val reviews = reviewsRepository().apply { this.gate = { gate.await() } }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        advanceTimeBy(UserProfileViewModel.PART_DEADLINE.inWholeMilliseconds - 1)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, personContent(), personContent(reviews = sampleReviews())), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun lateReviewsFailureKeepsContentAndEmitsExactlyOnePartialFailure() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val reviews = FakeTeacherReviewsRepository().apply { results = mapOf(5 to AppResult.Failure(AppError.Network)); this.gate = { gate.await() } }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(personContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, personContent()), states)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun lateSocialSuccessStaysHiddenUntilASilentRetryUsesItsCache() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profileGate = { gate.await() } }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(personContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
        val retryGate = CompletableDeferred<Unit>()
        social.cachedProfiles = social.profiles
        social.profileGate = { retryGate.await() }
        states.clear()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(personContent(social = SocialBlock(profile(5, RelationshipState.FRIENDS), false, false))), states)
        retryGate.complete(Unit)
        runCurrent()
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun lateSocialNotFoundIsQuietAndNeverInsertsASection() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profileGate = { gate.await() } }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(personContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, personContent()), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun lateSocialForbiddenIsReportedOnceWithoutChangingVisibleContent() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profileGate = { gate.await() } }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(personContent(), viewModel.uiState.value)
        social.profileError = AppError.Forbidden
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, personContent()), states)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun latePersonSuccessPreservesBackendHeaderAndRetryImmediatelyAppliesItsCache() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.NONE)); profiles = cachedProfiles }
        val people = personRepository().apply { this.gate = { gate.await() } }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(backendContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
        people.cached = mapOf(5 to samplePerson(5))
        people.people = mapOf(5 to AppResult.Failure(AppError.Network))
        states.clear()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(personContent(social = SocialBlock(profile(5), false, false))), states)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed, UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun latePersonAppliesWhenBackendIdentityDisappearsBeforeThePersonResponse() = runTest(main.dispatcher) {
        val personGate = CompletableDeferred<Unit>()
        val socialGate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.NONE)); profileGate = { socialGate.await() } }
        val people = personRepository().apply { gate = { personGate.await() } }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(backendContent(), viewModel.uiState.value)
        socialGate.complete(Unit)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        personGate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, backendContent(), personContent()), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun deferredPersonReplaysWhenBackendIdentityDisappearsAfterThePersonResponse() = runTest(main.dispatcher) {
        val personGate = CompletableDeferred<Unit>()
        val socialGate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.NONE)); profileGate = { socialGate.await() } }
        val people = personRepository().apply { gate = { personGate.await() } }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        expireDeadline()
        personGate.complete(Unit)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        socialGate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, backendContent(), personContent()), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun noReadyIdentityMeansNoDeadlineEvenAfterTenSeconds() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val social = FakeSocialRepository().apply { profileGate = { gate.await() } }
        val viewModel = viewModel(social)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(UserProfileUiState.Loading), states)
        gate.complete(Unit)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.NotFound), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun deadlineStartsAtTheFirstReadyIdentityRatherThanScreenOpening() = runTest(main.dispatcher) {
        val personGate = CompletableDeferred<Unit>()
        val reviewsGate = CompletableDeferred<Unit>()
        val people = personRepository().apply { gate = { personGate.await() } }
        val reviews = reviewsRepository().apply { gate = { reviewsGate.await() } }
        val viewModel = viewModel(people = people, reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        personGate.complete(Unit)
        runCurrent()
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        reviewsGate.complete(Unit)
        runCurrent()
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun losingLastReadyIdentityCancelsTheDeadlineAndANewIdentityRestartsIt() = runTest(main.dispatcher) {
        val personGate = CompletableDeferred<Unit>()
        val socialGate = CompletableDeferred<Unit>()
        val reviewsGate = CompletableDeferred<Unit>()
        val people = FakePersonRepository().apply { cached = mapOf(5 to samplePerson(5)); gate = { personGate.await() } }
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)); profileGate = { socialGate.await() } }
        val reviews = FakeTeacherReviewsRepository().apply { gate = { reviewsGate.await() } }
        val viewModel = viewModel(social, people, reviews)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        advanceTimeBy(2_999)
        personGate.complete(Unit)
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(UserProfileUiState.Loading), states)
        socialGate.complete(Unit)
        runCurrent()
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        reviewsGate.complete(Unit)
        runCurrent()
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun retryAfterFullScreenErrorNeverResurrectsTheObsoleteFriendsPage() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { this.people = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        assertEquals(backendContent(RelationshipState.FRIENDS), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
        social.profiles = emptyMap()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(UserProfileUiState.Error(AppError.Network), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
        val gate = CompletableDeferred<Unit>()
        people.people = mapOf(5 to AppResult.Success(samplePerson(5)))
        people.gate = { gate.await() }
        social.profiles = mapOf(5 to profile(5))
        states.clear()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(UserProfileUiState.Loading), states)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(UserProfileUiState.Loading, backendContent()), states)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed, UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun reviewsFailureWithoutCachedReviewsShowsIdentityAndOnePartialFailure() = runTest(main.dispatcher) {
        val reviews = FakeTeacherReviewsRepository().apply { results = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun reviewsFailurePreservesCachedReviewsAndReportsOnePartialFailure() = runTest(main.dispatcher) {
        val reviews = FakeTeacherReviewsRepository().apply { cached = mapOf(5 to sampleReviews()); results = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(reviews = sampleReviews()), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun backendNetworkFailureWithoutCacheKeepsPersonOnlyContentAndReportsOnce() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profileError = AppError.Network }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun forbiddenBackendResponseRemovesCachedPrivateSectionButRetainsMyITMOIdentity() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profileError = AppError.Forbidden }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun unauthorizedBackendResponseRemovesCachedPrivateSectionButRetainsMyITMOIdentity() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { cachedProfiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)); profileError = AppError.Unauthorized }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun simultaneousPartialFailuresProduceOnlyOneLoadEventAndPreserveCachedIdentity() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { cached = mapOf(5 to samplePerson(5)); this.people = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val social = FakeSocialRepository().apply { profileError = AppError.Network }
        val reviews = FakeTeacherReviewsRepository().apply { results = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(social, people, reviews)
        val events = events(viewModel)
        runCurrent()
        assertEquals(personContent(), viewModel.uiState.value)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun visibleRetryStaysSilentWithoutLoadingOrDeadlineWhileFreshSectionsArrive() = runTest(main.dispatcher) {
        val people = personRepository()
        val reviews = FakeTeacherReviewsRepository()
        val viewModel = viewModel(people = people, reviews = reviews)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        people.people = mapOf(5 to AppResult.Success(samplePerson(5).copy(name = "Новое имя")))
        reviews.results = mapOf(5 to AppResult.Success(sampleReviews()))
        people.gate = { gate.await() }
        reviews.gate = { gate.await() }
        states.clear()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(emptyList<UserProfileUiState>(), states)
        gate.complete(Unit)
        runCurrent()
        assertEquals(personContent(reviews = sampleReviews(), name = "Новое имя"), viewModel.uiState.value)
        assertTrue(states.all { it is UserProfileUiState.Content })
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun visibleRetryRetainsLastBackendPageUntilReplacementMyITMOIdentityArrives() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { this.people = mapOf(5 to AppResult.Failure(AppError.Network)) }
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.NONE)) }
        val viewModel = viewModel(social, people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
        val gate = CompletableDeferred<Unit>()
        people.people = mapOf(5 to AppResult.Success(samplePerson(5)))
        people.gate = { gate.await() }
        social.profiles = emptyMap()
        states.clear()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(backendContent(), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileUiState>(), states)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf<UserProfileUiState>(personContent()), states)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.LoadFailed), events)
    }

    @Test
    fun retryCancelsPreviousRequestsWithoutAcceptingTheirResultOrEmittingTheirFailure() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var cancelled = false
        val people = personRepository().apply { this.gate = { try { gate.await() } finally { cancelled = true } } }
        val viewModel = viewModel(people = people)
        val events = events(viewModel)
        val states = states(viewModel)
        runCurrent()
        people.gate = {}
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertTrue(cancelled)
        assertEquals(2, people.calls)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(UserProfileUiState.Loading, personContent()), states)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun relationshipBusyStateRejectsRapidTapsUntilTheActionFinishes() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val base = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.INCOMING)) }
        val social = object : SocialRepository by base {
            override suspend fun acceptRequest(isu: Int): AppResult<UserProfile> { calls += 1; gate.await(); return base.acceptRequest(isu) }
        }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        viewModel.onAction(CardAction.ACCEPT_REQUEST)
        viewModel.onAction(CardAction.ACCEPT_REQUEST)
        viewModel.onAction(CardAction.REJECT_REQUEST)
        runCurrent()
        assertEquals(true, viewModel.content().busy)
        viewModel.onAction(CardAction.ACCEPT_REQUEST)
        viewModel.onAction(CardAction.REJECT_REQUEST)
        runCurrent()
        assertEquals(1, calls)
        assertEquals(emptyList<String>(), base.actions)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("accept:5"), base.actions)
        assertEquals(RelationshipState.FRIENDS, viewModel.relationship())
        assertEquals(false, viewModel.content().busy)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun theFriendsButtonAsksBeforeItRemovesTheFriend() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(listOf(CardAction.FRIENDS), viewModel.content().actions)

        viewModel.onAction(CardAction.FRIENDS)
        runCurrent()

        assertEquals(listOf<UserProfileEvent>(confirmRemove(UiText.Dynamic("Персона 5"))), events)
        assertEquals(emptyList<String>(), social.actions)
        assertEquals(RelationshipState.FRIENDS, viewModel.relationship())
        // `Написать` belongs to the host: the ViewModel has nothing to do for it.
        viewModel.onAction(CardAction.WRITE)
        runCurrent()
        assertEquals(emptyList<String>(), social.actions)
    }

    @Test
    fun theDetailsOpenOnATapSurviveARefreshAndAreRestoredFromTheSavedState() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val handle = handle(5)
        val viewModel = UserProfileViewModel(handle, social, personRepository(), FakeTeacherReviewsRepository(), currentUser(1), lessons)
        runCurrent()
        assertEquals(false, viewModel.content().detailsExpanded)

        viewModel.toggleDetails()
        runCurrent()
        assertEquals(true, viewModel.content().detailsExpanded)
        assertEquals(true, handle.get<Boolean>(UserProfileViewModel.DETAILS_EXPANDED))

        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(true, viewModel.content().detailsExpanded)

        viewModel.toggleDetails()
        runCurrent()
        assertEquals(false, viewModel.content().detailsExpanded)

        val restored = SavedStateHandle(mapOf(UserScreenArgs.ISU to 5, UserProfileViewModel.DETAILS_EXPANDED to true))
        val again = UserProfileViewModel(restored, social, personRepository(), FakeTeacherReviewsRepository(), currentUser(1), lessons)
        runCurrent()
        assertEquals(true, again.content().detailsExpanded)
    }

    @Test
    fun theContactsOpenOnATapStayOpenAndAreRestoredFromTheSavedState() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val handle = handle(5)
        val viewModel = UserProfileViewModel(handle, social, personRepository(), FakeTeacherReviewsRepository(), currentUser(1), lessons)
        runCurrent()
        assertEquals(false, viewModel.content().contactLines.expanded)

        viewModel.expandContacts()
        runCurrent()
        assertEquals(true, viewModel.content().contactLines.expanded)
        assertEquals(true, handle.get<Boolean>(UserProfileViewModel.CONTACTS_EXPANDED))
        // There is no row to close them again: a second call keeps them open.
        viewModel.expandContacts()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(true, viewModel.content().contactLines.expanded)

        val restored = SavedStateHandle(mapOf(UserScreenArgs.ISU to 5, UserProfileViewModel.CONTACTS_EXPANDED to true))
        val again = UserProfileViewModel(restored, social, personRepository(), FakeTeacherReviewsRepository(), currentUser(1), lessons)
        runCurrent()
        assertEquals(true, again.content().contactLines.expanded)
    }

    @Test
    fun removeConfirmationUsesMyITMOHeaderNameAndSuccessfulRemovalUpdatesRelationship() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.FRIENDS)) }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        viewModel.requestRemoveFriend()
        runCurrent()
        assertEquals(listOf<UserProfileEvent>(confirmRemove(UiText.Dynamic("Персона 5"))), events)
        assertEquals(emptyList<String>(), social.actions)
        viewModel.removeFriend()
        runCurrent()
        assertEquals(listOf("remove:5"), social.actions)
        assertEquals(RelationshipState.NONE, viewModel.relationship())
        assertEquals(listOf<UserProfileEvent>(confirmRemove(UiText.Dynamic("Персона 5"))), events)
    }

    @Test
    fun anEmptyBackendNameConfirmsTheRemovalAndHeadsThePageWithThePlaceholder() = runTest(main.dispatcher) {
        val unnamed = profile(5, RelationshipState.FRIENDS).let { it.copy(user = it.user.copy(name = "")) }
        val viewModel = viewModel(FakeSocialRepository().apply { profiles = mapOf(5 to unnamed) })
        val events = events(viewModel)
        runCurrent()
        val placeholder = UiText.Res(CoreStrings.user_name_placeholder, listOf(5))
        assertEquals(placeholder, viewModel.content().displayName)

        viewModel.requestRemoveFriend()
        runCurrent()

        assertEquals(listOf<UserProfileEvent>(confirmRemove(placeholder)), events)
    }

    @Test
    fun theRemovalOfAWomanIsConfirmedInTheFeminineForm() = runTest(main.dispatcher) {
        val woman = profile(5, RelationshipState.FRIENDS).let { it.copy(user = it.user.copy(gender = Gender.FEMALE)) }
        val viewModel = viewModel(FakeSocialRepository().apply { profiles = mapOf(5 to woman) })
        val events = events(viewModel)
        runCurrent()

        viewModel.requestRemoveFriend()
        runCurrent()

        assertEquals(
            listOf<UserProfileEvent>(
                UserProfileEvent.ConfirmRemove(
                    UiText.Res(SocialStrings.friends_remove_confirm_message_female, listOf(viewModel.content().displayName)),
                ),
            ),
            events,
        )
    }

    @Test
    fun aRetryWhileARetryRunsJoinsIt() = runTest(main.dispatcher) {
        val people = personRepository()
        val viewModel = viewModel(people = people)
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        people.gate = { gate.await() }

        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(2, people.calls)
        assertEquals(personContent(), viewModel.uiState.value)
    }

    @Test
    fun blockedRelationshipOffersAndTakesNoFriendshipAction() = runTest(main.dispatcher) {
        val social = FakeSocialRepository().apply { profiles = mapOf(5 to profile(5, RelationshipState.BLOCKED)) }
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        assertEquals(emptyList(), viewModel.content().actions)
        viewModel.requestRemoveFriend()
        viewModel.onAction(CardAction.REJECT_REQUEST)
        runCurrent()
        assertEquals(emptyList<String>(), social.actions)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun personOnlyProfileIgnoresAllRelationshipActions() = runTest(main.dispatcher) {
        val social = FakeSocialRepository()
        val viewModel = viewModel(social, personRepository())
        val events = events(viewModel)
        runCurrent()
        viewModel.onAction(CardAction.ADD_FRIEND)
        viewModel.requestRemoveFriend()
        viewModel.removeFriend()
        runCurrent()
        assertEquals(emptyList<String>(), social.actions)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun anUpdateForThisTeacherReplacesTheReviewsOnThePageAndOthersAreIgnored() = runTest(main.dispatcher) {
        val reviews = reviewsRepository()
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        runCurrent()
        val updated = teacherReviews(5, listOf(communityReview("r2")), mine = ownReview(OwnReviewStatus.PENDING))

        reviews.updates.emit(teacherReviews(6, listOf(communityReview("elsewhere"))))
        runCurrent()
        assertEquals(section(), viewModel.content().reviews)
        reviews.updates.emit(updated)
        runCurrent()

        assertEquals(section(updated), viewModel.content().reviews)
        assertEquals(2, viewModel.content().reviews?.count)
    }

    @Test
    fun theSummaryFromTheReviewsReplyReachesTheSectionAndSurvivesAVote() = runTest(main.dispatcher) {
        val summary = teacherSummary()
        val loaded = teacherReviews(5, listOf(communityReview("r1")), summary = summary)
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(loaded))
            voteResult = AppResult.Success(teacherReviews(5, listOf(communityReview("r1").copy(score = 1, myVote = 1)), summary = summary))
        }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        runCurrent()
        assertEquals(summary, viewModel.content().reviews?.summary)

        viewModel.vote("r1", up = true)
        runCurrent()

        assertEquals(1, viewModel.content().reviews?.items?.single()?.myVote)
        assertEquals(summary, viewModel.content().reviews?.summary)
    }

    @Test
    fun theSummaryScalesStartFoldedToggleAndKeepTheirStateAcrossUpdates() = runTest(main.dispatcher) {
        val summary = teacherSummary()
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(teacherReviews(5, listOf(communityReview("r1")), summary = summary)))
        }
        val handle = handle(5)
        val viewModel = UserProfileViewModel(handle, FakeSocialRepository(), personRepository(), reviews, currentUser(1), lessons)
        runCurrent()
        assertEquals(false, viewModel.content().reviews?.summaryExpanded)

        viewModel.toggleSummaryScales()
        runCurrent()
        assertEquals(true, viewModel.content().reviews?.summaryExpanded)
        assertEquals(true, handle.get<Boolean>(UserProfileViewModel.SUMMARY_EXPANDED))

        reviews.updates.emit(teacherReviews(5, listOf(communityReview("r1"), communityReview("r2")), summary = summary))
        runCurrent()
        assertEquals(2, viewModel.content().reviews?.items?.size)
        assertEquals(true, viewModel.content().reviews?.summaryExpanded)

        viewModel.toggleSummaryScales()
        runCurrent()
        assertEquals(false, viewModel.content().reviews?.summaryExpanded)
    }

    @Test
    fun theExpandedSummaryIsRestoredFromTheSavedState() = runTest(main.dispatcher) {
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(teacherReviews(5, listOf(communityReview("r1")), summary = teacherSummary())))
        }
        val handle = SavedStateHandle(mapOf(UserScreenArgs.ISU to 5, UserProfileViewModel.SUMMARY_EXPANDED to true))
        val viewModel = UserProfileViewModel(handle, FakeSocialRepository(), personRepository(), reviews, currentUser(1), lessons)
        runCurrent()

        assertEquals(true, viewModel.content().reviews?.summaryExpanded)
    }

    @Test
    fun lateReviewsThatArriveAsAnUpdateAreAppendedWithoutASnackbar() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val reviews = reviewsRepository().apply { this.gate = { gate.await() } }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        expireDeadline()
        assertEquals(personContent(), viewModel.uiState.value)

        reviews.updates.emit(sampleReviews())
        runCurrent()

        assertEquals(personContent(reviews = sampleReviews()), viewModel.uiState.value)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun aVoteKeepsEveryReviewInItsPlaceUntilARetryRanksThemAfresh() = runTest(main.dispatcher) {
        val first = teacherReviews(5, listOf(communityReview("a").copy(score = 3), communityReview("b").copy(score = 2),
            communityReview("c").copy(score = 1)))
        // Backend answers a vote with its own ranking: «c» jumps to the top.
        val ranked = teacherReviews(5, listOf(communityReview("c").copy(score = 9, myVote = 1), communityReview("a").copy(score = 3),
            communityReview("b").copy(score = 2)))
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(first))
            voteResult = AppResult.Success(ranked)
        }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        runCurrent()

        viewModel.vote("c", up = true)
        runCurrent()
        assertEquals(listOf("a", "b", "c"), viewModel.content().reviews?.items?.map { it.id })
        assertEquals(9, viewModel.content().reviews?.items?.last()?.score)

        // A review that was not shown yet follows the shown ones; an update from the editor keeps the order too.
        reviews.updates.emit(teacherReviews(5, listOf(communityReview("new").copy(score = 20)) + ranked.reviews))
        runCurrent()
        assertEquals(listOf("a", "b", "c", "new"), viewModel.content().reviews?.items?.map { it.id })

        reviews.results = mapOf(5 to AppResult.Success(ranked))
        viewModel.refresh(RefreshMode.Force)
        runCurrent()
        assertEquals(listOf("c", "a", "b"), viewModel.content().reviews?.items?.map { it.id })
    }

    @Test
    fun aThumbVotesTheThumbOfTheCurrentVoteTakesItBackAndTheOtherThumbSwitches() = runTest(main.dispatcher) {
        val voted = teacherReviews(5, listOf(communityReview("r1").copy(score = 1, myVote = 1)))
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(teacherReviews(5, listOf(communityReview("r1")))))
            voteResult = AppResult.Success(voted)
        }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        runCurrent()

        viewModel.vote("r1", up = true)
        runCurrent()
        assertEquals(1, viewModel.content().reviews?.items?.single()?.myVote)
        viewModel.vote("r1", up = true)
        runCurrent()
        viewModel.vote("r1", up = false)
        runCurrent()

        assertEquals(listOf("vote:5:r1:1", "vote:5:r1:0", "vote:5:r1:-1"), reviews.actions)
    }

    @Test
    fun aVoteInFlightMarksTheReviewBusyAndIgnoresMoreTaps() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(teacherReviews(5, listOf(communityReview("r1"), communityReview("r2")))))
            voteResult = AppResult.Failure(AppError.Restricted)
            mutationGate = { gate.await() }
        }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        runCurrent()

        viewModel.vote("r1", up = false)
        runCurrent()
        assertEquals("r1", viewModel.content().reviews?.busyId)
        viewModel.vote("r1", up = true)
        viewModel.vote("r2", up = true)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("vote:5:r1:-1"), reviews.actions)
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.ActionFailed(AppError.Restricted)), events)
        assertEquals(null, viewModel.content().reviews?.busyId)
    }

    @Test
    fun deletingTheOwnReviewAsksFirstAndThenBringsBackWriting() = runTest(main.dispatcher) {
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(5 to AppResult.Success(teacherReviews(5, mine = ownReview())))
            deleteResult = AppResult.Success(teacherReviews(5))
        }
        val viewModel = viewModel(people = personRepository(), reviews = reviews)
        val events = events(viewModel)
        runCurrent()
        assertEquals(false, viewModel.content().reviews?.canWrite)

        viewModel.requestDeleteOwnReview()
        runCurrent()
        assertEquals(listOf<UserProfileEvent>(UserProfileEvent.ConfirmDeleteReview), events)
        assertEquals(emptyList<String>(), reviews.actions)
        viewModel.deleteOwnReview()
        runCurrent()

        assertEquals(listOf("delete:5"), reviews.actions)
        assertEquals(null, viewModel.content().reviews?.mine)
        assertEquals(true, viewModel.content().reviews?.canWrite)
    }

    private fun personRepository() = FakePersonRepository().apply { people = mapOf(5 to AppResult.Success(samplePerson(5))) }
    private fun reviewsRepository() = FakeTeacherReviewsRepository().apply { results = mapOf(5 to AppResult.Success(sampleReviews())) }
    private fun sampleReviews() = teacherReviews(5, listOf(TeacherReview("review-1", "Предмет", null, "Текст отзыва", 0, 0,
        ReviewOrigin.Reviews("Источник", "https://example.org/review"))))
    private fun personContent(social: SocialBlock? = null, reviews: TeacherReviews? = null, name: String = "Персона 5") =
        userProfileUiState(
            5,
            ProfilePart.Ready(samplePerson(5).copy(name = name)),
            social?.let { ProfilePart.Ready(it) } ?: ProfilePart.Absent,
            reviews?.let { ProfilePart.Ready(it) } ?: ProfilePart.Absent,
        )
    private fun section(reviews: TeacherReviews = sampleReviews(), busyId: String? = null) = profileReviews(reviews, samplePerson(5), busyId)
    private fun TestScope.expireDeadline() { advanceTimeBy(UserProfileViewModel.PART_DEADLINE.inWholeMilliseconds); runCurrent() }
    private fun TestScope.states(viewModel: UserProfileViewModel) = mutableListOf<UserProfileUiState>().also { states ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.toList(states) }
    }

    private fun TestScope.events(viewModel: UserProfileViewModel) = mutableListOf<UserProfileEvent>().also { events ->
        backgroundScope.launch { viewModel.events.toList(events) }
    }

    private fun viewModel(
        social: SocialRepository = FakeSocialRepository(),
        people: PersonRepository = FakePersonRepository(),
        reviews: TeacherReviewsRepository = FakeTeacherReviewsRepository(),
        currentIsu: Int = 1,
        lessons: TeacherLessonsGateway = this.lessons,
        now: TeacherNowGateway? = null,
    ) = UserProfileViewModel(handle(5), social, people, reviews, currentUser(currentIsu), lessons, now)

    private fun backendContent(relationship: RelationshipState = RelationshipState.NONE) = userProfileUiState(
        5, ProfilePart.Absent, ProfilePart.Ready(SocialBlock(profile(5, relationship), isSelf = false, busy = false)), ProfilePart.Absent,
    )

    private fun UserProfileViewModel.content() = uiState.value as UserProfileUiState.Content

    /** A profile whose friends Backend lets the viewer open. */
    private fun openFriends(relationship: RelationshipState = RelationshipState.FRIENDS) =
        profile(5, relationship).let { it.copy(user = it.user.copy(sharing = it.user.sharing.copy(friends = true))) }

    private fun mutual(count: Int): UiText = UiText.Plural(SocialPlurals.user_profile_mutual_friends, count, listOf(count))

    /** Someone's friends, [mutual] of them the viewer's friends too; built outside a repository's `apply`. */
    private fun friendList(count: Int, mutual: Int = 0, relationship: RelationshipState = RelationshipState.FRIENDS) =
        List(count) { index -> profile(11 + index, if (index < mutual) relationship else RelationshipState.NONE) }

    @Test
    fun theFriendsRowGetsItsNumbersFromThePersonsListWithoutHoldingTheCard() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeSocialRepository().apply {
            profiles = mapOf(5 to openFriends())
            userFriendsResult = AppResult.Success(friendList(3, mutual = 1))
            userFriendsGate = { gate.await() }
        }
        val viewModel = viewModel(repository)
        val events = events(viewModel)
        runCurrent()

        // The card is there while the list is still on its way; the row has no numbers yet.
        assertEquals(listOf(5), repository.userFriendsCalls)
        assertTrue(checkNotNull(viewModel.content().study).friends)
        assertEquals(null, viewModel.content().friendCount)

        gate.complete(Unit)
        runCurrent()
        assertEquals(3, viewModel.content().friendCount)
        assertEquals(mutual(1), viewModel.content().mutualFriends)

        // The viewer's own list, once the app has it, decides who is shared.
        repository.friends.value = LoadState.Content(friendList(3, mutual = 3).drop(1))
        runCurrent()
        assertEquals(mutual(2), viewModel.content().mutualFriends)
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun theFriendsRowShowsTheNumbersOfAnEarlierVisitAtOnceAndKeepsThemWhenTheReadFails() = runTest(main.dispatcher) {
        val repository = FakeSocialRepository().apply {
            profiles = mapOf(5 to openFriends())
            cachedUserFriends = mapOf(5 to friendList(2, mutual = 1))
            userFriendsResult = AppResult.Failure(AppError.Network)
        }
        val viewModel = viewModel(repository)
        val events = events(viewModel)
        runCurrent()

        assertEquals(listOf(5), repository.userFriendsCalls)
        assertEquals(2, viewModel.content().friendCount)
        assertEquals(mutual(1), viewModel.content().mutualFriends)
        // A failed read of the numbers is silent: the card says nothing about it.
        assertEquals(emptyList<UserProfileEvent>(), events)
    }

    @Test
    fun theFriendsRowStaysWithoutNumbersWhenTheReadFailsOrIsRefused() = runTest(main.dispatcher) {
        val failing = FakeSocialRepository().apply {
            profiles = mapOf(5 to openFriends())
            userFriendsResult = AppResult.Failure(AppError.Network)
        }
        val failed = viewModel(failing)
        val failedEvents = events(failed)
        runCurrent()
        assertTrue(checkNotNull(failed.content().study).friends)
        assertEquals(null, failed.content().friendCount)
        assertEquals(null, failed.content().mutualFriends)
        assertEquals(emptyList<UserProfileEvent>(), failedEvents)

        // A refusal takes away what an earlier visit left.
        val refusing = FakeSocialRepository().apply {
            profiles = mapOf(5 to openFriends())
            cachedUserFriends = mapOf(5 to friendList(1, mutual = 1))
            userFriendsResult = AppResult.Failure(AppError.Forbidden)
        }
        val refused = viewModel(refusing)
        runCurrent()
        assertEquals(null, refused.content().friendCount)
        assertEquals(null, refused.content().mutualFriends)
    }

    @Test
    fun theFriendsAreNotAskedForWhenBackendHidesThemAndTheOwnCardCountsTheViewersList() = runTest(main.dispatcher) {
        // Backend's profile does not open the friends: no row, no call, whatever an earlier visit cached.
        val hidden = FakeSocialRepository().apply {
            profiles = mapOf(5 to profile(5, RelationshipState.NONE))
            cachedUserFriends = mapOf(5 to friendList(1, mutual = 1))
        }
        val stranger = viewModel(hidden)
        runCurrent()
        assertEquals(emptyList(), hidden.userFriendsCalls)
        assertEquals(null, stranger.content().friendCount)

        // A person Backend does not know has no row either.
        val unknown = FakeSocialRepository()
        viewModel(unknown, people = personRepository())
        runCurrent()
        assertEquals(emptyList(), unknown.userFriendsCalls)

        // The own card: the viewer's own list, no call for it.
        val own = FakeSocialRepository().apply {
            profiles = mapOf(5 to profile(5, RelationshipState.NONE))
            friends.value = LoadState.Content(friendList(2, mutual = 2))
        }
        val self = viewModel(own, currentIsu = 5)
        runCurrent()
        assertEquals(emptyList(), own.userFriendsCalls)
        assertEquals(2, self.content().friendCount)
        assertEquals(null, self.content().mutualFriends)
    }
    private fun UserProfileViewModel.relationship() = content().social?.profile?.relationship
    private fun handle(isu: Int) = SavedStateHandle(mapOf(UserScreenArgs.ISU to isu))
    private fun currentUser(isu: Int) = object : CurrentUserProvider {
        override suspend fun getCurrentUser(): CurrentUser = CurrentUser(isu, "Я", null)
    }

    @Test
    fun aTeachersCardAsksTheViewersLessonsAndPutsTeachingFirstWhenTheyTeachTheViewer() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { people = mapOf(5 to AppResult.Success(sampleTeacher())) }
        val taught = TaughtBy(AppResult.Success(TeacherLessons(setOf(1L), listOf("Алгоритмы"))))
        val viewModel = viewModel(people = people, lessons = taught)
        runCurrent()

        assertEquals(listOf(5), taught.asked)
        assertEquals(true, viewModel.content().teachingFirst)
        assertEquals(listOf("Алгоритмы"), viewModel.content().teaching?.subjects?.map { it.name })
    }

    @Test
    fun aStudentsCardNeverAsksTheLessonsAndAFailedAnswerTeachesNothing() = runTest(main.dispatcher) {
        val taught = TaughtBy(AppResult.Success(TeacherLessons(setOf(1L), listOf("Алгоритмы"))))
        viewModel(people = personRepository(), lessons = taught)
        runCurrent()
        assertEquals(emptyList(), taught.asked)

        val people = FakePersonRepository().apply { people = mapOf(5 to AppResult.Success(sampleTeacher())) }
        val failed = viewModel(people = people, lessons = TaughtBy(AppResult.Failure(AppError.Network)))
        runCurrent()
        assertEquals(false, failed.content().teachingFirst)
        assertEquals(emptyList(), failed.content().teaching?.subjects?.map { it.name })
    }

    @Test
    fun slowLessonsAreDroppedAtTheDeadlineAndDoNotMoveTheShownCard() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val people = FakePersonRepository().apply { people = mapOf(5 to AppResult.Success(sampleTeacher())) }
        val taught = TaughtBy(AppResult.Success(TeacherLessons(setOf(1L), listOf("Алгоритмы"))), gate)
        val viewModel = viewModel(people = people, lessons = taught)
        runCurrent()
        assertEquals(UserProfileUiState.Loading, viewModel.uiState.value)

        expireDeadline()
        assertEquals(false, viewModel.content().teachingFirst)

        gate.complete(Unit)
        runCurrent()
        assertEquals(false, viewModel.content().teachingFirst)
        assertEquals(emptyList(), viewModel.content().teaching?.subjects?.map { it.name })
    }

    @Test
    fun aStudentWithoutTheAppIsInvitedOnlyWhenTheViewerIsConnected() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply {
            people = mapOf(5 to AppResult.Success(samplePerson(5).copy(education = listOf(PersonEducation("M3206", 2, "ФИТиП")))))
        }
        val absent = viewModel(people = people)
        runCurrent()
        assertEquals(listOf(CardAction.INVITE), absent.content().actions)

        val offline = viewModel(FakeSocialRepository().apply { profileError = AppError.CustomServicesDisabled }, people)
        runCurrent()
        assertEquals(emptyList(), offline.content().actions)
    }

    @Test
    fun aTeachersCardShowsTheirLessonNowAndItsFailureShowsNothing() = runTest(main.dispatcher) {
        val people = FakePersonRepository().apply { people = mapOf(5 to AppResult.Success(sampleTeacher())) }
        val lesson = TeacherNowLesson(
            LocalTime(11, 40), LocalTime(13, 10), "Алгоритмы", 3, "2337", "Кронверкский пр., 49", false, listOf("M3207"), true,
        )
        val asked = mutableListOf<Int>()
        val shown = viewModel(people = people, now = TeacherNowGateway { asked += it; AppResult.Success(lesson) })
        runCurrent()
        assertEquals(listOf(5), asked)
        assertEquals(true, shown.content().teaching?.now?.isNow)

        val failed = viewModel(people = people, now = TeacherNowGateway { AppResult.Failure(AppError.Network) })
        runCurrent()
        assertEquals(null, failed.content().teaching?.now)

        val student = viewModel(people = personRepository(), now = TeacherNowGateway { asked += it; AppResult.Success(lesson) })
        runCurrent()
        assertEquals(listOf(5), asked)
        assertEquals(null, student.content().teaching)
    }

    /** The question about a friend whose gender Backend does not know: the masculine form. */
    private fun confirmRemove(name: UiText): UserProfileEvent =
        UserProfileEvent.ConfirmRemove(UiText.Res(SocialStrings.friends_remove_confirm_message, listOf(name)))

    private fun sampleTeacher() = samplePerson(5).copy(positions = listOf(PersonPosition("доцент", "Кафедра физики")))

    /** Answers [answer] once [gate] opens and records whom it was asked about. */
    private class TaughtBy(
        private val answer: AppResult<TeacherLessons> = AppResult.Success(TeacherLessons(emptySet(), emptyList())),
        private val gate: CompletableDeferred<Unit>? = null,
    ) : TeacherLessonsGateway {
        val asked = mutableListOf<Int>()

        override fun taughtBy(teacherIsu: Int): Flow<AppResult<TeacherLessons>> = flow {
            asked += teacherIsu
            gate?.await()
            emit(answer)
        }
    }
}
