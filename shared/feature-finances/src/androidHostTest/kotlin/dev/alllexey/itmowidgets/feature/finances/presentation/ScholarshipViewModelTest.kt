package dev.alllexey.itmowidgets.feature.finances.presentation

import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.finances.FinancesHarness
import dev.alllexey.itmowidgets.shared.core.CorePlurals
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.feature.finances.FinancesStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath

/** `Стипендия` over my.itmo. Today is 8 November 2026 in Moscow, in the 2026/2027 academic year. */
class ScholarshipViewModelTest {

    private val main = TestMainDispatcher()
    private lateinit var harness: FinancesHarness

    @BeforeTest
    fun setUp() {
        main.install()
        harness = FinancesHarness(main.dispatcher)
    }

    @AfterTest
    fun tearDown() = main.reset()

    @Test
    fun theAssignedScholarshipAndThisYearsPayoutsByMonthWithTheirTotals() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json", "scholarship-assignments.json")

        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        val shown = state.content as ScholarshipContent.Shown
        assertEquals(
            listOf(
                AssignedCard(
                    id = "assigned-0",
                    amount = rubles("3${NBSP}000"),
                    periods = listOf(
                        UiText.Res(FinancesStrings.scholarship_period, listOf("1 сентября 2026", "31 января 2027")),
                        UiText.Res(FinancesStrings.scholarship_period_from, listOf("1 февраля 2027")),
                    ),
                ),
            ),
            shown.assigned,
        )
        assertEquals(
            listOf(
                PayoutMonth("2026-10", UiText.Dynamic("Октябрь 2026"), rubles("4${NBSP}321,50"), listOf(row("2026-10-26", "26 октября", "4${NBSP}321,50"))),
                PayoutMonth("2026-09", UiText.Dynamic("Сентябрь 2026"), rubles("3${NBSP}000"), listOf(row("2026-09-25", "25 сентября", "3${NBSP}000"))),
            ),
            shown.months,
        )
        val past = checkNotNull(shown.pastYears)
        assertFalse(past.expanded)
        assertEquals(UiText.Res(CoreStrings.contract_past_years_collapsed), past.state)
        assertEquals(listOf(UiText.Res(CoreStrings.contract_academic_year, listOf("2025", "2026"))), past.years.map { it.title })
        assertEquals(listOf("2026-06"), past.years.single().months.map { it.id })
        assertFalse(shown.noPayouts)
        assertNull(state.stale)
        assertEquals(listOf(FinancesHarness.PAYOUTS, FinancesHarness.ASSIGNMENTS), harness.paths())
    }

    @Test
    fun aPayoutUnfoldsItsAccrualsAndOneWithoutABreakdownShowsWhatReachedTheAccount() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        val viewModel = viewModel().also { advanceUntilIdle() }

        viewModel.togglePayout("2026-10-26")
        viewModel.togglePayout("2026-09-25")
        advanceUntilIdle()

        val months = (viewModel.uiState.value.content as ScholarshipContent.Shown).months
        val october = months[0].payouts.single()
        assertTrue(october.expanded)
        assertEquals(UiText.Res(CoreStrings.contract_past_years_expanded), october.state)
        assertEquals(
            listOf(
                AccrualLine(UiText.Dynamic("Синтетическая академическая стипендия"), rubles("3${NBSP}000")),
                AccrualLine(UiText.Dynamic("Синтетическая надбавка"), rubles("1${NBSP}321,50")),
            ),
            october.accruals,
        )
        assertEquals(listOf(AccrualLine(UiText.Dynamic("Синтетическая выплата"), rubles("3${NBSP}000"))), months[1].payouts.single().accruals)

        viewModel.togglePayout("2026-10-26")
        advanceUntilIdle()
        val folded = (viewModel.uiState.value.content as ScholarshipContent.Shown).months[0].payouts.single()
        assertFalse(folded.expanded)
        assertEquals(emptyList(), folded.accruals)
    }

    @Test
    fun pastYearsUnfoldOnAToggle() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        val viewModel = viewModel().also { advanceUntilIdle() }

        viewModel.togglePastYears()
        advanceUntilIdle()

        val past = checkNotNull((viewModel.uiState.value.content as ScholarshipContent.Shown).pastYears)
        assertTrue(past.expanded)
        assertEquals(UiText.Res(CoreStrings.contract_past_years_expanded), past.state)
    }

    @Test
    fun withoutAnyAssignedScholarshipThePayoutsStandAlone() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json", "scholarship-empty.json")

        val shown = viewModel().also { advanceUntilIdle() }.uiState.value.content as ScholarshipContent.Shown

        assertEquals(emptyList(), shown.assigned)
        assertEquals(listOf("2026-10", "2026-09"), shown.months.map { it.id })
    }

    @Test
    fun anAssignedScholarshipBeforeItsFirstPayoutSaysSo() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-empty.json", "scholarship-assignments.json")

        val shown = viewModel().also { advanceUntilIdle() }.uiState.value.content as ScholarshipContent.Shown

        assertEquals(1, shown.assigned.size)
        assertEquals(emptyList(), shown.months)
        assertNull(shown.pastYears)
        assertTrue(shown.noPayouts)
    }

    @Test
    fun noPayoutAndNoAssignedScholarshipIsTheEmptyScreen() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-empty.json", "scholarship-empty.json")

        assertEquals(ScholarshipContent.Empty, viewModel().also { advanceUntilIdle() }.uiState.value.content)
    }

    @Test
    fun aFailedAssignmentsCallKeepsTheStoredOnesAndNeverFailsTheRefresh() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json", "error.json")
        val first = harness.scholarshipRepository().refresh()
        assertTrue(first is AppResult.Success)
        assertEquals(emptyList(), first.value.assignments)

        harness.scholarship("scholarship-payouts.json", "scholarship-assignments.json")
        harness.scholarshipRepository().refresh()
        harness.scholarship("scholarship-payouts.json", "error.json")
        val kept = harness.scholarshipRepository().refresh()

        assertTrue(kept is AppResult.Success)
        assertEquals(1, kept.value.assignments.size)
    }

    @Test
    fun offlineAfterARestartTheStoredAnswerShowsWithItsAge() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json", "scholarship-assignments.json")
        viewModel().also { advanceUntilIdle() }

        harness.offline = true
        harness.clock.advanceBy(2.hours)
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(listOf("2026-10", "2026-09"), (state.content as ScholarshipContent.Shown).months.map { it.id })
        assertEquals(UiText.Res(CoreStrings.common_updated_hours, listOf(2)), state.stale)
    }

    @Test
    fun anItmoErrorKeepsTheLastAnswerAndAPullThatWorksDropsTheAge() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        viewModel().also { advanceUntilIdle() }
        harness.scholarship("error.json")
        harness.clock.advanceBy(3.days)

        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(UiText.Plural(CorePlurals.common_updated_days, 3, listOf(3)), viewModel.uiState.value.stale)
        assertTrue(viewModel.uiState.value.content is ScholarshipContent.Shown)

        harness.scholarship("scholarship-empty.json")
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.stale)
        assertEquals(ScholarshipContent.Empty, viewModel.uiState.value.content)
    }

    @Test
    fun withNothingStoredAFailureIsTheScreenAndARetryLoads() = runTest(main.dispatcher) {
        harness.offline = true
        val viewModel = viewModel().also { advanceUntilIdle() }
        assertEquals(ScholarshipContent.Failed(AppError.Network.toUiText()), viewModel.uiState.value.content)

        harness.offline = false
        harness.scholarship("scholarship-payouts.json")
        viewModel.refresh(RefreshMode.Force)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.content is ScholarshipContent.Shown)
    }

    @Test
    fun anAnswerThatCannotBeStoredIsAFailure() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        // A directory where the new file goes: the write fails as a full or broken disk would.
        harness.files.createDirectories("/no-backup/finances/scholarship.json.new".toPath())

        val failure = harness.scholarshipRepository().refresh() as AppResult.Failure

        assertTrue(failure.error is AppError.Unknown)
    }

    @Test
    fun theMaskedAccountAndTheCommentAreNeverStoredNorShown() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts-new.json", "scholarship-assignments.json")
        val viewModel = viewModel().also { advanceUntilIdle() }
        listOf("2026-11-06", "2026-11-05", "2026-10-26", "2026-09-25").forEach(viewModel::togglePayout)
        viewModel.togglePastYears()
        advanceUntilIdle()

        val stored = harness.files.read("/no-backup/finances/scholarship.json".toPath()) { readUtf8() }
        val shown = viewModel.uiState.value.toString()
        for (text in listOf(stored, shown)) {
            assertFalse("40817" in text, text)
            assertFalse("9876" in text, text)
            assertFalse("***" in text, text)
            assertFalse("комментарий" in text, text)
        }
        assertTrue("Синтетическая поддержка" in shown)
    }

    @Test
    fun signOutLeavesNothingOnTheDeviceButTheTuitionsFile() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        harness.files.createDirectories("/no-backup/finances".toPath())
        harness.files.write("/no-backup/finances/tuition.json".toPath()) { writeUtf8("{}") }
        val repository = harness.scholarshipRepository()
        repository.refresh()

        repository.clearSessionData()
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(ScholarshipContent.Failed(AppError.Network.toUiText()), state.content)
        assertFalse(harness.files.exists("/no-backup/finances/scholarship.json".toPath()))
        assertTrue(harness.files.exists("/no-backup/finances/tuition.json".toPath()))
    }

    @Test
    fun anAnswerThatLandsAfterSignOutIsDropped() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        val repository = harness.scholarshipRepository()
        harness.beforeAnswer = { repository.clearSessionData() }

        repository.refresh()
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(ScholarshipContent.Failed(AppError.Network.toUiText()), state.content)
    }

    @Test
    fun anotherAccountsAnswerIsNotShown() = runTest(main.dispatcher) {
        harness.scholarship("scholarship-payouts.json")
        viewModel().also { advanceUntilIdle() }

        harness.isu = 100002
        harness.offline = true
        val state = viewModel().also { advanceUntilIdle() }.uiState.value

        assertEquals(ScholarshipContent.Failed(AppError.Network.toUiText()), state.content)
    }

    private fun viewModel() = ScholarshipViewModel(harness.scholarshipRepository(), harness.time)

    private fun rubles(digits: String) = UiText.Res(CoreStrings.payment_money, listOf(digits))

    private fun row(id: String, date: String, amount: String) = PayoutRow(
        id = id,
        date = UiText.Dynamic(date),
        amount = rubles(amount),
        expanded = false,
        state = UiText.Res(CoreStrings.contract_past_years_collapsed),
        accruals = emptyList(),
    )

    private companion object {
        const val NBSP = "\u00A0"
    }
}
