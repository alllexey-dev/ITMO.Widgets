package dev.alllexey.itmowidgets.feature.social.ui.profile

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.model.RelationshipState
import dev.alllexey.itmowidgets.core.navigation.UserScreenArgs
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.CurrentUserProvider
import dev.alllexey.itmowidgets.core.testing.FakeSocialRepository
import dev.alllexey.itmowidgets.core.testing.FakeTeacherReviewsRepository
import dev.alllexey.itmowidgets.core.testing.ownReview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.social.domain.model.ContactKind
import dev.alllexey.itmowidgets.feature.social.domain.model.Person
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonContact
import dev.alllexey.itmowidgets.feature.social.domain.model.PersonRoom
import dev.alllexey.itmowidgets.feature.social.presentation.FakePersonRepository
import dev.alllexey.itmowidgets.feature.social.presentation.UserProfileUiState
import dev.alllexey.itmowidgets.feature.social.presentation.UserProfileViewModel
import dev.alllexey.itmowidgets.feature.social.ui.reviews.TeacherReviewTestTags
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.awaitText
import kotlin.test.Test
import kotlin.test.assertEquals
import dev.alllexey.itmowidgets.feature.social.ui.profile.CardFixtures as P

/** `UserProfileRoute` with the real ViewModel over fakes: its snackbars, its dialogs and the page its exits get. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class UserProfileRouteTest {

    @Test
    fun aFailedPartOffersOneRetryThatLoadsIt() = runComposeUiTest {
        val reviews = FakeTeacherReviewsRepository().apply { results = mapOf(P.ISU to AppResult.Failure(AppError.Network)) }
        val viewModel = viewModel(reviews = reviews)
        setRoute(viewModel)

        waitUntil { content(viewModel) != null }
        awaitText("Часть данных не загрузилась").assertExists()
        assertEquals(null, content(viewModel)?.reviews)

        reviews.results = mapOf(P.ISU to AppResult.Success(P.teacherReviews))
        onNodeWithText("Повторить").performClick()
        waitUntil { content(viewModel)?.reviews != null }
        onNodeWithText("Часть данных не загрузилась").assertDoesNotExist()
        assertEquals(2, reviews.calls)
    }

    @Test
    fun removingAFriendAsksFirstAndACancelLeavesTheFriendship() = runComposeUiTest {
        val social = FakeSocialRepository().apply { profiles = mapOf(P.ISU to P.studentProfile(RelationshipState.FRIENDS)) }
        val viewModel = viewModel(social = social)
        setRoute(viewModel)
        waitUntil { content(viewModel)?.social != null }

        // `В друзьях` is the friendship as a button: a tap asks first.
        onNodeWithText("В друзьях").performClick()
        onNodeWithText("Удалить из друзей?").assertExists()
        onNodeWithText("${P.LONG_NAME} перестанет видеть ваши данные для друзей, а вы — его.").assertExists()
        onNodeWithText("Отмена").performClick()
        onNode(isDialog()).assertDoesNotExist()
        assertEquals(emptyList<String>(), social.actions)

        onNodeWithText("В друзьях").performClick()
        onNode(hasText("Удалить") and hasAnyAncestor(isDialog())).performClick()
        waitUntil { social.actions.isNotEmpty() }
        onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("remove:${P.ISU}"), social.actions)
    }

    @Test
    fun deletingTheOwnReviewAsksFirst() = runComposeUiTest {
        val withOwn = P.teacherReviews.copy(reviews = emptyList(), mine = ownReview())
        val reviews = FakeTeacherReviewsRepository().apply {
            results = mapOf(P.ISU to AppResult.Success(withOwn))
            deleteResult = AppResult.Success(withOwn.copy(mine = null))
        }
        val viewModel = viewModel(reviews = reviews)
        setRoute(viewModel)
        waitUntil { content(viewModel)?.reviews?.mine != null }

        scrollTo(TeacherReviewTestTags.OWN_REVIEW)
        onNodeWithContentDescription("Действия с отзывом").performClick()
        onNodeWithText("Удалить").performClick()
        onNodeWithText("Удалить отзыв?").assertExists()
        onNode(hasText("Удалить") and hasAnyAncestor(isDialog())).performClick()
        waitUntil { content(viewModel)?.reviews?.mine == null }
        onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("delete:${P.ISU}"), reviews.actions)
    }

    @Test
    fun aFailedActionSaysWhyInASnackbar() = runComposeUiTest {
        val social = FakeSocialRepository().apply {
            profiles = mapOf(P.ISU to P.studentProfile(RelationshipState.NONE))
            actionError = AppError.Restricted
        }
        val viewModel = viewModel(social = social)
        setRoute(viewModel)
        waitUntil { content(viewModel)?.social != null }

        onNodeWithTag(UserProfileTestTags.PRIMARY).performClick()
        waitUntil { social.actions.isNotEmpty() }
        awaitText("Не получилось: Действие ограничено модерацией").assertExists()
    }

    @Test
    fun theExitsGetThePageOnScreen() = runComposeUiTest {
        val writable = P.teacherReviews.copy(canWrite = true, knownTeacher = true)
        val reviews = FakeTeacherReviewsRepository().apply { results = mapOf(P.ISU to AppResult.Success(writable)) }
        val viewModel = viewModel(reviews = reviews)
        val opened = mutableListOf<String>()
        setRoute(
            viewModel,
            UserProfileExits(
                onShare = { opened += "share:${it.isu}" },
                onCopyIsu = { opened += "copy:$it" },
                onReviewEditor = { opened += "editor:${it.isu}:${it.name}" },
                onSource = { opened += "source:$it" },
            ),
        )
        waitUntil { content(viewModel)?.reviews != null }

        onNodeWithTag(UserProfileTestTags.SHARE).performClick()
        onNodeWithTag(UserProfileTestTags.ISU).performClick()
        // A teacher who may be reviewed: `Написать отзыв` is the header's only button.
        onNodeWithTag(UserProfileTestTags.PRIMARY).performClick()

        assertEquals(listOf("share:${P.ISU}", "copy:${P.ISU}", "editor:${P.ISU}:${P.LONG_NAME}"), opened)
    }

    @Test
    fun writeOpensTheFirstContactAndDetailsOpenTheValuesThatATapCopies() = runComposeUiTest {
        val social = FakeSocialRepository().apply { profiles = mapOf(P.ISU to P.studentProfile(RelationshipState.FRIENDS)) }
        val contacts = listOf(
            PersonContact(ContactKind.EMAIL, "email", "student@example.test", "mailto:student@example.test"),
            PersonContact(ContactKind.TELEGRAM, "telegram", "@student", "https://t.me/student"),
        )
        val viewModel = viewModel(social = social, person = P.student.copy(contacts = contacts))
        val opened = mutableListOf<String>()
        setRoute(
            viewModel,
            UserProfileExits(
                onContact = { opened += "contact:$it" },
                onCopyContact = { opened += "copy:$it" },
                onService = { opened += "service:$it" },
            ),
        )
        waitUntil { content(viewModel)?.social != null }

        // `Написать` is the filled first button of a friend and writes to Telegram, not to the first contact listed.
        onNodeWithTag(UserProfileTestTags.PRIMARY).assertTextEquals("Написать").performClick()
        onNodeWithTag("user_profile_link_mail").performClick()
        onNodeWithTag("user_profile_service_my_itmo").performClick()
        // Nothing but the contacts to tell: they are shown outright as lines that copy.
        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).assertDoesNotExist()
        onNodeWithText("Telegram: @student").performClick()

        assertEquals(
            listOf(
                "contact:https://t.me/student",
                "contact:mailto:student@example.test",
                "service:https://my.itmo.ru/persons/${P.ISU}",
                "copy:@student",
            ),
            opened,
        )
        assertEquals(emptyList<String>(), social.actions)
    }

    @Test
    fun detailsAndContactsOpenThroughTheViewModel() = runComposeUiTest {
        val contacts = listOf(
            PersonContact(ContactKind.EMAIL, "email", "teacher@example.test", "mailto:teacher@example.test"),
            PersonContact(ContactKind.PHONE, "phone", "+7 812 000-00-00", "tel:+78120000000"),
            PersonContact(ContactKind.TELEGRAM, "telegram", "@teacher", "https://t.me/teacher"),
        )
        val rooms = P.teacher.rooms + PersonRoom("406", "Кронверкский пр., 49")
        val viewModel = viewModel(person = P.teacher.copy(rooms = rooms, contacts = contacts))
        setRoute(viewModel)
        waitUntil { content(viewModel) != null }

        // The second room waits behind `Подробнее`; of three contacts Telegram shows, then `Ещё 2 контакта`.
        onNodeWithText("Telegram: @teacher").assertExists()
        onNodeWithText("Почта: teacher@example.test").assertDoesNotExist()
        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).performClick()
        waitUntil { content(viewModel)?.detailsExpanded == true }
        scrollTo(UserProfileTestTags.MORE_CONTACTS)
        onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).assertTextEquals("Ещё 2 контакта").performClick()
        waitUntil { content(viewModel)?.contactLines?.expanded == true }
        onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).assertDoesNotExist()
        scrollTo(UserProfileTestTags.DETAILS_TOGGLE)
        onNodeWithText("Почта: teacher@example.test").assertExists()
        onNodeWithText("Телефон: +7 812 000-00-00").assertExists()
    }

    private fun ComposeUiTest.setRoute(viewModel: UserProfileViewModel, exits: UserProfileExits = UserProfileExits()) {
        setContent { ItmoTheme { UserProfileRoute(exits, viewModel = viewModel) } }
    }

    private fun ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag(UserProfileTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    private fun content(viewModel: UserProfileViewModel) = viewModel.uiState.value as? UserProfileUiState.Content

    private fun viewModel(
        social: FakeSocialRepository = FakeSocialRepository(),
        reviews: FakeTeacherReviewsRepository = FakeTeacherReviewsRepository(),
        person: Person = if (social.profiles.isEmpty()) P.teacher else P.student,
    ): UserProfileViewModel {
        val people = FakePersonRepository().apply {
            this.people = mapOf(P.ISU to AppResult.Success(person))
        }
        return UserProfileViewModel(
            SavedStateHandle(mapOf(UserScreenArgs.ISU to P.ISU)),
            social,
            people,
            reviews,
            object : CurrentUserProvider {
                override suspend fun getCurrentUser() = CurrentUser(VIEWER, "Я", null)
            },
            P.noLessons,
        )
    }

    private companion object {
        const val VIEWER = 1
    }
}

