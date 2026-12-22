package dev.alllexey.itmowidgets.feature.resources.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.navigation.SubjectLinksArgs
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.resources.SubjectLinksSnapshot
import dev.alllexey.itmowidgets.core.resources.SubjectLinksState
import dev.alllexey.itmowidgets.core.testing.FakeSubjectLinksRepository
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.resolve
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatcher
import dev.alllexey.itmowidgets.feature.resources.presentation.LinkEditorUiState
import dev.alllexey.itmowidgets.feature.resources.presentation.LinkEditorViewModel
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_cancel
import dev.alllexey.itmowidgets.shared.compose.strings.links_category_exam
import dev.alllexey.itmowidgets.shared.compose.strings.links_category_scores
import dev.alllexey.itmowidgets.shared.compose.strings.links_connection_required
import dev.alllexey.itmowidgets.shared.compose.strings.links_delete
import dev.alllexey.itmowidgets.shared.compose.strings.links_delete_confirm
import dev.alllexey.itmowidgets.shared.compose.strings.links_editor_all
import dev.alllexey.itmowidgets.shared.compose.strings.links_editor_edit
import dev.alllexey.itmowidgets.shared.compose.strings.links_editor_new
import dev.alllexey.itmowidgets.shared.compose.strings.links_invalid_url
import dev.alllexey.itmowidgets.shared.compose.strings.links_name_hint
import dev.alllexey.itmowidgets.shared.compose.strings.links_title_too_long
import dev.alllexey.itmowidgets.shared.compose.strings.links_url_clear
import dev.alllexey.itmowidgets.shared.compose.strings.links_visibility_all_review
import dev.alllexey.itmowidgets.shared.compose.strings.links_visibility_flow_review
import dev.alllexey.itmowidgets.shared.compose.strings.links_visibility_private
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_lesson_type_lab
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_lesson_type_lecture
import dev.alllexey.itmowidgets.shared.compose.strings.schedule_lesson_type_practice
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertNoTextOverflow
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import dev.alllexey.itmowidgets.testkit.testString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.robolectric.annotation.Config

