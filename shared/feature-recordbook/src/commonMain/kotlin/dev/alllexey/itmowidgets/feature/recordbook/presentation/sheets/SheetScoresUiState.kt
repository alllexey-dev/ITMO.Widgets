package dev.alllexey.itmowidgets.feature.recordbook.presentation.sheets

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetCell
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetColumnStats
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetHeaders
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetRowMatch
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetStatus
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTab
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotalDecision
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTotals
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalChoice
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalConfidence
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.TotalReason
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.columnName
import dev.alllexey.itmowidgets.shared.feature.recordbook.RecordbookStrings

sealed interface SheetScoresUiState {
    data object Loading : SheetScoresUiState
    /** Several rows look like the viewer's. */
    data class PickRow(val candidates: List<SheetRowMatch>) : SheetScoresUiState
    /** No row was found: the tabs with students to look in. */
    data class PickTab(val tabs: List<SheetTab>) : SheetScoresUiState
    /** The rows of the tab picked in [PickTab]; back returns to the tabs. */
    data class PickTabRow(val tab: SheetTab, val rows: List<SheetRowMatch>) : SheetScoresUiState

    /**
     * The total: what is [selection] now (null while nothing is), what is [current]ly saved (null while connecting),
     * how the current one was [choice]n, the automatic [decision] (null without a total header) and a saved computed
     * total in words ([saved]). [page] is the overview, the column list or the columns to add: [summed] is the sum
     * being made there with its own [sum] and [sumText], [made] the last finished one and [picked] the columns picked
     * from the list, all rows of the overview until the sheet closes. [cells] is the own row by tab, [columns] describe
     * each cell. [ai] is where asking the AI stands, [aiRule] its last result over this sheet (the stored rule read on
     * opening, or the answer to the last ask), kept when a later ask fails; [aiUnchanged] when the last ask gave the
     * formula already known.
     */
    data class PickTotal(
        val cells: List<SheetCell>,
        val selection: TotalOption?,
        val current: TotalOption? = null,
        val decision: SheetTotalDecision? = null,
        val choice: TotalChoice? = null,
        val saved: SheetSavedTotal? = null,
        val columns: List<SheetColumnOption> = emptyList(),
        val ai: SheetAiState = SheetAiState.Hidden,
        val aiRule: SheetAiProposal? = null,
        val aiUnchanged: Boolean = false,
        val page: TotalPage = TotalPage.OVERVIEW,
        val summed: List<SheetCell> = emptyList(),
        val sum: String? = null,
        val sumText: UiText? = null,
        val made: TotalOption.Sum? = null,
        val picked: List<SheetCell> = emptyList(),
    ) : SheetScoresUiState {

        /** The automatic total while it waits for a check: connected as one, or unsure and not confirmed. */
        private val unsureTotal: SheetCell?
            get() = decision?.takeIf {
                choice == TotalChoice.AUTO_CHECK || (it.confidence == TotalConfidence.LOW && choice != TotalChoice.AUTO)
            }?.total

        /**
         * The total the AI card stands for: the AI's last rule, or the connected total when the AI made it (the same
         * rule read again is that total); null while the AI has nothing to choose.
         */
        val aiOption: TotalOption?
            get() = when {
                aiRule?.connected == false -> TotalOption.Ai
                choice == TotalChoice.AI -> current
                else -> null
            }

        /**
         * `Ваш итог` on top, always the same three lines: the value of the selection and where it comes from, or a
         * dash and why nothing is chosen (the own row is empty, or the sheet has no total header).
         */
        val hero: SheetTotalHero
            get() = when (val option = selection) {
                is TotalOption.Column -> SheetTotalHero(option.cell.value.ifEmpty { null }, columnSource(option.cell))
                is TotalOption.Sum -> SheetTotalHero(option.value, option.text)
                TotalOption.Saved -> saved?.let { SheetTotalHero(it.value, it.formula) }
                TotalOption.Ai -> aiRule?.let { SheetTotalHero(it.value, it.formula) }
                null -> null
            } ?: SheetTotalHero(
                value = null,
                source = UiText.Res(
                    if (cells.none { it.value.isNotEmpty() }) RecordbookStrings.sheet_total_none_empty else RecordbookStrings.sheet_total_none_reason,
                ),
            )

        /**
         * The AI's card, first under `Откуда брать итог` and never among the rows: the offer, the wait or why an ask
         * gave nothing while there is no rule, then the rule as a total to choose with its details and `Пересчитать`.
         * Null without the AI for this sheet and without a connected AI total.
         */
        val aiCard: SheetAiCard?
            get() {
                val option = aiOption
                val running = ai == SheetAiState.Running
                val failure = (ai as? SheetAiState.Failed)?.text
                val ask = SheetAiAsk(again = option != null, running = running).takeIf { ai.canAsk }
                if (option == null) {
                    if (ask == null && failure == null) return null
                    val line = failure ?: UiText.Res(if (running) RecordbookStrings.sheet_ai_running else RecordbookStrings.sheet_ai_offer_note)
                    return SheetAiCard(option = null, selected = false, subtitle = line, value = null, ask = ask)
                }
                val rule = aiRule
                val cell = (option as? TotalOption.Column)?.cell
                val official = if (rule != null) (rule.official ?: EMPTY).takeIf { rule.hasOfficial } else saved?.official
                return SheetAiCard(
                    option = option,
                    selected = option == selection,
                    subtitle = rule?.formula ?: cell?.let(::title) ?: saved?.formula ?: return null,
                    value = if (rule != null) rule.value else if (cell != null) cell.value.ifEmpty { null } else saved?.value,
                    official = official?.let { UiText.Res(RecordbookStrings.sheet_scores_official, listOf(it)) },
                    status = when {
                        running -> UiText.Res(RecordbookStrings.sheet_ai_running)
                        failure != null -> failure
                        aiUnchanged -> UiText.Res(RecordbookStrings.sheet_ai_unchanged)
                        else -> null
                    },
                    details = listOf(UiText.Res(RecordbookStrings.sheet_total_ai_note)) +
                        (listOfNotNull(rule?.summary?.takeIf(String::isNotBlank)) + rule?.warnings.orEmpty()).map(UiText::Dynamic),
                    ask = ask,
                )
            }

        /**
         * The ready totals under the AI card, each in its place whatever is selected: the automatic total and other
         * total columns with points, the connected and the picked columns, the saved computed total and the sum made
         * here. A tap moves the mark and nothing else.
         */
        val totals: List<SheetTotalRow>
            get() {
                val ai = aiOption
                val found = (listOfNotNull(decision?.total) + decision?.candidates.orEmpty().filter { SheetTotals.number(it.value) != null })
                    .filter { it.value.isNotEmpty() }
                    .distinctBy { it.tab to it.column }
                    .take(CANDIDATES)
                val cells = (found + listOfNotNull((current as? TotalOption.Column)?.cell) + picked + listOfNotNull((selection as? TotalOption.Column)?.cell))
                    .distinctBy { it.tab to it.column }
                    .filter { TotalOption.Column(it) != ai }
                val spansTabs = cells.map { it.tab }.distinct().size > 1
                val unsure = unsureTotal
                val columns = cells.map { cell ->
                    val parts = listOfNotNull(
                        UiText.Res(if (cell == decision?.total) RecordbookStrings.sheet_total_auto else RecordbookStrings.sheet_total_kind_column),
                        cell.tab.name.takeIf { spansTabs && it.isNotBlank() }?.let { UiText.Res(RecordbookStrings.sheet_total_tab, listOf(it)) },
                    )
                    SheetTotalRow(
                        option = TotalOption.Column(cell),
                        title = title(cell),
                        subtitle = parts.joined(),
                        value = cell.value.ifEmpty { EMPTY },
                        check = REASONS[decision?.reason]?.takeIf { cell == unsure }?.let(UiText::Res),
                    )
                }
                val computed = listOfNotNull(
                    saved?.takeIf { current == TotalOption.Saved && ai != TotalOption.Saved }?.let {
                        val kind = if (choice == TotalChoice.AI) RecordbookStrings.sheet_total_ai_previous else RecordbookStrings.sheet_total_kind_sum
                        SheetTotalRow(TotalOption.Saved, it.formula, UiText.Res(kind), it.value ?: EMPTY)
                    },
                    made?.let { SheetTotalRow(it, it.text, UiText.Res(RecordbookStrings.sheet_total_kind_sum), it.value ?: EMPTY) },
                )
                return (columns + computed).map { it.copy(selected = it.option == selection) }
            }

        /** The footer: save a new choice, close when nothing changes, finish a sum; none while nothing is chosen. */
        val action: TotalAction?
            get() = when {
                page == TotalPage.SUM -> TotalAction.FINISH_SUM
                page == TotalPage.COLUMNS || selection == null -> null
                selection == current && !(selection is TotalOption.Column && selection.cell == unsureTotal) -> TotalAction.DONE
                else -> TotalAction.SAVE
            }

        /** `Готово` of the sum page needs two columns at least. */
        val canFinishSum: Boolean get() = summed.size >= MIN_SUM

        /** The tabs of [cells] in order, for the tab switcher of the column pages. */
        val tabs: List<SheetTab> get() = cells.map { it.tab }.distinct()

        /** The columns of [tab] with a value for somebody, then those empty for everyone (folded). */
        fun filledColumns(tab: SheetTab): List<SheetColumnOption> = columns.filter { it.cell.tab == tab && !it.empty }
        fun emptyColumns(tab: SheetTab): List<SheetColumnOption> = columns.filter { it.cell.tab == tab && it.empty }

        /** The columns of [tab] that can be added: the own value is a number, or empty in a column of numbers. */
        fun sumColumns(tab: SheetTab): List<SheetColumnOption> = columns.filter { option ->
            val value = option.cell.value
            option.cell.tab == tab && (SheetTotals.number(value) != null || (value.isEmpty() && option.stats.max != null))
        }

        private companion object {
            const val CANDIDATES = 4
            const val MIN_SUM = 2
            val REASONS = mapOf(
                TotalReason.SEVERAL_TABS to RecordbookStrings.sheet_total_check_tabs,
                TotalReason.EMPTY_FOR_ALL to RecordbookStrings.sheet_total_check_empty,
                TotalReason.WEAK_HEADER to RecordbookStrings.sheet_total_check_weak,
                TotalReason.NOT_POINTS to RecordbookStrings.sheet_total_check_not_points,
            )
        }
    }

