package dev.alllexey.itmowidgets.feature.social.ui.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.social.presentation.CardAction
import dev.alllexey.itmowidgets.feature.social.presentation.UserProfileUiState
import dev.alllexey.itmowidgets.feature.social.ui.preview.SocialSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class UserProfileScreenTest {

    @Test
    fun pullingTheVisibleCardAsksForFreshDirectoryData() = runComposeUiTest {
        var pulls = 0
        setContent {
            ItmoTheme {
                UserProfileScreen(SocialSamples.card("app", "none"), UserProfileActions(onRefresh = { pulls++ }))
            }
        }

        onNodeWithTag(UserProfileTestTags.LIST).performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(1, pulls)
    }

    @Test
    fun theTwoButtonsFollowWhoThePersonIsAndSayTheirFullAction() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "none"))
        val tapped = mutableListOf<CardAction>()
        setContent { ItmoTheme { UserProfileScreen(state, UserProfileActions(onAction = { tapped += it })) } }

        // The short label on the button to what a screen reader says of it.
        val cases = listOf(
            SocialSamples.card("app", "none") to listOf("В друзья" to "Добавить в друзья", "Написать" to "Написать: Telegram"),
            SocialSamples.card("app", "friend") to listOf("Написать" to "Написать: Telegram", "В друзьях" to "В друзьях"),
            SocialSamples.outgoingCard to listOf("Написать" to "Написать: Telegram", "Отменить заявку" to "Отменить заявку"),
            SocialSamples.incomingCard to listOf("Принять" to "Принять заявку", "Отклонить" to "Отклонить"),
            SocialSamples.card("noapp") to listOf("Пригласить в" to "Пригласить в ITMO.Widgets"),
            SocialSamples.card("teacher", teaches = "no") to listOf("Написать" to "Написать: Почта"),
            SocialSamples.card("teacher", teaches = "yes") to listOf("Написать отзыв" to "Написать отзыв", "Написать" to "Написать: Почта"),
            SocialSamples.card("both", "none", "yes") to listOf("Написать отзыв" to "Написать отзыв", "В друзья" to "Добавить в друзья"),
            SocialSamples.card("both", "friend", "yes") to listOf("Написать отзыв" to "Написать отзыв", "В друзьях" to "В друзьях"),
            SocialSamples.ownCard to emptyList(),
        )
        for ((value, labels) in cases) {
            state = value
            waitForIdle()
            assertTouchTargets(except = denseContactLines)
            val tags = listOf(UserProfileTestTags.PRIMARY, UserProfileTestTags.SECONDARY)
            tags.forEachIndexed { index, tag ->
                val label = labels.getOrNull(index)
                val button = onNodeWithTag(tag)
                if (label == null) {
                    button.assertDoesNotExist()
                } else {
                    button.assertTextEquals(label.first).assertContentDescriptionEquals(label.second)
                }
            }
        }
        // The friendship as a button says what a tap does.
        state = SocialSamples.card("app", "friend")
        waitForIdle()
        val click = onNodeWithTag(UserProfileTestTags.SECONDARY).fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Удалить из друзей", click.label)
        onNodeWithTag(UserProfileTestTags.PRIMARY).performClick()
        onNodeWithTag(UserProfileTestTags.SECONDARY).performClick()

        state = SocialSamples.incomingCard
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.PRIMARY).performClick()
        onNodeWithTag(UserProfileTestTags.SECONDARY).performClick()
        assertEquals(
            listOf(CardAction.WRITE, CardAction.FRIENDS, CardAction.ACCEPT_REQUEST, CardAction.REJECT_REQUEST),
            tapped,
        )
    }

    @Test
    fun theButtonsAre36DpToTheEyeInside48DpTargetsAndShareTheWidthInHalves() = runComposeUiTest {
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.card("app", "none"), UserProfileActions()) } }

        val first = onNodeWithTag(UserProfileTestTags.PRIMARY).getUnclippedBoundsInRoot()
        val second = onNodeWithTag(UserProfileTestTags.SECONDARY).getUnclippedBoundsInRoot()
        assertEquals(48.dp, first.height)
        assertEquals(first.top, second.top)
        assertEquals(first.width, second.width)
        assertEquals(8.dp, second.left - first.right)
        assertTouchTargets(except = denseContactLines)
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp")
    fun theButtonsStackWhenALabelDoesNotFitItsHalfAndNoLabelIsCut() = runComposeUiTest {
        val teacher = SocialSamples.card("both", "none", "yes") as UserProfileUiState.Content
        val state = teacher.copy(actions = listOf(CardAction.WRITE_REVIEW, CardAction.INVITE))
        var tapped: CardAction? = null
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.5f)) {
                ItmoTheme { UserProfileScreen(state, UserProfileActions(onAction = { tapped = it })) }
            }
        }

        val review = onNodeWithTag(UserProfileTestTags.PRIMARY)
        val invite = onNodeWithTag(UserProfileTestTags.SECONDARY)
        assertTrue(invite.getUnclippedBoundsInRoot().top >= review.getUnclippedBoundsInRoot().bottom)
        assertEquals(review.getUnclippedBoundsInRoot().width, invite.getUnclippedBoundsInRoot().width)
        for (text in listOf("Пригласить в", "Написать отзыв")) {
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            assertEquals(1, layout.lineCount)
            assertEquals(layout.layoutInput.text.length, layout.getLineEnd(0, visibleEnd = true))
            assertTrue(layout.getLineRight(0) <= layout.size.width)
        }
        assertTouchTargets(except = denseContactLines)
        invite.assertContentDescriptionEquals("Пригласить в ITMO.Widgets").performClick()
        assertEquals(CardAction.INVITE, tapped)
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp")
    fun aLongNameWrapsInTheHeaderAndTheShortButtonsStayInOneRowOnANarrowScreen() = runComposeUiTest {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                ItmoTheme { UserProfileScreen(SocialSamples.longNameCard, UserProfileActions()) }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText("Константинопольская-Преображенская Александра").fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val name = layouts.single()
        assertTrue(name.lineCount > 1)
        assertFalse(name.hasVisualOverflow)
        val first = onNodeWithTag(UserProfileTestTags.PRIMARY).getUnclippedBoundsInRoot()
        val second = onNodeWithTag(UserProfileTestTags.SECONDARY).getUnclippedBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTouchTargets(except = denseContactLines)
    }

    @Test
    fun anActionInFlightDisablesTheButtons() = runComposeUiTest {
        val busy = (SocialSamples.incomingCard as UserProfileUiState.Content).copy(busy = true)
        setContent { ItmoTheme { UserProfileScreen(busy, UserProfileActions()) } }

        onNodeWithTag(UserProfileTestTags.PRIMARY).assertIsNotEnabled()
        onNodeWithTag(UserProfileTestTags.SECONDARY).assertIsNotEnabled()
    }

    @Test
    fun onlyTheRowsBackendOpensLeadOn() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "none"))
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                UserProfileScreen(
                    state,
                    UserProfileActions(
                        onSchedule = { calls += "schedule" },
                        onSport = { calls += "sport" },
                        onFriends = { calls += "friends" },
                    ),
                )
            }
        }

        val rows = listOf(UserProfileTestTags.SCHEDULE, UserProfileTestTags.SPORT, UserProfileTestTags.FRIENDS)
        rows.forEach { onNodeWithTag(it).assertDoesNotExist() }
        onNodeWithTag(UserProfileTestTags.OPENS).assertDoesNotExist()
        // Someone else's hidden data is simply absent: no hint, no lock. A friend is removed by `В друзьях`.
        onNodeWithText("Обычно открывается после добавления в друзья").assertDoesNotExist()

        state = SocialSamples.card("app", "friend")
        waitForIdle()
        for (tag in rows) {
            scrollTo(tag)
            onNodeWithTag(tag).performClick()
        }
        assertEquals(listOf("schedule", "sport", "friends"), calls)
        onNodeWithText("Удалить из друзей").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+h1600dp")
    fun theFriendsRowSaysHowManyFriendsThePersonHasAndHowManyAreShared() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "friend"))
        setContent { ItmoTheme { UserProfileScreen(state, UserProfileActions()) } }

        // The count at the end, the shared ones as the quiet line under the title.
        val row = onNodeWithTag(UserProfileTestTags.FRIENDS)
        row.assertTextEquals("Друзья", "3 общих", "12")
        val title = onNodeWithText("Друзья", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val shared = onNodeWithText("3 общих", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val count = onNodeWithText("12", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(shared.top >= title.bottom, "the shared friends are a second line")
        assertTrue(count.left >= title.right && count.left >= shared.right, "the count is at the row's end")
        assertTouchTargets(except = denseContactLines)

        // Friends of their own, none shared: the count alone.
        state = SocialSamples.card("both", "friend", "yes")
        waitForIdle()
        scrollTo(UserProfileTestTags.FRIENDS)
        onNodeWithTag(UserProfileTestTags.FRIENDS).assertTextEquals("Друзья", "5")

        // The own card counts the viewer's friends and never says "shared".
        state = SocialSamples.ownCard
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.FRIENDS).assertTextEquals("Друзья", "7")

        // Without the person's list the row is what it was: no numbers.
        state = (SocialSamples.card("app", "friend") as UserProfileUiState.Content).copy(friendCount = null, mutualFriends = null)
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.FRIENDS).assertTextEquals("Друзья")
    }

    @Test
    @Config(qualifiers = "+h3000dp")
    fun theLessonNowIsTheFirstFactAndTheTeachersTimetableLeadsTheRowsOfWhoTeachesTheViewer() = runComposeUiTest {
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.card("both", "friend", "yes"), UserProfileActions()) } }

        // A screen tall enough for the whole card, so every block is composed.
        val header = onNodeWithTag(UserProfileTestTags.HERO).getUnclippedBoundsInRoot()
        val buttons = onNodeWithTag(UserProfileTestTags.PRIMARY).getUnclippedBoundsInRoot()
        val links = onNodeWithTag(ProfileLinkTestTags.ROW).getUnclippedBoundsInRoot()
        val facts = onNodeWithTag(UserProfileTestTags.FACTS).getUnclippedBoundsInRoot()
        val now = onNodeWithTag(UserProfileTestTags.NOW, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(buttons.top >= header.bottom)
        assertTrue(links.top >= buttons.bottom)
        assertTrue(facts.top >= links.bottom)
        // The lesson now is a plain first line of the facts, with the subject and the building under it.
        onNodeWithText("Сейчас: ауд. 2337, до 13:10", useUnmergedTree = true).assertExists()
        onNodeWithText("Алгоритмы, практика у M3207", useUnmergedTree = true).assertExists()
        onNodeWithText("Кронверкский пр., 49", useUnmergedTree = true).assertExists()
        onNodeWithText("Ведёт у вас: Алгоритмы", useUnmergedTree = true).assertExists()
        assertTrue(now.top < onNodeWithText("Ведёт у вас: Алгоритмы", useUnmergedTree = true).getUnclippedBoundsInRoot().top)
        assertTrue(now.top - facts.top < 24.dp)
        val timetable = onNodeWithTag(UserProfileTestTags.TEACHER_SCHEDULE).getUnclippedBoundsInRoot()
        assertTrue(timetable.top >= facts.bottom)
        assertTrue(timetable.top < onNodeWithTag(UserProfileTestTags.SCHEDULE).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun aTeacherCardOpensTheTeacherTimetable() = runComposeUiTest {
        var opened = 0
        setContent {
            ItmoTheme {
                UserProfileScreen(SocialSamples.card("teacher", teaches = "no"), UserProfileActions(onTeacherSchedule = { opened++ }))
            }
        }

        scrollTo(UserProfileTestTags.TEACHER_SCHEDULE)
        onNodeWithTag(UserProfileTestTags.TEACHER_SCHEDULE).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theStatesOfferRetryOnlyForAFailureAndShareOnlyForACard() = runComposeUiTest {
        var state: UserProfileUiState by mutableStateOf(UserProfileUiState.Loading)
        var retries = 0
        var shares = 0
        setContent {
            ItmoTheme { UserProfileScreen(state, UserProfileActions(onRetry = { retries++ }, onShare = { shares++ })) }
        }

        onNodeWithTag(UserProfileTestTags.LOADING).assertExists()
        onNodeWithTag(UserProfileTestTags.SHARE).assertDoesNotExist()

        state = SocialSamples.notFound
        waitForIdle()
        onNodeWithText("Профиль не найден").assertExists()
        onNodeWithText("Повторить").assertDoesNotExist()

        state = SocialSamples.failed
        waitForIdle()
        onNodeWithText("Повторить").performClick()

        state = SocialSamples.card()
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.SHARE).performClick()
        assertEquals(1, retries)
        assertEquals(1, shares)
    }

    @Test
    fun theIsuLineCopiesTheNumber() = runComposeUiTest {
        val copied = mutableListOf<Int>()
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.card(), UserProfileActions(onCopyIsu = { copied += it })) } }

        onNodeWithTag(UserProfileTestTags.ISU).performClick()

        assertEquals(listOf(288104), copied)
    }

    @Test
    fun theIconRowIsCentredUnderTheButtonsAndOpensTheServicesAndTheContacts() = runComposeUiTest {
        val opened = mutableListOf<String>()
        setContent {
            ItmoTheme {
                UserProfileScreen(
                    SocialSamples.card(),
                    UserProfileActions(onService = { opened += "service:$it" }, onContact = { opened += "contact:$it" }),
                )
            }
        }

        val row = onNodeWithTag(ProfileLinkTestTags.ROW).getUnclippedBoundsInRoot()
        assertTrue(row.top >= onNodeWithTag(UserProfileTestTags.PRIMARY).getUnclippedBoundsInRoot().bottom)
        assertTrue(row.bottom <= onNodeWithTag(UserProfileTestTags.FACTS).getUnclippedBoundsInRoot().top)
        // My ITMO and ISU first, then Telegram, VK and the mail; the contact without a destination has no icon.
        val icons = listOf(
            "user_profile_service_my_itmo" to "Профиль в My ITMO",
            "user_profile_service_isu" to "Профиль в ИСУ",
            "user_profile_link_brand_telegram" to "Telegram, @tkarimov",
            "user_profile_link_brand_vk" to "ВКонтакте, @tkarimov",
            "user_profile_link_mail" to "Почта, karimov@niuitmo.ru",
        )
        val bounds = icons.map { (tag, label) ->
            onNodeWithTag(tag).assertContentDescriptionEquals(label).performClick()
            onNodeWithTag(tag).getUnclippedBoundsInRoot()
        }
        bounds.forEach { assertEquals(48.dp, it.width); assertEquals(48.dp, it.height) }
        bounds.zipWithNext { left, right -> assertTrue(right.left >= left.right) }
        // Centred: the same room before the first icon and after the last one.
        assertEquals(bounds.first().left - row.left, row.right - bounds.last().right)
        assertTrue(bounds.first().left - row.left > 0.dp)
        assertTouchTargets(except = denseContactLines)

        assertEquals(
            listOf(
                "service:https://my.itmo.ru/persons/288104",
                "service:https://isu.ifmo.ru/person/288104",
                "contact:https://t.me/tkarimov",
                "contact:https://vk.com/tkarimov",
                "contact:mailto:karimov@niuitmo.ru",
            ),
            opened,
        )
    }

    @Test
    fun aLongPressOnAContactIconCopiesItsValueAndAServiceHasNothingToCopy() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val copied = mutableListOf<String>()
        setContent {
            ItmoTheme {
                UserProfileScreen(
                    SocialSamples.card(),
                    UserProfileActions(onContact = { opened += it }, onService = { opened += it }, onCopyContact = { copied += it }),
                )
            }
        }

        onNodeWithTag("user_profile_link_mail").performTouchInput { longClick() }
        onNodeWithTag("user_profile_service_isu").performTouchInput { longClick() }

        // A service has no second action: its long press is a plain press.
        assertEquals(listOf("karimov@niuitmo.ru"), copied)
        assertEquals(listOf("https://isu.ifmo.ru/person/288104"), opened)
        val action = onNodeWithTag("user_profile_link_mail").fetchSemanticsNode().config[SemanticsActions.OnLongClick]
        assertEquals("Скопировать", action.label)
        assertFalse(SemanticsActions.OnLongClick in onNodeWithTag("user_profile_service_isu").fetchSemanticsNode().config)
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp")
    fun theRowWrapsWhenTheIconsDoNotFitOneLine() = runComposeUiTest {
        val card = SocialSamples.card() as UserProfileUiState.Content
        val contact = card.contacts.first { it.url != null }
        // Two services and four contacts: five icons fit 288 dp, the sixth starts a second line.
        setContent {
            ItmoTheme { UserProfileScreen(card.copy(contacts = List(4) { contact }), UserProfileActions()) }
        }

        val row = onNodeWithTag(ProfileLinkTestTags.ROW).getUnclippedBoundsInRoot()
        assertEquals(96.dp, row.height)
        assertTouchTargets(except = denseContactLines)
    }

    @Test
    fun threeOrMoreContactsShowTheFirstAndARowOpensTheRestAsTextThatATapCopies() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "friend") as UserProfileUiState.Content)
        val copied = mutableListOf<String>()
        val opened = mutableListOf<String>()
        setContent {
            ItmoTheme {
                UserProfileScreen(
                    state,
                    UserProfileActions(
                        onMoreContacts = { state = state.copy(contactLines = state.contactLines.copy(expanded = true)) },
                        onCopyContact = { copied += it },
                        onContact = { opened += it },
                    ),
                )
            }
        }

        // The fact, then the first of the four contacts by the card's order and the row that opens the other three.
        onNodeWithText("День рождения 8 декабря", useUnmergedTree = true).assertExists()
        onNodeWithText("Telegram: @tkarimov").assertExists()
        onNodeWithText("ВКонтакте: @tkarimov").assertDoesNotExist()
        onNodeWithText("Почта: karimov@niuitmo.ru").assertDoesNotExist()
        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).assertDoesNotExist()
        assertTouchTargets(except = denseContactLines)
        val more = onNodeWithTag(UserProfileTestTags.MORE_CONTACTS)
        more.assertTextEquals("Ещё 3 контакта")
        assertEquals(Role.Button, more.fetchSemanticsNode().config[SemanticsProperties.Role])

        more.performClick()
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).assertDoesNotExist()
        // Every value My ITMO gave is there as text, Telegram, VK, mail, then the plain one, and a tap copies it
        // without opening anything.
        val lines = listOf(
            "Telegram: @tkarimov" to "@tkarimov",
            "ВКонтакте: @tkarimov" to "@tkarimov",
            "Почта: karimov@niuitmo.ru" to "karimov@niuitmo.ru",
            "Другое: Староста потока" to "Староста потока",
        )
        val tops = lines.map { (line, _) ->
            onNodeWithTag(UserProfileTestTags.LIST).performScrollToNode(hasText(line))
            val node = onNodeWithText(line)
            assertEquals("Скопировать", node.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
            node.performClick()
            node.fetchSemanticsNode().positionInRoot.y
        }
        assertEquals(tops.sorted(), tops)
        assertEquals(lines.map { it.second }, copied)
        assertEquals(emptyList(), opened)
    }

    @Test
    fun oneOrTwoContactsShowOutrightWithoutTheRow() = runComposeUiTest {
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.longNameCard, UserProfileActions()) } }

        onNodeWithText("Telegram: @alexandra_kp").assertExists()
        onNodeWithText("Почта: 311207@niuitmo.ru").assertExists()
        onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+h1600dp")
    fun detailsOpenTheRestOfTheFactsAboveTheContacts() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("teacher", teaches = "yes") as UserProfileUiState.Content)
        setContent {
            ItmoTheme {
                UserProfileScreen(
                    state,
                    UserProfileActions(onToggleDetails = { state = state.copy(detailsExpanded = !state.detailsExpanded) }),
                )
            }
        }

        // The two contacts show outright; the earlier term waits behind `Подробнее`.
        val earlier = "Было у вас осенью 2025: Информатика"
        onNodeWithText("Почта: ershov@itmo.ru").assertExists()
        onNodeWithText(earlier, useUnmergedTree = true).assertDoesNotExist()
        val toggle = onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE)
        toggle.assertTextEquals("Подробнее")
        assertEquals("свёрнуто", toggle.fetchSemanticsNode().config[SemanticsProperties.StateDescription])

        toggle.performClick()
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).assertTextEquals("Свернуть")
        assertEquals(
            "развёрнуто",
            onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        // The rest of the facts comes before the contacts, which close the list.
        val rest = onNodeWithText(earlier, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val mail = onNodeWithText("Почта: ershov@itmo.ru", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(rest.bottom <= mail.top)

        // `Свернуть` follows the last line at the same gap and keeps a full target.
        val gap = 8.dp
        val last = onNodeWithText("Телефон: +7 (812) 480-00-00", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val toggleText = onNodeWithText("Свернуть", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(toggleText.top - last.bottom <= gap + 1.dp, "no empty band above the toggle: ${toggleText.top - last.bottom}")
        assertTrue(toggleText.top >= last.bottom)
        val node = onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).fetchSemanticsNode()
        assertTrue(with(node.layoutInfo.density) { node.layoutInfo.height.toDp() } >= 48.dp)

        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).performClick()
        waitForIdle()
        onNodeWithText(earlier, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+h1600dp")
    fun contactLinesAndTheRowThatOpensThemAreAsDenseAsTheOtherFacts() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "friend"))
        setContent { ItmoTheme { UserProfileScreen(state, UserProfileActions()) } }

        val gap = 8.dp
        // Collapsed: the fact, the first contact and `Ещё 3 контакта`, one line height and one gap apart, the row in
        // line with the contact's text.
        val collapsed = listOf("День рождения 8 декабря", "Telegram: @tkarimov", "Ещё 3 контакта")
            .map { onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot() }
        val line = collapsed.first().height
        collapsed.forEach { assertEquals(line, it.height) }
        collapsed.zipWithNext { above, below -> assertDpEquals(gap, below.top - above.bottom) }
        assertDpEquals(collapsed[1].left, collapsed[2].left)
        val more = onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).fetchSemanticsNode()
        assertDpEquals(line + gap, with(more.layoutInfo.density) { more.layoutInfo.height.toDp() })

        state = SocialSamples.friendCardContacts
        waitForIdle()
        val texts = listOf(
            "День рождения 8 декабря", "Telegram: @tkarimov", "ВКонтакте: @tkarimov", "Почта: karimov@niuitmo.ru",
            "Другое: Староста потока",
        ).map { onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot() }
        // One line height and one gap for the plain fact and for every contact.
        texts.forEach { assertEquals(line, it.height) }
        texts.zipWithNext { above, below -> assertDpEquals(gap, below.top - above.bottom) }
        texts.zipWithNext { above, below -> assertDpEquals(above.left, below.left) }

        // Each contact is one button; its target is the line and half a gap on each side, so neighbours touch and
        // do not overlap. Below 48 dp on purpose.
        val targets = onAllNodesWithTag(UserProfileTestTags.CONTACT).fetchSemanticsNodes()
        assertEquals(4, targets.size)
        val density = targets.first().layoutInfo.density
        val heights = targets.map { with(density) { it.layoutInfo.height.toDp() } }
        heights.forEach { assertDpEquals(line + gap, it) }
        targets.forEach { node ->
            assertEquals(Role.Button, node.config[SemanticsProperties.Role])
            assertEquals("Скопировать", node.config[SemanticsActions.OnClick].label)
        }
        val tops = targets.map { it.positionInRoot.y }
        tops.zipWithNext { above, below -> assertEquals(with(density) { (line + gap).toPx() }, below - above, 1f) }
    }

    /**
     * The contact lines of the facts and `Ещё 3 контакта` among them are buttons as dense as plain facts, below
     * 48 dp on purpose.
     */
    private val denseContactLines = hasTestTag(UserProfileTestTags.CONTACT) or hasTestTag(UserProfileTestTags.MORE_CONTACTS)

    private fun assertDpEquals(expected: Dp, actual: Dp) =
        assertTrue((expected - actual).value.let { it > -0.5f && it < 0.5f }, "expected $expected, got $actual")

    @Test
    fun aCardWithOnlyContactsShowsThemOutrightAndOneWithoutFactsHasNoCard() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "none"))
        setContent { ItmoTheme { UserProfileScreen(state, UserProfileActions()) } }

        onNodeWithText("Telegram: @tkarimov").assertExists()
        onNodeWithTag(UserProfileTestTags.MORE_CONTACTS).assertTextEquals("Ещё 3 контакта")
        onNodeWithTag(UserProfileTestTags.DETAILS_TOGGLE).assertDoesNotExist()

        state = SocialSamples.card("noapp")
        waitForIdle()
        onNodeWithTag(UserProfileTestTags.FACTS).assertDoesNotExist()
        onNodeWithTag(ProfileLinkTestTags.ROW).assertExists()
    }

    @Test
    fun theHeaderIsAtTheLeadingSideWithTheGroupLineAndTheOwnCardSaysSo() = runComposeUiTest {
        var state by mutableStateOf(SocialSamples.card("app", "friend"))
        setContent { ItmoTheme { UserProfileScreen(state, UserProfileActions()) } }

        val header = onNodeWithTag(UserProfileTestTags.HERO).getUnclippedBoundsInRoot()
        val name = onNodeWithText("Каримов Тимур").getUnclippedBoundsInRoot()
        // A 64 dp avatar, a 12 dp gap, then the name: nothing is centred.
        assertEquals(64.dp + 12.dp, name.left - header.left)
        onNodeWithText("M3206, 2 курс, ФИТиП").assertExists()
        onNodeWithText("это вы").assertDoesNotExist()
        onNode(isHeading()).assertTextEquals("Каримов Тимур")

        state = SocialSamples.card("teacher", teaches = "no")
        waitForIdle()
        onNodeWithText("Доцент, ПИиКТ").assertExists()

        // The own card has no mark: the name and photo already say whose it is.
        state = SocialSamples.ownCard
        waitForIdle()
        onNodeWithText("это вы").assertDoesNotExist()
    }

    @Test
    fun aTeachersReviewsFollowTheirFactsAndRows() = runComposeUiTest {
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.card("teacher"), UserProfileActions()) } }

        onNodeWithText("ауд. 1410, Кронверкский пр., 49", useUnmergedTree = true).assertExists()
        // No filled card for the lesson now and no section headings above the facts.
        onNodeWithText("Где найти", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Контакты", useUnmergedTree = true).assertDoesNotExist()
        scrollTo(UserProfileTestTags.REVIEWS)
        onNodeWithTag(UserProfileTestTags.REVIEWS).assertExists()
    }

    @Test
    @Config(qualifiers = "+h3000dp")
    fun aTeachersFactsAndRowsComeBeforeTheirReviews() = runComposeUiTest {
        setContent { ItmoTheme { UserProfileScreen(SocialSamples.card("teacher"), UserProfileActions()) } }

        // A screen tall enough for the whole card, so everything is composed at once.
        val reviews = onNodeWithTag(UserProfileTestTags.REVIEWS).getUnclippedBoundsInRoot()
        assertTrue(onNodeWithTag(UserProfileTestTags.FACTS).getUnclippedBoundsInRoot().bottom <= reviews.top)
        assertTrue(onNodeWithTag(UserProfileTestTags.TEACHER_SCHEDULE).getUnclippedBoundsInRoot().bottom <= reviews.top)
    }

    private fun ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag(UserProfileTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }
}
