package dev.alllexey.itmowidgets.feature.resources.presentation

import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.core.navigation.SubjectLinksArgs
import dev.alllexey.itmowidgets.core.resources.LinkAudience
import dev.alllexey.itmowidgets.core.resources.LinkCategory
import dev.alllexey.itmowidgets.core.resources.LinkVisibility
import dev.alllexey.itmowidgets.core.resources.SubjectLinksSnapshot
import dev.alllexey.itmowidgets.core.resources.SubjectLinksState
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.testing.FakeSubjectLinksRepository
import dev.alllexey.itmowidgets.core.testing.linksSnapshot
import dev.alllexey.itmowidgets.core.testing.subjectLink
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.resources.domain.AudienceMatch
import dev.alllexey.itmowidgets.feature.resources.domain.LinkFit
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatchIssue
import dev.alllexey.itmowidgets.feature.resources.domain.LinkMatcher
import dev.alllexey.itmowidgets.feature.resources.domain.SharedSheet
import dev.alllexey.itmowidgets.shared.feature.resources.ResourcesPlurals
import dev.alllexey.itmowidgets.shared.feature.resources.ResourcesStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class LinkEditorViewModelTest {
    private val main = TestMainDispatcher()
    private val repository = FakeSubjectLinksRepository()
    private val lecture = LinkAudience(7101, "ФИЗ ПИИКТ 3", typeId = 1, depth = 1)
    private val practice = LinkAudience(7102, "ФИЗ ПИИКТ 3.2", typeId = 3, depth = 2)
    private val lab = LinkAudience(7103, "ФИЗ ПИИКТ 3.2.1", typeId = 2, depth = 3)
    private val sheetId = "SyntheticSheetForVisibility123"
    private val sheet = "https://docs.google.com/spreadsheets/d/$sheetId/edit"
    private val result = listOf(
        AudienceMatch(null, 64, 22, 21, LinkFit.PARTIAL),
        AudienceMatch(practice.flowId, 23, 22, 20, LinkFit.STRONG, suggested = true),
        AudienceMatch(lab.flowId, 11, 22, 3, LinkFit.MISMATCH),
    )

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    @Test fun theSiteSuggestsACategoryUntilOneIsPicked() = runTest(main.dispatcher) {
        val vm = model()

        vm.onUrlChanged("https://github.com/itmo/labs")
        assertEquals(LinkCategory.TASKS, vm.uiState.value.category)
        vm.onUrlChanged("https://example.org")
        assertNull(vm.uiState.value.category)

        vm.onCategorySelected(LinkCategory.NOTES)
        vm.onUrlChanged("https://t.me/chat")
        assertEquals(LinkCategory.NOTES, vm.uiState.value.category)
    }

    @Test fun aLinkThatIsNotHttpsOrALongTitleIsNotSaved() = runTest(main.dispatcher) {
        val vm = model()
        vm.onCategorySelected(LinkCategory.OTHER)

        vm.onUrlChanged("http://example.org"); vm.save(); runCurrent()
        assertEquals(LinkFieldError.URL_NOT_HTTPS, vm.uiState.value.urlError)

        vm.onUrlChanged("https://example.org"); vm.onTitleChanged("а".repeat(121)); vm.save(); runCurrent()
        assertNull(vm.uiState.value.urlError)
        assertEquals(LinkFieldError.TITLE_TOO_LONG, vm.uiState.value.titleError)
        assertTrue(repository.actions.isEmpty())
    }

    @Test fun optionsAreOnlyMeEveryFlowOfTheViewerInOrderAndEverybody() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture, practice, lab)))
        val vm = model()

        assertEquals(listOf(LinkAudienceOption.All, LinkAudienceOption.Flow(lecture), LinkAudienceOption.Flow(practice),
            LinkAudienceOption.Flow(lab), LinkAudienceOption.Private), vm.uiState.value.options)
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)

        show(linksSnapshot()); runCurrent()
        assertEquals(listOf(LinkAudienceOption.All, LinkAudienceOption.Private), vm.uiState.value.options)
    }

    @Test fun aPrefilledClipboardLinkIsComparedAtOnceAndNeverChangesWhoCanSeeIt() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice)))
        val requests = mutableListOf<SharedSheet>()
        val vm = model(matcher = LinkMatcher { _, target -> requests += target; result })
        vm.prefillClipboardUrl(sheet)
        testScheduler.advanceTimeBy(1_000)
        assertEquals(sheetId, requests.single().sheetId)
        assertEquals(result, vm.uiState.value.matches)
        assertNull(vm.uiState.value.matchActionLabel)
        assertNull(vm.uiState.value.warning)
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
        vm.prefillClipboardUrl("https://example.org")
        assertEquals(sheet, vm.uiState.value.url)
        assertTrue(repository.actions.isEmpty())
    }

    @Test fun openingASavedSheetComparesItAtOnceWhoeverSeesIt() = runTest(main.dispatcher) {
        val private = subjectLink("own", LinkCategory.SCORES).copy(url = sheet, visibility = LinkVisibility.PRIVATE)
        val shared = private.copy(id = "shared", visibility = LinkVisibility.FLOW, flowId = practice.flowId)
        show(linksSnapshot(mine = listOf(private, shared), audiences = listOf(practice)))
        listOf("own" to LinkAudienceOption.Private, "shared" to LinkAudienceOption.Flow(practice)).forEach { (id, selected) ->
            var calls = 0
            val vm = model(linkId = id, matcher = LinkMatcher { _, _ -> calls++; result })
            testScheduler.advanceTimeBy(300)
            assertEquals(1, calls)
            assertEquals(result, vm.uiState.value.matches)
            vm.onTitleChanged("Notes")
            vm.onAudienceSelected(LinkAudienceOption.All)
            vm.onAudienceSelected(selected)
            testScheduler.advanceTimeBy(1_000)
            assertEquals(1, calls)
            assertEquals(selected, vm.uiState.value.selected)
        }
    }

    @Test fun deletingTheEditedLinkClosesTheFormAndAFailureKeepsIt() = runTest(main.dispatcher) {
        val saved = subjectLink("own", LinkCategory.NOTES)
        show(linksSnapshot(mine = listOf(saved)))
        val vm = model(linkId = "own")
        repository.result = AppResult.Failure(AppError.Network)
        vm.delete()
        assertTrue(vm.uiState.value.deleting)
        assertFalse(vm.uiState.value.canSave)
        vm.save(); vm.delete()
        runCurrent()
        assertEquals(LinkEvent.Failed(AppError.Network), vm.events.first())
        assertFalse(vm.uiState.value.busy)
        assertEquals(1, repository.actions.size)

        repository.result = AppResult.Success(Unit)
        vm.delete(); runCurrent()
        assertEquals(LinkEvent.Done, vm.events.first())
        assertEquals(2, repository.actions.size)

        val fresh = model()
        fresh.delete(); runCurrent()
        assertFalse(fresh.uiState.value.deleting)
        assertEquals(2, repository.actions.size)
    }

    @Test fun withoutAnEstimateForEverybodyTheFlowsStillHaveTheirs() {
        val state = LinkEditorUiState(matches = listOf(
            AudienceMatch(null, null, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.NO_AUDIENCE),
            AudienceMatch(practice.flowId, 23, 22, 20, LinkFit.STRONG, suggested = true),
        ))
        val all = assertNotNull(state.hint(LinkAudienceOption.All))
        assertNull(all.coverage)
        assertNull(all.count)
        assertEquals(UiText.Res(ResourcesStrings.links_match_all_unknown), all.verdict)
        assertNotNull(state.hint(LinkAudienceOption.Flow(practice))?.coverage)
        // With nothing compared the flow gives the reason, not the missing estimate.
        val none = LinkEditorUiState(matches = listOf(
            AudienceMatch(null, null, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.NO_AUDIENCE),
            AudienceMatch(practice.flowId, null, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.TOO_FEW_PEOPLE),
        ))
        assertEquals(UiText.Res(ResourcesStrings.links_match_too_few), none.sheetCaption)
    }

    @Test fun enteredPrivateSheetMatchesOnceWithoutPublishingOrWaitingForAnAudience() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice)))
        var calls = 0
        val vm = model(matcher = LinkMatcher { _, _ -> calls++; result })
        vm.onUrlChanged(sheet)
        testScheduler.advanceTimeBy(300)
        assertEquals(1, calls)
        assertEquals(UiText.Dynamic("87%"), vm.uiState.value.hint(LinkAudienceOption.Flow(practice))?.coverage?.text)
        assertNull(vm.uiState.value.hint(LinkAudienceOption.Private))
        assertNull(vm.uiState.value.warning)
        vm.useSuggestedAudience()
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
        assertTrue(repository.actions.isEmpty())
        vm.save()
        runCurrent()
        assertEquals(LinkVisibility.PRIVATE, repository.lastSave!!.visibility)
        assertNull(repository.lastSave!!.flowId)
        assertEquals(1, calls)
    }

    @Test fun aPrivateSaveFinishesWithoutWaitingForThePreview() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice)))
        val reply = CompletableDeferred<List<AudienceMatch>>()
        val vm = model(matcher = LinkMatcher { _, _ -> reply.await() })
        vm.onUrlChanged(sheet)
        testScheduler.advanceTimeBy(300)
        assertTrue(vm.uiState.value.checkingAudience)
        assertTrue(vm.uiState.value.canSave)
        vm.save()
        runCurrent()
        assertEquals(LinkEvent.Saved, vm.events.first())
        assertEquals(LinkVisibility.PRIVATE, repository.lastSave!!.visibility)
        assertFalse(vm.uiState.value.checkingAudience)
        assertFalse(reply.isCompleted)
        reply.complete(result)
        runCurrent()
        assertTrue(vm.uiState.value.matches.isEmpty())
    }

    @Test fun unrelatedCategoriesAndMissingFlowsNeverStartAPreview() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice)))
        val vm = model(matcher = LinkMatcher { _, _ -> error("unexpected preview") })
        vm.onUrlChanged(sheet)
        vm.onCategorySelected(LinkCategory.NOTES)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(1_000)
        show(linksSnapshot(audiences = listOf(practice), servicesEnabled = false))
        runCurrent()
        vm.onCategorySelected(LinkCategory.SCORES)
        testScheduler.advanceTimeBy(1_000)
        show(linksSnapshot(audiences = emptyList()))
        testScheduler.advanceTimeBy(1_000)
        assertNull(vm.uiState.value.warning)
    }

    @Test fun aSettledSharedWorkbookGetsOneSuggestionAndNothingIsPublishedUntilSave() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture, practice, lab)))
        val requests = mutableListOf<SharedSheet>()
        val vm = model(matcher = LinkMatcher { scope, target ->
            assertEquals(42L, scope.subjectId)
            requests += target
            result
        })
        vm.onUrlChanged(sheet.replace(sheetId, sheetId + "old"))
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(200)
        vm.onUrlChanged(sheet)
        testScheduler.advanceTimeBy(200)
        assertTrue(requests.isEmpty())
        testScheduler.advanceTimeBy(100)
        assertEquals(sheetId, requests.single().sheetId)
        assertEquals(LinkAudienceOption.All, vm.uiState.value.selected)
        assertNotNull(vm.uiState.value.warning?.switchLabel)
        assertNull(vm.uiState.value.hint(LinkAudienceOption.Private))
        assertTrue(vm.uiState.value.hint(LinkAudienceOption.Flow(practice))!!.suggested)
        vm.onTitleChanged("Sheet")
        vm.onUrlChanged("$sheet#gid=42")
        vm.onAudienceSelected(LinkAudienceOption.Flow(lab))
        assertNotNull(vm.uiState.value.warning)
        vm.keepAudience()
        assertNull(vm.uiState.value.warning)
        assertEquals(lab.flowId, vm.uiState.value.flowId)
        vm.onAudienceSelected(LinkAudienceOption.All)
        vm.useSuggestedAudience()
        testScheduler.advanceTimeBy(1_000)
        assertEquals(1, requests.size)
        assertEquals(practice.flowId, vm.uiState.value.flowId)
        assertNull(vm.uiState.value.warning)
        assertTrue(repository.actions.isEmpty())
        vm.save()
        runCurrent()
        assertEquals(practice.flowId, repository.lastSave?.flowId)
        assertEquals("$sheet#gid=42", repository.lastSave?.url)
    }

    @Test fun aWarningDoesNotBlockSavingOrForceTheSuggestedAudience() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val vm = model(matcher = LinkMatcher { _, _ -> result })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.Flow(lab))
        testScheduler.advanceTimeBy(1_000)
        assertNotNull(vm.uiState.value.warning)
        assertTrue(vm.uiState.value.canSave)
        vm.save()
        runCurrent()
        assertEquals(lab.flowId, repository.lastSave?.flowId)
    }

    @Test fun theSheetSizeAppearsOnceAndEachCountUsesItsOwnAudienceAsTheDenominator() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice)))
        val vm = model(matcher = LinkMatcher { _, _ -> result })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(1_000)

        val state = vm.uiState.value
        val size = UiText.Plural(ResourcesPlurals.links_match_people, 22, listOf(22))
        assertEquals(UiText.Res(ResourcesStrings.links_match_sheet_size, listOf(size)), state.sheetCaption)
        assertEquals(UiText.Res(ResourcesStrings.links_match_all_counts, listOf(21, 64)),
            state.hint(LinkAudienceOption.All)?.count)
        assertEquals(UiText.Res(ResourcesStrings.links_match_counts, listOf(20, 23)),
            state.hint(LinkAudienceOption.Flow(practice))?.count)
        assertEquals(LinkCoverage(UiText.Dynamic("87%"), LinkCoverageBand.HIGH),
            state.hint(LinkAudienceOption.Flow(practice))?.coverage)
        assertEquals(UiText.Res(ResourcesStrings.links_match_approx, listOf(UiText.Dynamic("33%"))),
            state.hint(LinkAudienceOption.All)?.coverage?.text)
        assertEquals(LinkCoverageBand.LOW, state.hint(LinkAudienceOption.All)?.coverage?.band)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        assertEquals(state.sheetCaption, vm.uiState.value.sheetCaption)
        assertNull(vm.uiState.value.warning)
    }

    @Test fun onlyMeKeepsTheInFlightCheckAndItsAnswerWithoutStartingANewOne() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val reply = CompletableDeferred<List<AudienceMatch>>()
        var calls = 0
        val vm = model(matcher = LinkMatcher { _, _ -> calls++; reply.await() })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(300)
        assertTrue(vm.uiState.value.checkingAudience)
        assertTrue(vm.uiState.value.canSave)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        vm.onUrlChanged("$sheet#gid=17")
        vm.onAudienceSelected(LinkAudienceOption.Flow(lab))
        testScheduler.advanceTimeBy(1_000)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        assertTrue(vm.uiState.value.checkingAudience)
        reply.complete(result)
        runCurrent()
        assertFalse(vm.uiState.value.checkingAudience)
        assertNull(vm.uiState.value.warning)
        assertNull(vm.uiState.value.hint(LinkAudienceOption.Private))
        assertEquals(UiText.Dynamic("87%"), vm.uiState.value.hint(LinkAudienceOption.Flow(practice))?.coverage?.text)
        vm.useSuggestedAudience()
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
        vm.onAudienceSelected(LinkAudienceOption.All)
        assertNotNull(vm.uiState.value.warning)
        testScheduler.advanceTimeBy(1_000)
        assertEquals(1, calls)
    }

    @Test fun editingAPrivateSheetChecksOnlyTheNewWorkbookAndDropsTheOldResponse() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val reply = CompletableDeferred<List<AudienceMatch>>()
        var calls = 0
        val vm = model(matcher = LinkMatcher { _, target ->
            calls++
            if (target.sheetId == sheetId) withContext(NonCancellable) { reply.await() } else result.take(1)
        })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(300)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        vm.onUrlChanged(sheet.replace(sheetId, sheetId + "other"))
        testScheduler.advanceTimeBy(1_000)
        reply.complete(result)
        runCurrent()
        assertFalse(vm.uiState.value.checkingAudience)
        assertEquals(result.take(1), vm.uiState.value.matches)
        assertEquals(2, calls)
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
    }

    @Test fun aTimeoutCanBeRetriedPrivatelyButNeverRetriesOnItsOwn() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val reply = CompletableDeferred<List<AudienceMatch>>()
        var calls = 0
        val vm = model(matcher = LinkMatcher { _, _ ->
            if (++calls == 1) listOf(AudienceMatch(null, 64, null, null, LinkFit.UNKNOWN, issue = LinkMatchIssue.TIMEOUT))
            else reply.await()
        })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(300)
        val timeout = vm.uiState.value
        assertEquals(UiText.Res(ResourcesStrings.links_match_timeout), timeout.sheetCaption)
        assertNotNull(timeout.matchActionLabel)
        assertNull(timeout.hint(LinkAudienceOption.All)?.coverage)
        assertNotNull(timeout.hint(LinkAudienceOption.All)?.size)
        assertTrue(timeout.canSave)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        assertEquals(timeout.matchActionLabel, vm.uiState.value.matchActionLabel)
        testScheduler.advanceTimeBy(1_000)
        assertEquals(1, calls)
        vm.requestMatch()
        runCurrent()
        vm.requestMatch()
        runCurrent()
        assertTrue(vm.uiState.value.checkingAudience)
        assertNull(vm.uiState.value.matchActionLabel)
        reply.complete(result)
        runCurrent()
        assertEquals(2, calls)
        assertEquals(result, vm.uiState.value.matches)
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
        assertTrue(repository.actions.isEmpty())
    }

    @Test fun coverageBandsFollowTheDisplayedPercentageEvenForAPartialFit() {
        val option = LinkAudienceOption.Flow(practice)
        fun checkCoverage(matched: Int, size: Int, text: String, band: LinkCoverageBand) {
            val match = AudienceMatch(practice.flowId, size, 1_000, matched, LinkFit.PARTIAL)
            val hint = assertNotNull(LinkEditorUiState(matches = listOf(match)).hint(option))
            assertEquals(LinkCoverage(UiText.Dynamic(text), band), hint.coverage)
        }
        checkCoverage(0, 23, "0%", LinkCoverageBand.LOW)
        checkCoverage(1, 1_000, "<1%", LinkCoverageBand.LOW)
        checkCoverage(394, 1_000, "39%", LinkCoverageBand.LOW)
        checkCoverage(395, 1_000, "40%", LinkCoverageBand.MODERATE)
        checkCoverage(694, 1_000, "69%", LinkCoverageBand.MODERATE)
        checkCoverage(695, 1_000, "70%", LinkCoverageBand.HIGH)
        checkCoverage(894, 1_000, "89%", LinkCoverageBand.HIGH)
        checkCoverage(895, 1_000, "90%", LinkCoverageBand.VERY_HIGH)
        checkCoverage(49, 50, "98%", LinkCoverageBand.VERY_HIGH)
        checkCoverage(99, 100, "99%", LinkCoverageBand.VERY_HIGH)
        checkCoverage(999, 1_000, ">99%", LinkCoverageBand.VERY_HIGH)
        checkCoverage(23, 23, "100%", LinkCoverageBand.VERY_HIGH)
    }

    @Test fun hiddenOrInvalidCountsHaveNeitherAPercentageNorABand() {
        fun coverage(matched: Int?, size: Int?) = LinkEditorUiState(matches = listOf(
            AudienceMatch(practice.flowId, size, 1_000, matched, LinkFit.PARTIAL),
        )).hint(LinkAudienceOption.Flow(practice))?.coverage
        assertNull(coverage(null, 23))
        assertNull(coverage(0, null))
        assertNull(coverage(0, 0))
        assertNull(coverage(24, 23))
        assertNull(coverage(null, null))
    }

    @Test fun everyStudentCanBeInTheWorkbookWithoutBeingItsOnlyAudience() {
        val flow = LinkAudienceOption.Flow(practice)
        val state = LinkEditorUiState(
            visibility = LinkVisibility.ALL,
            options = listOf(LinkAudienceOption.All, flow, LinkAudienceOption.Private),
            matches = listOf(
                AudienceMatch(null, 64, 100, 64, LinkFit.PARTIAL),
                AudienceMatch(practice.flowId, 23, 100, 23, LinkFit.PARTIAL, suggested = true),
            ),
        )
        val hint = assertNotNull(state.hint(flow))
        assertEquals(LinkCoverage(UiText.Dynamic("100%"), LinkCoverageBand.VERY_HIGH), hint.coverage)
        assertTrue(hint.suggested)
        assertEquals(LinkFit.PARTIAL, hint.level)
        assertEquals(UiText.Res(ResourcesStrings.links_match_wider), hint.verdict)
        val all = assertNotNull(state.hint(LinkAudienceOption.All))
        val estimate = UiText.Res(ResourcesStrings.links_match_approx, listOf(UiText.Dynamic("100%")))
        assertEquals(LinkCoverage(estimate, LinkCoverageBand.VERY_HIGH), all.coverage)
        assertFalse(all.suggested)
        assertEquals(LinkFit.PARTIAL, all.level)
        assertEquals(UiText.Res(ResourcesStrings.links_match_wider), all.verdict)
        assertEquals(LinkAudienceOption.All, state.selected)
        assertNull(state.warning)
    }

    @Test fun aPartialFitNamesTheOtherStudentsOnceNearlyTheWholeFlowIsInTheSheet() {
        fun verdict(matched: Int, size: Int, sheet: Int) = LinkEditorUiState(matches = listOf(
            AudienceMatch(practice.flowId, size, sheet, matched, LinkFit.PARTIAL),
        )).hint(LinkAudienceOption.Flow(practice))?.verdict
        assertEquals(UiText.Res(ResourcesStrings.links_match_wider), verdict(230, 234, 302))
        assertEquals(UiText.Res(ResourcesStrings.links_match_wider), verdict(18, 20, 40))
        assertEquals(UiText.Res(ResourcesStrings.links_match_partial), verdict(17, 20, 40))
        assertEquals(UiText.Res(ResourcesStrings.links_match_partial), verdict(8, 20, 8))
    }

    @Test fun aCancelledPreviewCannotReappearAfterAFailedSave() = runTest(main.dispatcher) {
        repository.result = AppResult.Failure(AppError.Network)
        show(linksSnapshot(audiences = listOf(practice)))
        val reply = CompletableDeferred<List<AudienceMatch>>()
        val vm = model(matcher = LinkMatcher { _, _ -> withContext(NonCancellable) { reply.await() } })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(1_000)
        vm.save()
        runCurrent()
        assertEquals(LinkEvent.Failed(AppError.Network), vm.events.first())
        assertFalse(vm.uiState.value.checkingAudience)
        reply.complete(result)
        runCurrent()
        assertTrue(vm.uiState.value.matches.isEmpty())
    }

    @Test fun aLateAnswerCannotChangeAnotherSheet() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val first = CompletableDeferred<Unit>()
        val vm = model(matcher = LinkMatcher { _, target ->
            if (target.sheetId == sheetId) {
                withContext(NonCancellable) { first.await() }
                result
            } else listOf(AudienceMatch(null, 50, null, null, LinkFit.UNKNOWN))
        })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.All)
        testScheduler.advanceTimeBy(1_000)
        vm.onUrlChanged(sheet.replace(sheetId, sheetId + "next"))
        testScheduler.advanceTimeBy(1_000)
        first.complete(Unit)
        runCurrent()
        val info = assertNotNull(vm.uiState.value.hint(LinkAudienceOption.All))
        assertNotNull(info.size)
        assertNull(info.count)
        assertNull(info.verdict)
        assertNull(vm.uiState.value.warning)
        vm.onAudienceSelected(LinkAudienceOption.Private)
        assertEquals(info, vm.uiState.value.hint(LinkAudienceOption.All))
        vm.useSuggestedAudience()
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
    }

    @Test fun aMissingOrUnavailableAudienceNeverLeavesAStaleWarning() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(practice, lab)))
        val vm = model(matcher = LinkMatcher { _, _ -> result })
        vm.onUrlChanged(sheet)
        vm.onAudienceSelected(LinkAudienceOption.Flow(lab))
        testScheduler.advanceTimeBy(1_000)
        assertNotNull(vm.uiState.value.warning)
        show(linksSnapshot(audiences = listOf(practice), servicesEnabled = false))
        runCurrent()
        assertEquals(LinkAudienceOption.Private, vm.uiState.value.selected)
        assertTrue(vm.uiState.value.matches.isEmpty())
        assertNull(vm.uiState.value.warning)
    }

    @Test fun choosingAFlowKeepsItsIdAndAFlowGoneFromTheScheduleFallsBackToOnlyMe() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture, practice, lab)))
        val vm = model()

        vm.onAudienceSelected(LinkAudienceOption.Flow(lab))
        assertEquals(LinkVisibility.FLOW, vm.uiState.value.visibility)
        assertEquals(7103L, vm.uiState.value.flowId)
        assertEquals(LinkAudienceOption.Flow(lab), vm.uiState.value.selected)
        vm.onAudienceSelected(LinkAudienceOption.Flow(lecture))
        assertEquals(7101L, vm.uiState.value.flowId)
        vm.onAudienceSelected(LinkAudienceOption.Flow(LinkAudience(9999, "Чужой поток", typeId = 1, depth = 1)))
        assertEquals(7101L, vm.uiState.value.flowId)

        show(linksSnapshot(audiences = listOf(practice, lab))); runCurrent()
        assertEquals(LinkVisibility.PRIVATE, vm.uiState.value.visibility)
        assertNull(vm.uiState.value.flowId)
        vm.onAudienceSelected(LinkAudienceOption.All)
        assertEquals(LinkVisibility.ALL, vm.uiState.value.visibility)
        assertNull(vm.uiState.value.flowId)
    }

    @Test fun premoderationOfThePeriodReachesTheForm() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture)).copy(premoderation = false))
        val vm = model()
        assertFalse(vm.uiState.value.premoderation)

        show(linksSnapshot(audiences = listOf(lecture))); runCurrent()
        assertTrue(vm.uiState.value.premoderation)
    }

    @Test fun withoutTheConnectionOnlyPrivateRemainsAndASharedChoiceFallsBack() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture)))
        val vm = model()
        vm.onAudienceSelected(LinkAudienceOption.Flow(lecture))
        assertEquals(LinkVisibility.FLOW, vm.uiState.value.visibility)

        show(linksSnapshot(audiences = listOf(lecture), servicesEnabled = false)); runCurrent()

        assertEquals(listOf(LinkAudienceOption.Private), vm.uiState.value.options)
        assertEquals(LinkVisibility.PRIVATE, vm.uiState.value.visibility)
        assertNull(vm.uiState.value.flowId)
        vm.onAudienceSelected(LinkAudienceOption.All)
        assertEquals(LinkVisibility.PRIVATE, vm.uiState.value.visibility)
    }

    @Test fun savingSendsTheFormWithTheChosenFlowAndReportsIt() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture, practice, lab)))
        val vm = model()
        vm.onUrlChanged(" https://docs.google.com/spreadsheets/d/abc ")
        vm.onAudienceSelected(LinkAudienceOption.Flow(practice))

        vm.save(); runCurrent()

        assertEquals(LinkEvent.Saved, vm.events.first())
        val saved = repository.lastSave!!
        assertEquals("https://docs.google.com/spreadsheets/d/abc", saved.url)
        assertEquals(LinkCategory.SCORES, saved.category)
        assertNull(saved.title)
        assertEquals(LinkVisibility.FLOW, saved.visibility)
        assertEquals(7102L, saved.flowId)
        assertEquals(listOf(lecture, practice, lab), repository.lastFlowOptions)
    }

    @Test fun aSaveWithoutTheConnectionOffersNoFlows() = runTest(main.dispatcher) {
        show(linksSnapshot(audiences = listOf(lecture, practice, lab), servicesEnabled = false))
        val vm = model()
        vm.onUrlChanged("https://github.com/itmo/labs")

        vm.save(); runCurrent()

        assertEquals(LinkVisibility.PRIVATE, repository.lastSave!!.visibility)
        assertEquals(emptyList<LinkAudience>(), repository.lastFlowOptions)
    }

    @Test fun aFailedSaveKeepsTheFormAndReportsTheError() = runTest(main.dispatcher) {
        repository.result = AppResult.Failure(AppError.Network)
        val vm = model()
        vm.onUrlChanged("https://github.com/itmo/labs")

        vm.save(); runCurrent()

        assertEquals(LinkEvent.Failed(AppError.Network), vm.events.first())
        assertEquals("https://github.com/itmo/labs", vm.uiState.value.url)
        assertTrue(vm.uiState.value.canSave)
    }

    @Test fun editingStartsFromTheOwnLinkAndKeepsItsCategoryAndFlow() = runTest(main.dispatcher) {
        show(linksSnapshot(mine = listOf(subjectLink("own", LinkCategory.NOTES, LinkVisibility.FLOW, title = "Конспект", flowId = 7103)),
            audiences = listOf(lecture, practice, lab)))
        val vm = model(linkId = "own")

        assertTrue(vm.uiState.value.editing)
        assertEquals(LinkAudienceOption.Flow(lab), vm.uiState.value.selected)
        assertEquals("https://example.org/own", vm.uiState.value.url)
        assertEquals("Конспект", vm.uiState.value.title)
        vm.onUrlChanged("https://github.com/itmo/labs")
        assertEquals(LinkCategory.NOTES, vm.uiState.value.category)

        vm.save(); runCurrent()
        assertEquals("own", repository.lastSave!!.id)
        assertEquals(7103L, repository.lastSave!!.flowId)
    }

    @Test fun aSaveRetriedAfterProcessDeathReachesTheSameNewLink() = runTest(main.dispatcher) {
        repository.result = AppResult.Failure(AppError.Network)
        val handle = handle()
        model(handle = handle).apply { onUrlChanged("https://github.com/itmo/labs"); save() }
        runCurrent()
        val firstId = repository.lastSave!!.id
        repository.result = AppResult.Success(Unit)

        val restored = model(handle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        restored.onUrlChanged("https://github.com/itmo/labs")
        restored.save(); runCurrent()

        assertEquals(LinkEvent.Saved, restored.events.first())
        assertEquals(firstId, repository.lastSave!!.id)
        assertEquals(listOf("save", "save"), repository.actions)
    }

    private fun show(snapshot: SubjectLinksSnapshot) { repository.state.value = SubjectLinksState.Content(snapshot) }

    private fun handle(linkId: String? = null) = SavedStateHandle(buildMap {
        put(SubjectLinksArgs.SUBJECT_ID, 42L); put(SubjectLinksArgs.SUBJECT_NAME, "Предмет"); put(SubjectLinksArgs.PERIOD_KEY, "2026-1")
        linkId?.let { put(SubjectLinksArgs.LINK_ID, it) }
    })

    private fun TestScope.model(
        linkId: String? = null,
        handle: SavedStateHandle = handle(linkId),
        matcher: LinkMatcher = LinkMatcher { _, _ -> emptyList() },
    ): LinkEditorViewModel {
        val vm = LinkEditorViewModel(handle, repository, matcher)
        runCurrent()
        return vm
    }
}
