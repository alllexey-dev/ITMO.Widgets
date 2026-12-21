package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFieldKey
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFileStatus
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormSamples
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormUiState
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
            RequestFormSamples.editingFiles, RequestFormSamples.editingBlocks, RequestFormSamples.searchPicker,
            RequestFormSamples.statusOnWebsite,
        )) {
            state = value
            waitForIdle()
            assertTouchTargets()
        }
    }

    @Test
    fun aChoiceOpensItsOptionsAndAPickReachesTheViewModel() = runComposeUiTest {
        val picked = mutableListOf<Pair<RequestFieldKey, List<String>>>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.editing, RequestFormActions(onChoices = { key, ids -> picked += key to ids })) } }

        onNodeWithText("Язык справки *", useUnmergedTree = true).performClick()
        onNodeWithText("Английский").performClick()

        assertEquals(listOf(RequestFieldKey(1) to listOf("2")), picked)
    }

    @Test
    fun aMultipleChoiceReportsEveryCheckedOptionOnDone() = runComposeUiTest {
        val picked = mutableListOf<Pair<RequestFieldKey, List<String>>>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.editing, RequestFormActions(onChoices = { id, ids -> picked += id to ids })) } }

        onNodeWithText("Куда предоставляется *", useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText("В визовый центр").performClick()
        onNodeWithText("Готово").performClick()

        assertEquals(listOf(RequestFieldKey(3) to listOf("1", "3", "4")), picked)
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
    fun aRestoredEnrollmentChangeOffersOnlyTheOfficialPage() = runComposeUiTest {
        val opened = mutableListOf<AppRoute>()
        setContent { ItmoTheme { RequestFormScreen(RequestFormSamples.statusOnWebsite, RequestFormActions(onOpen = { opened += it })) } }
        onNodeWithText("Отправить").assertDoesNotExist()
        onNodeWithText("Далее").assertDoesNotExist()
        onNodeWithText("Открыть My ITMO").performClick()
        assertEquals(listOf<AppRoute>(AppRoutes.ItmoWeb.myItmo("/requests/new/2626")), opened)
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
        onNodeWithText("Доступ к облачному хранилищу университета").performScrollTo().performClick()

        // This fixture has seven ordinary v1 forms and two website-only v2 forms.
        assertEquals(7, onAllNodesWithTag(RequestCatalogTestTags.ROW).fetchSemanticsNodes().size)
        assertEquals(2, onAllNodesWithTag(RequestCatalogTestTags.WEBSITE_ROW).fetchSemanticsNodes().size)
        assertEquals(
            listOf<AppRoute>(AppRoutes.RequestForm(2846), AppRoutes.RequestForm(9002), AppRoutes.ItmoWeb.myItmo("/requests/new/cloud-access")),
            opened,
        )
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

    @Test
    fun aFileFieldAttachesThroughItsMenuAndRemovesRetriesAndReplaces() = runComposeUiTest {
        val attached = mutableListOf<Pair<RequestFieldKey, RequestFilePick>>()
        val removed = mutableListOf<RequestFieldKey>()
        val retried = mutableListOf<RequestFieldKey>()
        setContent {
            ItmoTheme {
                RequestFormScreen(
                    RequestFormSamples.editingFiles,
                    RequestFormActions(
                        onAttach = { key, pick -> attached += key to pick },
                        onRemoveFile = { removed += it },
                        onRetryUpload = { retried += it },
                    ),
                )
            }
        }

        onAllNodesWithText("Прикрепить файл").onFirst().performScrollTo().performClick()
        onNodeWithText("Фото из галереи").performClick()
        onAllNodesWithContentDescription("Удалить файл").onFirst().performScrollTo().performClick()
        onNodeWithText("Повторить").performScrollTo().performClick()
        onAllNodesWithText("Заменить").onFirst().performScrollTo().performClick()
        onNodeWithText("Документ").performClick()

        assertEquals(listOf(RequestFieldKey(25) to RequestFilePick.PHOTO, RequestFieldKey(21) to RequestFilePick.DOCUMENT), attached)
        assertEquals(listOf(RequestFieldKey(21)), removed)
        assertEquals(listOf(RequestFieldKey(24)), retried)
        onNodeWithText("Справка об обучении из прежнего университета, 2025.pdf", useUnmergedTree = true).assertExists()
        onNodeWithText("Загружаем…", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun blocksAreNumberedAndAddAndRemoveByTheirField() = runComposeUiTest {
        val added = mutableListOf<Long>()
        val removed = mutableListOf<Pair<Long, Long>>()
        setContent {
            ItmoTheme {
                RequestFormScreen(
                    RequestFormSamples.editingBlocks,
                    RequestFormActions(onAddBlock = { added += it }, onRemoveBlock = { field, block -> removed += field to block }),
                )
            }
        }

        assertEquals(2, onAllNodesWithTag(RequestFormTestTags.BLOCK).fetchSemanticsNodes().size)
        onNodeWithText("Дисциплина не найдена в учебном плане").performScrollTo().assertExists()
        onNodeWithText("Укажите количество зачётных единиц", useUnmergedTree = true).performScrollTo().assertExists()
        onNodeWithContentDescription("Удалить «Дисциплина 2»").performScrollTo().performClick()
        onNodeWithTag(RequestFormTestTags.ADD_BLOCK).performScrollTo().performClick()

        assertEquals(listOf(31L to 2L), removed)
        assertEquals(listOf(31L), added)
    }

    @Test
    fun aSearchablePickerReportsTheQueryAndThePick() = runComposeUiTest {
        val queries = mutableListOf<String>()
        val picked = mutableListOf<List<String>>()
        var ended = 0
        setContent {
            ItmoTheme {
                RequestFormScreen(
                    RequestFormSamples.searchPicker,
                    RequestFormActions(
                        onSearch = { _, query -> queries += query },
                        onChoices = { _, ids -> picked += ids },
                        onEndSearch = { ended++ },
                    ),
                )
            }
        }

        onNode(hasSetTextAction()).performTextReplacement("вас")
        onNodeWithText("Давыдова Дарья Сергеевна").performClick()

        assertEquals(listOf("вас"), queries)
        assertEquals(listOf(listOf("7004")), picked)
        assertEquals(1, ended)
    }

    @Test
    fun anAttachmentRowOpensItsFile() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val state = RequestFormSamples.editingFiles.content as RequestFormContent.Editing
        setContent {
            ItmoTheme {
                RequestFormScreen(
                    RequestFormUiState(state.copy(attachments = state.attachments.map { it.copy(status = RequestFileStatus.READY, note = null) })),
                    RequestFormActions(onAttachment = { opened += it }),
                )
            }
        }

        onNodeWithText("Инструкция.docx").performClick()

        assertEquals(listOf("attachment-2"), opened)
    }
}