    data class Failed(val status: SheetStatus) : SheetScoresUiState
    data object Done : SheetScoresUiState
}

/** Back inside the sheet: from a column page to the overview, from a tab's rows to the tabs. */
val SheetScoresUiState.canGoBack: Boolean
    get() = this is SheetScoresUiState.PickTabRow || (this is SheetScoresUiState.PickTotal && page != TotalPage.OVERVIEW)

/** The parts of the total's step. */
enum class TotalPage { OVERVIEW, COLUMNS, SUM }

/** The footer's one button. */
enum class TotalAction { SAVE, DONE, FINISH_SUM }

/** A total the viewer can choose. */
sealed interface TotalOption {
    data class Column(val cell: SheetCell) : TotalOption
    /** Columns added up on the device: their own [value] and the formula in [text]. */
    data class Sum(val cells: List<SheetCell>, val value: String?, val text: UiText) : TotalOption
    /** The computed total saved before: a hand-made sum or an AI rule. */
    data object Saved : TotalOption
    /** The AI's last rule over this sheet ([SheetScoresUiState.PickTotal.aiRule]). */
    data object Ai : TotalOption
}

/** `Ваш итог` on top: the [value] (null is a dash) and its [source], or why there is none, in one line. */
data class SheetTotalHero(val value: String?, val source: UiText)