/**
 * The editor cases of the deleted `SubjectLinksVisualTest` on the Compose sheet, through the real view model where
 * the case saves: nested flows named over their kind of classes, the category guessed from the site until one is
 * picked, only the audiences still offered, the missing connection, the narrow screen at a large font. The clipboard
 * link a new sheet starts with is the host's (`LinkEditorPasteTest` in `:app`); the looks live in the
 * `LinkEditorSheetContent_*` goldens.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+w411dp-h4000dp")
class LinkEditorSheetTest {

    private val repository = FakeSubjectLinksRepository().apply {
        state.value = SubjectLinksState.Content(SubjectLinksSamples.snapshot)
    }
    private val events = mutableListOf<String>()

    @Test
    fun editorListsEveryNestedFlowWithItsKindOfClasses() = runComposeUiTest {
        setContent { Route(model(linkId = "own-scores")) }

        onNodeWithText(testString(Res.string.links_editor_edit)).assert(isHeading())
        assertEquals(
            listOf(
                testString(Res.string.links_editor_all),
                "ФИЗ ПИИКТ 3\n${testString(Res.string.schedule_lesson_type_lecture)}",
                "ФИЗ ПИИКТ 3.2\n${afterReview(Res.string.schedule_lesson_type_practice)}",
                "ФИЗ ПИИКТ 3.2.1\n${testString(Res.string.schedule_lesson_type_lab)}",
                testString(Res.string.links_visibility_private),
            ),
            audienceRows(),
        )
        audience("ФИЗ ПИИКТ 3.2").assertIsSelected()
        onNodeWithTag(LinkEditorSheetTestTags.CONNECTION_HINT).assertDoesNotExist()
        assertTouchTargets()
        assertNoTextOverflow()

        audience("ФИЗ ПИИКТ 3.2.1").performClick()
        audience("ФИЗ ПИИКТ 3.2.1").assertIsSelected()
        audience("ФИЗ ПИИКТ 3.2").assertIsNotSelected()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).performClick()
        waitForIdle()

        val saved = checkNotNull(repository.lastSave)
        assertEquals("own-scores", saved.id)
        assertEquals(LinkVisibility.FLOW, saved.visibility)
        assertEquals(7103L, saved.flowId)
        assertEquals(listOf("done"), events)
    }

    @Test
    fun editorGuessesTheCategoryAndOffersOnlyAvailableAudiences() = runComposeUiTest {
        val lecture = SubjectLinksSamples.snapshot.audiences.first()
        show(SubjectLinksSamples.snapshot.copy(audiences = listOf(lecture)))
        setContent { Route(model()) }

        onNodeWithText(testString(Res.string.links_editor_new)).assert(isHeading())
        url().performTextReplacement("https://docs.google.com/spreadsheets/d/synthetic")
        chip(LinkCategory.SCORES).assertIsSelected()
        onNodeWithTag(LinkEditorSheetTestTags.TITLE).assert(hasText(testString(Res.string.links_category_scores)))
        assertEquals(
            listOf(
                testString(Res.string.links_editor_all),
                "ФИЗ ПИИКТ 3\n${testString(Res.string.schedule_lesson_type_lecture)}",
                testString(Res.string.links_visibility_private),
            ),
            audienceRows(),
        )
        audience(testString(Res.string.links_visibility_private)).assertIsSelected()
        audience("ФИЗ ПИИКТ 3").performClick()
        audience("ФИЗ ПИИКТ 3").assertIsSelected()
        assertTouchTargets()

        // The site keeps suggesting until a chip is picked by hand.
        url().performTextReplacement("https://youtu.be/synthetic")
        chip(LinkCategory.RECORDINGS).assertIsSelected()
        chip(LinkCategory.EXAM).performClick()
        url().performTextReplacement("https://github.com/synthetic")
        chip(LinkCategory.EXAM).assertIsSelected()
        onNodeWithTag(LinkEditorSheetTestTags.TITLE).assert(hasText(testString(Res.string.links_category_exam)))

        // The chosen flow is gone from the schedule, so the choice falls back to only me.
        show(SubjectLinksSamples.snapshot.copy(audiences = emptyList(), premoderation = false))
        waitForIdle()
        assertEquals(
            listOf(testString(Res.string.links_editor_all), testString(Res.string.links_visibility_private)),
            audienceRows(),
        )
        audience(testString(Res.string.links_visibility_private)).assertIsSelected()
        audience(testString(Res.string.links_editor_all)).performClick()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).performClick()
        waitForIdle()

        val saved = checkNotNull(repository.lastSave)
        assertEquals("https://github.com/synthetic", saved.url)
        assertEquals(LinkCategory.EXAM, saved.category)
        assertEquals(LinkVisibility.ALL, saved.visibility)
        assertEquals(listOf("done"), events)
    }

    @Test
    fun editorWithoutTheConnectionKeepsTheLinkPrivate() = runComposeUiTest {
        show(SubjectLinksSamples.snapshot.copy(shared = emptyList(), previous = emptyList(), audiences = emptyList(),
            servicesEnabled = false))
        setContent { Route(model()) }

        assertEquals(listOf(testString(Res.string.links_visibility_private)), audienceRows())
        audience(testString(Res.string.links_visibility_private)).assertIsSelected()
        onNodeWithTag(LinkEditorSheetTestTags.CONNECTION_HINT)
            .assert(hasText(testString(Res.string.links_connection_required)))
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsNotEnabled()

        url().performTextReplacement(LinkEditorSamples.CHAT_URL)
        chip(LinkCategory.CHAT).assertIsSelected()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsEnabled().performClick()
        waitForIdle()

        val saved = checkNotNull(repository.lastSave)
        assertEquals(LinkEditorSamples.CHAT_URL, saved.url)
        assertEquals(LinkVisibility.PRIVATE, saved.visibility)
        assertEquals(null, saved.flowId)
    }

    @Test
    @Config(qualifiers = "+w320dp-h4000dp")
    fun editorFitsAtLargeFontOnANarrowScreen() = runComposeUiTest {
        val long = LinkEditorSamples.edit.copy(title = SubjectLinksSamples.LONG_TITLE)
        setContent { Sheet(long, width = NARROW_WIDTH, fontScale = NARROW_FONT_SCALE) }

        onNodeWithText(testString(Res.string.links_editor_edit)).assertExists()
        assertEquals(5, audienceRows().size)
        assertNoTextOverflow()
        assertTouchTargets()
    }

    @Test
    fun pickingAnAudienceLeavesTheAddressAndTitleFields() = runComposeUiTest {
        setContent { Sheet(LinkEditorSamples.new) }

        url().performClick().assertIsFocused()
        audience(testString(Res.string.links_editor_all)).performClick()
        url().assertIsNotFocused()
        val title = onNodeWithTag(LinkEditorSheetTestTags.TITLE)
        title.performClick().assertIsFocused()
        audience("ФИЗ ПИИКТ 3.2").performClick()
        title.assertIsNotFocused()
        assertEquals(listOf("audience:null", "audience:7102"), events)
    }

    @Test
    fun editorKeepsEachMatchInItsOwnRadioRowAndMentionsReviewOnce() = runComposeUiTest {
        val state = LinkEditorSamples.matchFlow
        setContent { Sheet(state) }

        val rows = audienceRows()
        assertEquals(state.options.size, rows.size)
        val review = testString(Res.string.links_visibility_all_review)
        assertTrue(state.options.any { state.hint(it)?.suggested == true })
        state.options.forEachIndexed { index, option ->
            val hint = state.hint(option) ?: return@forEachIndexed
            val row = rows[index]
            listOfNotNull(hint.size, hint.count, hint.verdict, hint.coverage?.text).forEach { label ->
                assertTrue(label.resolved() in row, row)
            }
            assertEquals(state.premoderation && option == state.selected, row.contains(review, ignoreCase = true))
        }
        assertEquals(testString(Res.string.links_visibility_private), rows.last())
        audience(testString(Res.string.links_editor_all)).performClick()
        assertEquals(listOf("audience:null"), events)
        assertNoTextOverflow()
        assertTouchTargets()
    }

    @Test
    fun onlyAnOwnLinkHasDeleteBesideSave() = runComposeUiTest {
        var state by mutableStateOf(LinkEditorSamples.new)
        setContent { Sheet(state, width = NARROW_WIDTH, fontScale = NARROW_FONT_SCALE) }

        onNodeWithTag(LinkEditorSheetTestTags.DELETE).assertDoesNotExist()
        state = LinkEditorSamples.edit
        onNodeWithTag(LinkEditorSheetTestTags.DELETE).assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf("delete"), events)
        assertNoTextOverflow()
        assertTouchTargets()
        state = LinkEditorSamples.deleting
        onNodeWithTag(LinkEditorSheetTestTags.DELETE).assertIsNotEnabled()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsNotEnabled()
    }

    @Test
    fun deletingAsksFirst() = runComposeUiTest {
        show(SubjectLinksSamples.snapshot)
        setContent { Route(model("own-scores")) }

        onNodeWithTag(LinkEditorSheetTestTags.DELETE).performClick()
        onNodeWithText(testString(Res.string.links_delete_confirm)).assertIsDisplayed()
        onNodeWithText(testString(Res.string.common_cancel)).performClick()
        waitForIdle()
        assertTrue(repository.actions.isEmpty())
        onNodeWithTag(LinkEditorSheetTestTags.DELETE).performClick()
        onNode(hasText(testString(Res.string.links_delete)) and hasAnyAncestor(isDialog())).performClick()
        waitForIdle()
        assertEquals(1, repository.actions.size)
        assertEquals(listOf("done"), events)
    }

    @Test
    @Config(qualifiers = "+w320dp-h568dp-night")
    fun checkingAndRetryLeaveSaveAvailableAndNeverSubmitTheLink() = runComposeUiTest {
        var state by mutableStateOf(LinkEditorSamples.matching)
        setContent { Sheet(state, width = NARROW_WIDTH, fontScale = NARROW_FONT_SCALE) }

        onNodeWithText(checkNotNull(state.sheetCaption).resolved()).performScrollTo().assertIsDisplayed()
        val review = testString(Res.string.links_visibility_all_review)
        assertEquals(1, audienceRows().count { it.contains(review, ignoreCase = true) })
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsEnabled().assertIsDisplayed()
        audience(testString(Res.string.links_visibility_private)).performScrollTo().performClick()
        assertEquals(listOf("audience:null"), events)
        state = LinkEditorSamples.matchTimeout
        onNodeWithText(checkNotNull(state.sheetCaption).resolved()).performScrollTo().assertIsDisplayed()
        onNodeWithText(checkNotNull(state.matchActionLabel).resolved()).performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf("audience:null", "retry"), events)
        assertTrue(audienceRows().none { "%" in it })
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsEnabled().assertIsDisplayed()
        assertNoTextOverflow()
        assertTouchTargets()
    }

    @Test
    @Config(qualifiers = "+w320dp-h568dp-night")
    fun warningFitsAtLargeFontAndNeitherActionPublishesTheLink() = runComposeUiTest {
        var state by mutableStateOf(LinkEditorSamples.matchAll)
        val warning = checkNotNull(state.warning)
        setContent { Sheet(state, width = NARROW_WIDTH, fontScale = NARROW_FONT_SCALE) }

        audience(testString(Res.string.links_editor_all)).assertIsSelected()
        onNodeWithText(warning.text.resolved()).performScrollTo().assertIsDisplayed()
        onNodeWithText(checkNotNull(warning.switchLabel).resolved()).performScrollTo().assertIsEnabled().performClick()
        onNodeWithText(warning.keepLabel.resolved()).performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf("suggest", "keep"), events)
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf("suggest", "keep", "save"), events)
        assertNoTextOverflow()
        assertTouchTargets()

        state = LinkEditorSamples.matchFlow
        waitForIdle()
        onNodeWithText(warning.text.resolved()).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "+w320dp-h568dp")
    fun aLateWarningRevealsItsActionsAboveSaveOnAShortScreen() = runComposeUiTest {
        val mismatch = LinkEditorSamples.matchMismatch
        var state by mutableStateOf(mismatch.copy(matches = emptyList()))
        setContent { Sheet(state, width = NARROW_WIDTH, fontScale = NARROW_FONT_SCALE) }

        audience("ФИЗ ПИИКТ 3.2.1").performScrollTo().assertIsSelected()
        state = mismatch
        waitForIdle()
        val warning = checkNotNull(mismatch.warning)
        onNodeWithText(warning.text.resolved()).assertIsDisplayed()
        onNodeWithText(checkNotNull(warning.switchLabel).resolved()).assertIsDisplayed()
        onNodeWithText(warning.keepLabel.resolved()).assertIsDisplayed()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsDisplayed().assertIsEnabled()
        assertNoTextOverflow()
        assertTouchTargets()
    }

    @Test
    fun mismatchDoesNotRequireConfirmationBeforeSaving() = runComposeUiTest {
        val state = LinkEditorSamples.matchMismatch
        val warning = checkNotNull(state.warning)
        setContent { Sheet(state) }

        onNodeWithText(warning.text.resolved()).assertExists()
        onNodeWithText(warning.keepLabel.resolved()).assertIsEnabled()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsEnabled().performClick()
        assertEquals(listOf("save"), events)
    }

    @Test
    fun bothSuggestionActionsLeaveTheTitleFieldWithoutSaving() = runComposeUiTest {
        val state = LinkEditorSamples.matchAll
        val warning = checkNotNull(state.warning)
        setContent { Sheet(state) }

        val title = onNodeWithTag(LinkEditorSheetTestTags.TITLE)
        for (label in listOf(checkNotNull(warning.switchLabel), warning.keepLabel)) {
            title.performClick().assertIsFocused()
            onNodeWithText(label.resolved()).performClick()
            title.assertIsNotFocused()
        }
        assertEquals(listOf("suggest", "keep"), events)
    }

    @Test
    fun theFieldsReachTheHostAndTheirErrorsSayWhy() = runComposeUiTest {
        var state by mutableStateOf(LinkEditorSamples.new)
        setContent { Sheet(state) }

        onNodeWithContentDescription(testString(Res.string.links_url_clear)).performClick()
        onNodeWithTag(LinkEditorSheetTestTags.TITLE).performTextReplacement("Первая строка\nвторая")
        chip(LinkCategory.MATERIALS).performClick()
        audience("ФИЗ ПИИКТ 3.2").performClick()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).performClick()
        assertEquals(listOf("url:", "title:Первая строка вторая", "category:MATERIALS", "audience:7102", "save"), events)

        // An error takes the place of the clear icon and says what is wrong.
        state = LinkEditorSamples.urlError
        waitForIdle()
        onNodeWithText(testString(Res.string.links_invalid_url)).assertExists()
        onNodeWithContentDescription(testString(Res.string.links_url_clear)).assertDoesNotExist()

        state = LinkEditorSamples.longTitle
        waitForIdle()
        onNodeWithText(testString(Res.string.links_title_too_long)).assertExists()
    }

    @Test
    fun saveWaitsForAnAddressAndACategoryAndIgnoresTapsWhileSaving() = runComposeUiTest {
        var state by mutableStateOf(LinkEditorUiState(url = "https://example.org"))
        setContent { Sheet(state) }

        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsNotEnabled()
        onNodeWithText(testString(Res.string.links_name_hint)).assertExists()

        state = LinkEditorSamples.saving
        waitForIdle()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).assertIsEnabled().performClick()
        assertTrue(events.isEmpty())

        state = state.copy(saving = false)
        waitForIdle()
        onNodeWithTag(LinkEditorSheetTestTags.SAVE).performClick()
        assertEquals(listOf("save"), events)
    }

    private fun UiText.resolved(): String = runBlocking { resolve() }

    private fun afterReview(kind: StringResource) =
        testString(Res.string.links_visibility_flow_review, testString(kind))

    private fun ComposeUiTest.url(): SemanticsNodeInteraction = onNodeWithTag(LinkEditorSheetTestTags.URL)

    /** A chip of the row, scrolled into view first: the row composes only the chips it shows. */
    private fun ComposeUiTest.chip(category: LinkCategory): SemanticsNodeInteraction {
        onNodeWithTag(LinkEditorSheetTestTags.CATEGORIES)
            .performScrollToNode(hasTestTag(LinkEditorSheetTestTags.category(category)))
        return onNodeWithTag(LinkEditorSheetTestTags.category(category))
    }

    /** The «Кто видит» row whose first line is [title]. */
    private fun ComposeUiTest.audience(title: String): SemanticsNodeInteraction =
        onNode(isAudienceRow() and hasText(title))

    /** Each row's lines joined by a line break, top to bottom. */
    private fun ComposeUiTest.audienceRows(): List<String> = onAllNodes(isAudienceRow()).fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
        .map { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("\n") { it.text } }

    private fun isAudienceRow() = hasAnyAncestor(hasTestTag(LinkEditorSheetTestTags.AUDIENCES)) and
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private fun show(snapshot: SubjectLinksSnapshot) {
        repository.state.value = SubjectLinksState.Content(snapshot)
    }

    private fun model(linkId: String? = null) = LinkEditorViewModel(
        SavedStateHandle(
            buildMap {
                put(SubjectLinksArgs.SUBJECT_ID, SubjectLinksSamples.scope.subjectId)
                put(SubjectLinksArgs.SUBJECT_NAME, SubjectLinksSamples.scope.subjectName)
                put(SubjectLinksArgs.PERIOD_KEY, SubjectLinksSamples.scope.periodKey)
                if (linkId != null) put(SubjectLinksArgs.LINK_ID, linkId)
            }
        ),
        repository,
        LinkMatcher { _, _ -> emptyList() },
    )

    @Composable
    private fun Route(model: LinkEditorViewModel) = Frame(WIDE_WIDTH, 1f) {
        LinkEditorSheetRoute(model, onDone = { events += "done" }, onFailure = { events += "failure:$it" })
    }

    @Composable
    private fun Sheet(state: LinkEditorUiState, width: Dp = WIDE_WIDTH, fontScale: Float = 1f) = Frame(width, fontScale) {
        LinkEditorSheetContent(
            state,
            LinkEditorActions(
                onUrlChanged = { events += "url:$it" },
                onCategorySelected = { events += "category:${it.name}" },
                onTitleChanged = { events += "title:$it" },
                onAudienceSelected = { events += "audience:${it.flowId}" },
                onSave = { events += "save" },
                onDelete = { events += "delete" },
                onUseSuggestedAudience = { events += "suggest" },
                onKeepAudience = { events += "keep" },
                onRequestMatch = { events += "retry" },
            ),
        )
    }

    @Composable
    private fun Frame(width: Dp, fontScale: Float, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            ItmoTheme {
                Box(Modifier.size(width, SHEET_HEIGHT)) { content() }
            }
        }
    }

    private companion object {
        val WIDE_WIDTH = 411.dp
        val NARROW_WIDTH = 320.dp
        const val NARROW_FONT_SCALE = 1.3f
        val SHEET_HEIGHT = 2000.dp
    }
}
