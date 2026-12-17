package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormSamples
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RequestFormScreenTest {

    @Test
    fun everyStateKeepsTouchTargets() = runComposeUiTest {
        var state by mutableStateOf(RequestFormSamples.editing)
        setContent { ItmoTheme { RequestFormScreen(state, RequestFormActions()) } }

        for (value in listOf(
            RequestFormSamples.editingProblems, RequestFormSamples.confirming, RequestFormSamples.sending,
            RequestFormSamples.refused, RequestFormSamples.filed, RequestFormSamples.notInList, RequestFormSamples.unknown,
            RequestFormSamples.closed, RequestFormSamples.onWebsite, RequestFormSamples.loading,
        )) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun aChoiceOpensItsOptionsAndAPickReachesTheViewModel() = runComposeUiTest {
        val picked = mutableListOf<Pair<Long, String>>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.editing, RequestFormActions(onSelect = { id, option -> picked += id to option })) } }

        onNodeWithText("Язык справки *", useUnmergedTree = true).performClick()
        onNodeWithText("Английский").performClick()

        assertEquals(listOf(1L to "2"), picked)
    }

    @Test
    fun aMultipleChoiceReportsEveryCheckedOptionOnDone() = runComposeUiTest {
        val picked = mutableListOf<Pair<Long, List<String>>>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.editing, RequestFormActions(onChoices = { id, ids -> picked += id to ids })) } }

        onNodeWithText("Куда предоставляется *", useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText("В визовый центр").performClick()
        onNodeWithText("Готово").performClick()

        assertEquals(listOf(3L to listOf("1", "3", "4")), picked)
    }

    @Test
    fun theConfirmationRepeatsTheValuesAndSendsOnATap() = runComposeUiTest {
        var sends = 0
        var edits = 0
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.confirming, RequestFormActions(onSend = { sends++ }, onEdit = { edits++ })) } }

        onNodeWithText("Проверьте заявку").assertExists()
        onNodeWithText("В банк, По месту требования", useUnmergedTree = true).performScrollTo().assertExists()
        assertEquals(7, onAllNodesWithTag(RequestFormTestTags.CONFIRM_ROW).fetchSemanticsNodes().size)
        onNodeWithTag(RequestFormTestTags.SEND).performScrollTo().performClick()
        onNodeWithTag(RequestFormTestTags.EDIT).performClick()

        assertEquals(1, sends)
        assertEquals(1, edits)
    }

    @Test
    fun aFormFiledOnTheWebsiteOpensMyItmo() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.onWebsite, RequestFormActions(onOpen = { opened += it })) } }

        onNodeWithText("Открыть My ITMO").performClick()

        assertEquals(listOf<AppRoute>(AppRoutes.ItmoWeb.myItmo("/requests/new/2966")), opened)
    }

    @Test
    fun theListOffersANewRequestInTheHeaderAndWhenEmpty() = runComposeUiTest {
        var news = 0
        var state by mutableStateOf(RequestsSamples.list)
        setContent { ItmoTheme { RequestsScreen(state, RequestsActions(onNew = { news++ })) } }

        onNodeWithContentDescription("Новая заявка").performClick()
        state = RequestsSamples.empty
        waitForIdle()
        onNodeWithText("Новая заявка").performClick()

        assertEquals(2, news)
    }

    @Test
    fun theCatalogOpensTheRowsRoute() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent { ItmoTheme { RequestCatalogScreen(RequestFormSamples.catalog, RequestCatalogActions(onOpen = { opened += it })) } }

        onNodeWithText("Справка об обучении").performClick()
        onNodeWithText("Материальная помощь").performScrollTo().performClick()

        assertEquals(5, onAllNodesWithTag(RequestCatalogTestTags.ROW).fetchSemanticsNodes().size)
        assertEquals(2, onAllNodesWithTag(RequestCatalogTestTags.WEBSITE_ROW).fetchSemanticsNodes().size)
        assertEquals(listOf<AppRoute>(AppRoutes.RequestForm(2846), AppRoutes.ItmoWeb.myItmo("/requests/new/9002")), opened)
    }

    @Test
    fun aCategoryHeaderIsAHeadingThatSaysItsCountAndStateAndTogglesItsGroup() = runComposeUiTest {
        val toggled = mutableListOf<String>()
        setContent { ItmoTheme { RequestCatalogScreen(RequestFormSamples.catalogLongExpanded, RequestCatalogActions(onToggleGroup = { toggled += it })) } }

        val documents = onNodeWithContentDescription("Заказ документов, 17 заявок")
        documents.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        documents.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "свёрнуто"))
        documents.performClick()
        val health = onNodeWithContentDescription("Здоровье, 11 заявок").performScrollTo()
        health.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "развёрнуто"))
        health.performClick()

        assertEquals(listOf("Заказ документов", "Здоровье"), toggled)
        assertEquals(16, onAllNodesWithTag(RequestCatalogTestTags.GROUP).fetchSemanticsNodes().size)
        assertTouchTargets()
    }

    @Test
    fun theSearchFieldReportsTheQueryAndShowsWhatItFinds() = runComposeUiTest {
        val queries = mutableListOf<String>()
        var state by mutableStateOf(RequestFormSamples.catalogLong)
        setContent { ItmoTheme { RequestCatalogScreen(state, RequestCatalogActions(onQueryChange = { queries += it })) } }

        onNode(hasSetTextAction()).performTextInput("справк")
        assertEquals(listOf("справк"), queries)

        state = RequestFormSamples.catalogSearch
        waitForIdle()
        assertEquals(0, onAllNodesWithTag(RequestCatalogTestTags.GROUP).fetchSemanticsNodes().size)
        onNodeWithText("Справка-вызов").assertExists()

        state = RequestFormSamples.catalogNothingFound
        waitForIdle()
        onNodeWithText("Ничего не найдено").assertExists()
    }

    @Test
    fun noSearchFieldWithoutAList() = runComposeUiTest {
        setContent { ItmoTheme { RequestCatalogScreen(RequestFormSamples.catalogFailed, RequestCatalogActions()) } }

        onNodeWithTag(RequestCatalogTestTags.SEARCH).assertDoesNotExist()
    }
}