/**
 * A ready total of the list: what it is ([title], [subtitle]), its [value] as shown, whether it is the [selected] one
 * and what to [check] about an automatic total that is not sure.
 */
data class SheetTotalRow(
    val option: TotalOption,
    val title: UiText,
    val subtitle: UiText?,
    val value: String,
    val check: UiText? = null,
    val selected: Boolean = false,
)

/**
 * The AI's card (`Формула ИИ`). Without a rule [option] is null: [subtitle] is the offer, the wait or why the last ask
 * gave nothing. With one it is a total to choose: [subtitle] is the formula in words, [value] the own value (null is
 * a dash), [official] the teacher's total, [status] one line about an ask over the known rule (running, failed, the
 * same formula) and [details] what `Как считает` opens. [ask] is the card's button; null when the AI cannot be asked.
 */
data class SheetAiCard(
    val option: TotalOption?,
    val selected: Boolean,
    val subtitle: UiText,
    val value: String?,
    val official: UiText? = null,
    val status: UiText? = null,
    val details: List<UiText> = emptyList(),
    val ask: SheetAiAsk? = null,
)

/** The AI card's button: `Посчитать с ИИ`, or `Пересчитать` when a rule is known ([again]); [running] while Backend answers. */
data class SheetAiAsk(val again: Boolean, val running: Boolean)

/** What a failed reading says; null for [SheetStatus.OK]. */
fun SheetStatus.text(): UiText? = when (this) {
    SheetStatus.OK -> null
    SheetStatus.NETWORK -> UiText.Res(RecordbookStrings.sheet_scores_offline)
    SheetStatus.CLOSED -> UiText.Res(RecordbookStrings.sheet_scores_closed)
    SheetStatus.ROW_NOT_FOUND -> UiText.Res(RecordbookStrings.sheet_scores_row_not_found)
    SheetStatus.COLUMN_NOT_FOUND -> UiText.Res(RecordbookStrings.sheet_scores_column_not_found)
    SheetStatus.TOO_LARGE -> UiText.Res(RecordbookStrings.sheet_scores_too_large)
}

