package dev.alllexey.itmowidgets.feature.recordbook.presentation.sheets

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alllexey.itmowidgets.core.navigation.SheetScoresArgs
import dev.alllexey.itmowidgets.core.navigation.SheetScoresArgs.Step
import dev.alllexey.itmowidgets.core.presentation.EventQueue
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.resources.SubjectLinkStatus
import dev.alllexey.itmowidgets.core.resources.SubjectLinksRepository
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.RowSearch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCell
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCellRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetColumnRef
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetColumns
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetFormula
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetFormulas
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetHeaders
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetInspection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetReading
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRowMatch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRows
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRule
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRuleResult
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRulesRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScore
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScoreRules
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetScoresRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTab
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTabGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalDecision
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalPick
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotals
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalChoice
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalConfidence
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Connects the own total of a public Google Sheet, or picks another total of the connected one: a cell, a sum of
 * columns, or Backend's AI rule for a sheet shared with a flow or everybody. The downloaded workbook lives only here,
 * never in the saved state: after process death the sheet is downloaded again.
 */
class SheetScoresViewModel(
    handle: SavedStateHandle,
    private val repository: SheetScoresRepository,
    private val rules: SheetRulesRepository,
    private val links: SubjectLinksRepository,
) : ViewModel() {
    val scope = ResourceScope(
        checkNotNull(handle[SheetScoresArgs.SUBJECT_ID]),
        checkNotNull(handle[SheetScoresArgs.SUBJECT_NAME]),
        checkNotNull(handle[SheetScoresArgs.PERIOD_KEY]),
    )
    private val url: String = checkNotNull(handle[SheetScoresArgs.URL])
    val step: Step = Step.valueOf(checkNotNull(handle[SheetScoresArgs.STEP]))
    private var linkId: String? = handle[SheetScoresArgs.LINK_ID]

    private val _state = MutableStateFlow<SheetScoresUiState>(SheetScoresUiState.Loading)
    val uiState: StateFlow<SheetScoresUiState> = _state.asStateFlow()
    private val eventQueue = EventQueue<SheetScoresEvent>()
    val events: Flow<SheetScoresEvent> = eventQueue.events

    private var workbook: SheetWorkbook? = null
    /** The own row in every tab where it is, for the cells being picked from. */
    private var matches: List<SheetRowMatch> = emptyList()
    /** One action at a time: a second tap while one runs is ignored. */
    private var job: Job? = null
    /**
     * The stored rule's read on opening, or an ask and its polling; it runs beside the manual pick and stops with the
     * view model. An ask replaces the read.
     */
    private var aiJob: Job? = null
    /** The AI rule's own row and totals over this workbook while its result is known. */
    private var proposal: Pair<SheetRowMatch, SheetTotalPick>? = null
    /** The connected formula when the AI made it: the same rule read again is that total, not another one. */
    private var connectedAi: SheetFormula? = null
    /** The columns of the connected hand-made sum: the same columns added again are that total, not another one. */
    private var connectedSum: List<SheetCell> = emptyList()

    init {
        start()
    }

    /**
     * Downloads the sheet again (the retry button; every mode does the same). Ignored while an action runs: sheet
     * actions go one at a time, so a refresh never replaces a pick or a save in flight.
     */
    fun refresh(mode: RefreshMode) {
        if (job?.isActive == true) return
        start()
    }

    fun pickRow(match: SheetRowMatch) = act {
        val book = workbook ?: return@act
        val others = book.tabs.filter { it.tab != match.tab }
            .mapNotNull { SheetRows.locate(it, match.key, match.kind, match.keyColumn, match.occurrence) }
        choose(book, listOf(match) + others)
    }

    fun pickTab(tab: SheetTab) {
        if (job?.isActive == true) return
        val grid = workbook?.tabs?.firstOrNull { it.tab == tab } ?: return
        _state.value = SheetScoresUiState.PickTabRow(tab, SheetRows.options(grid))
    }

    /** A total of the overview (a row or the AI card) becomes the chosen one; nothing is saved before [save]. */
    fun select(option: TotalOption) = review { it.copy(selection = option) }

    /** `Выбрать столбец`: every column of the own row. */
    fun openColumns() = review { it.copy(page = TotalPage.COLUMNS) }

    /** `Сложить столбцы`: the columns with points to add up. */
    fun openSum() = review { it.copy(page = TotalPage.SUM) }

    /** A column of the list joins the totals of the overview as the chosen one and the overview returns. */
    fun pickColumn(cell: SheetCell) = review {
        it.copy(selection = TotalOption.Column(cell), picked = (it.picked + cell).distinct(), page = TotalPage.OVERVIEW)
    }

    /** Adds [cell] to the sum being made or takes it out; the own sum follows live. */
    fun toggleSum(cell: SheetCell) = review { review ->
        review.withSum(if (cell in review.summed) review.summed - cell else review.summed + cell)
    }

    /** `Готово` of the sum page: the sum joins the totals of the overview as the chosen one and the overview returns. */
    fun finishSum() = review { review ->
        val text = review.sumText
        if (!review.canFinishSum || text == null) return@review review
        if (review.current == TotalOption.Saved && review.summed.toSet() == connectedSum.toSet()) {
            return@review review.copy(selection = TotalOption.Saved, page = TotalPage.OVERVIEW)
        }
        val made = TotalOption.Sum(review.summed, review.sum, text)
        review.copy(selection = made, made = made, page = TotalPage.OVERVIEW)
    }

    /** Back inside the sheet ([canGoBack]): a column page to the overview, a tab's rows to the tabs. */
    fun back() {
        if (job?.isActive == true) return
        _state.update { state ->
            when {
                state is SheetScoresUiState.PickTotal && state.page != TotalPage.OVERVIEW -> state.copy(page = TotalPage.OVERVIEW)
                state is SheetScoresUiState.PickTabRow -> workbook?.let { SheetScoresUiState.PickTab(tabsWithStudents(it)) } ?: state
                else -> state
            }
        }
    }

    /** The footer's button: saves the chosen total, or closes when it is what is saved already. */
    fun save() = act {
        val review = _state.value as? SheetScoresUiState.PickTotal ?: return@act
        when (review.action) {
            TotalAction.DONE -> _state.value = SheetScoresUiState.Done
            TotalAction.SAVE -> when (val option = review.selection) {
                is TotalOption.Column -> {
                    val row = matches.firstOrNull { it.tab == option.cell.tab } ?: return@act
                    val choice = if (option.cell == review.decision?.total) TotalChoice.AUTO else TotalChoice.MANUAL
                    save(row, directPick(option.cell, choice), fallback = review)
                }
                is TotalOption.Sum -> {
                    val row = matches.firstOrNull { it.tab == option.cells.first().tab } ?: return@act
                    val formula = SheetFormula.sum(option.cells.map(::refOf))
                    save(row, SheetTotalPick(formula, TotalChoice.MANUAL, reading(formula)), fallback = review)
                }
                TotalOption.Ai -> proposal?.let { (row, pick) -> save(row, pick, fallback = review) }
                TotalOption.Saved, null -> Unit
            }
            TotalAction.FINISH_SUM, null -> Unit
        }
    }

    /**
     * `Посчитать с ИИ` or `Пересчитать с ИИ`, the only way to ask Backend for an analysis (`POST`): polls until the rule
     * is ready and no longer being checked, it fails or [AI_TIMEOUT] passes (a stale rule then stays). Choosing the AI's
     * total or opening the sheet again never asks: the stored rule is read on opening ([readStoredRule]).
     */
    fun analyze() {
        val link = linkId ?: return
        val review = _state.value as? SheetScoresUiState.PickTotal ?: return
        if (!review.ai.canAsk || review.ai == SheetAiState.Running) return
        aiJob?.cancel()
        val known = proposal?.second?.formula ?: connectedAi
        _state.update { if (it is SheetScoresUiState.PickTotal) it.copy(ai = SheetAiState.Running, aiUnchanged = false) else it }
        aiJob = viewModelScope.launch {
            var result = rules.request(link)
            var waited = 0.seconds
            while (result.unsettled && waited < AI_TIMEOUT) {
                delay(AI_POLL)
                waited += AI_POLL
                result = rules.state(link)
            }
            asked(result, known)
        }
    }

    private fun start() = act {
        _state.value = SheetScoresUiState.Loading
        when (step) {
            Step.CONNECT -> connect()
            Step.TOTAL -> changeTotal()
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        job = viewModelScope.launch { block() }
    }

    /** Changes the review while no action runs. */
    private fun review(change: (SheetScoresUiState.PickTotal) -> SheetScoresUiState.PickTotal) {
        if (job?.isActive == true) return
        _state.update { if (it is SheetScoresUiState.PickTotal) change(it) else it }
    }

    /** Still worth polling after an ask: nothing yet, or a stale rule Backend is checking again. */
    private val SheetRuleResult.unsettled: Boolean
        get() = this == SheetRuleResult.Pending || (this is SheetRuleResult.Ready && checking)

    /**
     * The rule Backend already has for this sheet (`GET`, never an analysis): a known rule is on the AI card at once,
     * and the chosen total while nothing else is. Explain an ineligible link, but ignore transient read errors.
     */
    private fun readStoredRule() {
        val link = linkId ?: return
        if ((_state.value as? SheetScoresUiState.PickTotal)?.ai != SheetAiState.Offer) return
        aiJob = viewModelScope.launch {
            val result = when (val answer = rules.state(link)) {
                SheetRuleResult.LinkUnavailable, SheetRuleResult.NotSheet -> {
                    _state.update {
                        if (it is SheetScoresUiState.PickTotal && it.ai == SheetAiState.Offer) it.copy(ai = failure(answer)) else it
                    }
                    return@launch
                }
                is SheetRuleResult.Ready -> propose(answer.rule) ?: return@launch
                else -> return@launch
            }
            _state.update {
                if (it !is SheetScoresUiState.PickTotal || it.ai != SheetAiState.Offer) return@update it
                it.copy(aiRule = result, selection = it.selection ?: TotalOption.Ai.takeUnless { result.connected })
            }
        }
    }

    /**
     * The answer to the first ask is chosen at once: the viewer asked for it. Asking again keeps the choice: the AI's
     * total stays chosen (the connected total when it is the same rule), another total stays as it is. A failure keeps
     * the rule known before; [known] tells a formula that did not change.
     */
    private fun asked(result: SheetRuleResult, known: SheetFormula?) {
        val rule = (result as? SheetRuleResult.Ready)?.rule
        val proposed = rule?.let(::propose)
        _state.update { state ->
            if (state !is SheetScoresUiState.PickTotal) return@update state
            when {
                proposed != null -> {
                    val before = state.aiOption
                    val answered = state.copy(
                        ai = SheetAiState.Offer,
                        aiRule = proposed,
                        aiUnchanged = known != null && known == proposal?.second?.formula,
                    )
                    val other = before != null && state.selection != null && state.selection != before
                    answered.copy(selection = if (other) state.selection else answered.aiOption)
                }
                rule != null -> state.copy(ai = failed(RecordbookStrings.sheet_ai_not_applicable))
                else -> state.copy(ai = failure(result))
            }
        }
    }

    private fun SheetScoresUiState.PickTotal.withSum(summed: List<SheetCell>) = copy(
        summed = summed,
        sum = sumOf(summed),
        sumText = summed.takeIf { it.isNotEmpty() }?.let { SheetFormulaText.describe(SheetFormula.sum(it.map(::refOf))) },
    )

    private fun tabsWithStudents(book: SheetWorkbook): List<SheetTab> =
        book.tabs.filter { SheetRows.options(it).isNotEmpty() }.map { it.tab }

    private suspend fun connect() {
        val ready = when (val inspection = repository.inspect(url)) {
            is SheetInspection.Failed -> return fail(inspection.status)
            is SheetInspection.Ready -> inspection
        }
        val book = ready.workbook.also { workbook = it }
        when (val search = ready.search) {
            is RowSearch.Found -> choose(book, search.matches)
            is RowSearch.Ambiguous -> _state.value = SheetScoresUiState.PickRow(search.candidates)
            RowSearch.NotFound -> _state.value = SheetScoresUiState.PickTab(tabsWithStudents(book))
        }
    }

    private suspend fun changeTotal() {
        val score = repository.observe().first().firstOrNull { it.scope.key == scope.key }
            ?: return run { _state.value = SheetScoresUiState.Done }
        if (linkId == null) linkId = score.linkId
        val book = when (val inspection = repository.inspect(score.url)) {
            is SheetInspection.Failed -> return fail(inspection.status)
            is SheetInspection.Ready -> inspection.workbook.also { workbook = it }
        }
        matches = book.tabs.mapNotNull {
            SheetRows.locate(it, score.rowKey, score.keyKind, score.keyColumn, score.rowOccurrence)
        }
        if (matches.isEmpty()) return fail(SheetStatus.ROW_NOT_FOUND)
        val cells = cellsOf(book, matches)
        val computed = score.formula as? SheetFormula.Computed
        val saved = computed?.let {
            val reading = reading(it, score.official)
            SheetSavedTotal(SheetFormulaText.describe(it), reading.value, reading.official)
        }
        val current = current(book, score, cells)?.let(TotalOption::Column) ?: saved?.let { TotalOption.Saved }
        connectedAi = score.formula.takeIf { score.choice == TotalChoice.AI && current != null }
        // A hand-made sum opens its columns again on the sum page.
        val summed = computed?.takeIf { score.choice == TotalChoice.MANUAL }?.cells.orEmpty()
            .mapNotNull { ref ->
                val tab = cells.filter { it.tab.gid == ref.gid }
                tab.firstOrNull { it.headerPath == ref.column.headerPath } ?: tab.firstOrNull { it.column == ref.column.index }
            }
        connectedSum = summed.takeIf { it.size == computed?.cells?.size }.orEmpty()
        _state.value = review(book, cells, current, decide(book, matches), score.choice, saved).withSum(summed)
        readStoredRule()
    }

    /** The cells of [rows]; an automatic total is saved at once, otherwise the viewer picks it. */
    private suspend fun choose(book: SheetWorkbook, rows: List<SheetRowMatch>) {
        matches = rows
        val cells = cellsOf(book, rows)
        val decision = decide(book, rows)
        if (decision == null || step == Step.TOTAL) {
            _state.value = review(book, cells, null, decision, null, null)
            readStoredRule()
            return
        }
        val row = rows.first { it.tab == decision.total.tab }
        save(row, directPick(decision.total, autoChoice(decision)), fallback = review(book, cells, null, decision, null, null))
    }

    private suspend fun review(
        book: SheetWorkbook,
        cells: List<SheetCell>,
        current: TotalOption?,
        decision: SheetTotalDecision?,
        choice: TotalChoice?,
        saved: SheetSavedTotal?,
    ) = SheetScoresUiState.PickTotal(
        cells = cells,
        selection = current ?: decision?.total?.let(TotalOption::Column),
        current = current,
        decision = decision,
        choice = choice,
        saved = saved,
        columns = columnsOf(book, cells),
        ai = initialAi(),
    )

    // The owner sees an edit immediately, but Backend analyses only the approved revision, possibly another URL.
    // Look up the exact link, including a stored connection's id. Never infer moderation from a missing link.
    private suspend fun initialAi(): SheetAiState {
        val id = linkId ?: return SheetAiState.Hidden
        if (!rules.available()) return SheetAiState.Hidden
        return when (links.peek(scope)?.mine?.firstOrNull { it.id == id }?.status) {
            SubjectLinkStatus.PENDING -> blocked(RecordbookStrings.sheet_ai_under_review)
            SubjectLinkStatus.HIDDEN, SubjectLinkStatus.REJECTED -> blocked(RecordbookStrings.sheet_ai_link_unavailable)
            SubjectLinkStatus.PRIVATE -> SheetAiState.Hidden
            SubjectLinkStatus.PUBLISHED, null -> SheetAiState.Offer
        }
    }

    private fun decide(book: SheetWorkbook, rows: List<SheetRowMatch>): SheetTotalDecision? =
        SheetTotals.decide(book.tabs.filter { tab -> rows.any { it.tab == tab.tab } }, rows)

    private fun autoChoice(decision: SheetTotalDecision): TotalChoice =
        if (decision.confidence == TotalConfidence.LOW) TotalChoice.AUTO_CHECK else TotalChoice.AUTO

    /** One cell as the total, its value as the sheet shows it. */
    private fun directPick(cell: SheetCell, choice: TotalChoice) =
        SheetTotalPick(SheetFormula.Direct(refOf(cell)), choice, SheetReading(cell.value.ifEmpty { null }, SheetStatus.OK))

    /** A failed write keeps [fallback] on screen and says so. */
    private suspend fun save(row: SheetRowMatch, total: SheetTotalPick, fallback: SheetScoresUiState) {
        val result = when (step) {
            Step.CONNECT -> repository.connect(scope, url, row, total, linkId)
            Step.TOTAL -> repository.changeTotal(scope, row, total, linkId)
        }
        when (result) {
            is AppResult.Success -> _state.value = SheetScoresUiState.Done
            is AppResult.Failure -> {
                _state.value = fallback
                eventQueue.send(SheetScoresEvent.SaveFailed(result.error.toUiText()))
            }
        }
    }

    private fun failure(result: SheetRuleResult): SheetAiState = when (result) {
        is SheetRuleResult.Ready -> failed(RecordbookStrings.sheet_ai_not_applicable)
        SheetRuleResult.Pending -> failed(RecordbookStrings.sheet_ai_timeout)
        SheetRuleResult.Insufficient -> failed(RecordbookStrings.sheet_ai_insufficient)
        SheetRuleResult.Failed -> failed(RecordbookStrings.sheet_ai_failed)
        SheetRuleResult.LinkUnavailable -> blocked(RecordbookStrings.sheet_ai_link_unavailable)
        SheetRuleResult.NotSheet -> blocked(RecordbookStrings.sheet_ai_not_sheet)
        SheetRuleResult.Unavailable -> failed(RecordbookStrings.sheet_ai_unavailable)
        SheetRuleResult.RateLimited -> failed(RecordbookStrings.sheet_ai_rate_limited)
        SheetRuleResult.Offline -> failed(RecordbookStrings.sheet_scores_offline)
    }

    private fun failed(key: String) = SheetAiState.Failed(UiText.Res(key))

    private fun blocked(key: String) = SheetAiState.Failed(UiText.Res(key), retryable = false)

    /**
     * The rule over this workbook and the own row, remembered for [save]; null (nothing remembered) for a rule naming a
     * tab, row or column that is not here.
     */
    private fun propose(rule: SheetRule): SheetAiProposal? {
        val book = workbook ?: return null
        val route = rule.mainFor(book, matches) ?: return null
        val row = matches.firstOrNull { it.tab == route.tabIn(book) } ?: return null
        val main = route.formula(book, matches) ?: return null
        val officialRoute = rule.officialFor(route, book)
        val official = officialRoute?.formula(book, matches)
        val reading = reading(main, official)
        if (reading.status != SheetStatus.OK) return null
        val summary = rule.summary.ifBlank { route.explanation }
        proposal = row to SheetTotalPick(main, TotalChoice.AI, reading, official, summary)
        return SheetAiProposal(
            formula = SheetFormulaText.describe(main),
            value = reading.value,
            official = reading.official,
            hasOfficial = official != null,
            summary = summary,
            warnings = (route.warnings + officialRoute?.warnings.orEmpty()).distinct(),
            connected = main == connectedAi,
        )
    }

    /** [formula] (and [official]) over the downloaded workbook, as a later reading of the connection would read it. */
    private fun reading(formula: SheetFormula, official: SheetFormula? = null): SheetReading {
        val book = workbook ?: return SheetReading(null, SheetStatus.ROW_NOT_FOUND)
        val own = matches.firstOrNull() ?: return SheetReading(null, SheetStatus.ROW_NOT_FOUND)
        val cells = SheetScoreRules.OwnCells(
            book.tabs.associate { it.tab.gid to it.grid }, own.key, own.kind, own.keyColumn, own.occurrence,
        )
        val main = SheetFormulas.evaluate(formula, cells::read)
        return main.copy(official = official?.let { SheetFormulas.evaluate(it, cells::read).value })
    }

    private fun sumOf(cells: List<SheetCell>): String? =
        if (cells.isEmpty()) null else reading(SheetFormula.sum(cells.map(::refOf))).value

    private fun refOf(cell: SheetCell) = SheetCellRef(cell.tab.gid, SheetColumnRef(cell.headerPath, cell.column))

    private fun cellsOf(book: SheetWorkbook, rows: List<SheetRowMatch>): List<SheetCell> =
        book.tabs.flatMap { tab -> rows.filter { it.tab == tab.tab }.flatMap { SheetTotals.cells(tab, it) } }

    private fun columnsOf(book: SheetWorkbook, cells: List<SheetCell>): List<SheetColumnOption> {
        val stats = book.tabs.mapNotNull { tab ->
            matches.firstOrNull { it.tab == tab.tab }?.let { tab.tab to SheetColumns.stats(tab, it) }
        }.toMap()
        return cells.mapNotNull { cell -> stats[cell.tab]?.getOrNull(cell.column)?.let { SheetColumnOption(cell, it) } }
    }

    /** The connected total in its tab, found by its header path as a reading would; null for a computed total. */
    private fun current(book: SheetWorkbook, score: SheetScore, cells: List<SheetCell>): SheetCell? {
        val ref = (score.formula as? SheetFormula.Direct)?.cell ?: return null
        val tab: SheetTabGrid = book.tabs.firstOrNull { it.tab.gid == ref.gid } ?: return null
        val row = matches.firstOrNull { it.tab == tab.tab } ?: return null
        val first = SheetHeaders.firstDataRow(tab.grid, row.row, row.keyColumn, row.kind)
        val column = SheetTotals.find(SheetHeaders.paths(tab.grid, first, row.keyColumn), ref.column, tab.grid.width)
        return cells.firstOrNull { it.tab == tab.tab && it.column == column }
    }

    private fun fail(status: SheetStatus) {
        _state.value = SheetScoresUiState.Failed(status)
    }

    private companion object {
        val AI_POLL = 4.seconds
        val AI_TIMEOUT = 3.minutes
    }
}