/** Why a reading failed or what may have happened, under [text] in the sheet; null when the title says it all. */
fun SheetStatus.reason(): UiText? = when (this) {
    SheetStatus.OK, SheetStatus.NETWORK -> null
    SheetStatus.CLOSED -> UiText.Res(RecordbookStrings.sheet_scores_closed_reason)
    SheetStatus.ROW_NOT_FOUND -> UiText.Res(RecordbookStrings.sheet_scores_row_not_found_reason)
    SheetStatus.COLUMN_NOT_FOUND -> UiText.Res(RecordbookStrings.sheet_scores_column_not_found_reason)
    SheetStatus.TOO_LARGE -> UiText.Res(RecordbookStrings.sheet_scores_too_large_reason)
}

/** A column as the sheet names it: its header path (`ЛР › Итог`), or `Столбец D` without one. */
fun title(cell: SheetCell): UiText =
    pathText(cell.headerPath) ?: UiText.Res(RecordbookStrings.sheet_scores_column, listOf(columnName(cell.column)))

/** The last header segment that is not a number (a max-points row writes «100» under «Сумма»), else [title]. */
fun shortTitle(cell: SheetCell): UiText =
    segments(cell.headerPath).lastOrNull { SheetTotals.number(it) == null }?.let(UiText::Dynamic) ?: title(cell)

/** The segments of the path above [shortTitle] (`Тесты к видеолекциям`), or null. */
fun groupTitle(cell: SheetCell): UiText? {
    val path = segments(cell.headerPath)
    val short = path.indexOfLast { SheetTotals.number(it) == null }
    return if (short > 0) UiText.Dynamic(path.take(short).joinToString(PATH_SEPARATOR)) else null
}

/** `Столбец «ЛР › Итог», лист «P3110»`: one column's place, the same line as on the subject page. */
fun columnSource(cell: SheetCell): UiText = columnSource(cell.tab.name, title(cell))

/** [column] of the tab [tabName] in one line; without a tab name only the column. */
fun columnSource(tabName: String, column: UiText): UiText =
    if (tabName.isBlank()) {
        UiText.Res(RecordbookStrings.sheet_total_column, listOf(column))
    } else {
        UiText.Res(RecordbookStrings.subject_sheet_caption, listOf(column, tabName))
    }

/** A header path for people: its segments joined by ` › `; null for an empty one. */
fun pathText(headerPath: String): UiText? =
    segments(headerPath).takeIf { it.isNotEmpty() }?.let { UiText.Dynamic(it.joinToString(PATH_SEPARATOR)) }

private fun segments(headerPath: String): List<String> = headerPath.split(SheetHeaders.SEPARATOR).filter { it.isNotBlank() }

/** Facts of one caption joined by commas, the first as it is and the rest lowercased: `Найден автоматически, лист «A»`. */
private fun List<UiText>.joined(): UiText? = when (size) {
    0 -> null
    1 -> single()
    else -> UiText.Joined(listOf(first()) + drop(1).map(UiText::LowercaseFirst), ", ")
}

private const val PATH_SEPARATOR = " › "
private const val EMPTY = "—"

/** A saved total that is no single cell: the formula in words and what it reads now. */
data class SheetSavedTotal(val formula: UiText, val value: String?, val official: String? = null)

/** One column of the own row and how it looks among the students; [empty] when nobody has a value in it. */
data class SheetColumnOption(val cell: SheetCell, val stats: SheetColumnStats) {
    val empty: Boolean get() = stats.filled == 0
}

/**
 * Asking the AI (`Посчитать с ИИ`, `Пересчитать с ИИ`): not offered, ready to ask, running, or why the last ask gave
 * nothing. Its result is [SheetScoresUiState.PickTotal.aiRule].
 */
sealed interface SheetAiState {
    data object Hidden : SheetAiState
    data object Offer : SheetAiState
    data object Running : SheetAiState
    data class Failed(val text: UiText, val retryable: Boolean = true) : SheetAiState

    val canAsk: Boolean get() = this != Hidden && (this !is Failed || retryable)
}

/**
 * The AI rule applied to the own row: [formula] in words, the own [value] (null is a dash), the teacher's [official]
 * total when the rule has one, the model's [summary] and [warnings]; [connected] when it is the formula connected
 * already. Nothing is saved before `Сохранить`.
 */
data class SheetAiProposal(
    val formula: UiText,
    val value: String?,
    val official: String?,
    val hasOfficial: Boolean,
    val summary: String,
    val warnings: List<String>,
    val connected: Boolean = false,
)

sealed interface SheetScoresEvent {
    data class SaveFailed(val text: UiText) : SheetScoresEvent
}
