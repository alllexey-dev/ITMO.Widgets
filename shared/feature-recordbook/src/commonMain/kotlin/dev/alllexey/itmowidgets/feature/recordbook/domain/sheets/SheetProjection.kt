package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import kotlin.time.Instant
import kotlin.uuid.Uuid
import okio.ByteString.Companion.encodeUtf8

/**
 * Only the choice of total. No row, names, URL, labels, summary or readings. This is a domain value,
 * not a wire DTO. The caller must bind the input to the current account; pass null when the
 * owner is unknown. A choice has no owner identifier and must not be reused across sessions.
 * Null in either direction means leave the existing choice alone, never delete it.
 */
internal data class SheetProjection(
    val subjectId: Long,
    val periodKey: String,
    val sheetId: String,
    val linkId: Uuid?,
    val tabGid: Long,
    val keyColumn: Int,
    val choice: TotalChoice,
    val formula: ProjectedFormula,
    val official: ProjectedFormula? = null,
    val format: Int = FORMAT,
) {
    override fun toString(): String = "SheetProjection(format=$format)"

    companion object {
        private const val FORMAT = 2
        private val SHEET_ID = Regex("[A-Za-z0-9_-]{20,128}")
        private val PERIOD = Regex("[1-9][0-9]{3}-[12]")

        /** Shape for comparison only. A stored ISU alone is not proof of an unambiguous row. */
        fun project(score: SheetScore, ownerIsu: Int?): SheetProjection? = confirmed {
            require(score.keyKind == KeyKind.ISU && score.rowOccurrence == 0 && score.rowKey == ownKey(ownerIsu))
            val sheetId = requireNotNull(GoogleSheetUrl.parse(score.url)).spreadsheetId
            require(SHEET_ID.matches(sheetId))
            val project = FormulaProjection(sheetId, FormulaLimits(score.tabGid, score.keyColumn))
            SheetProjection(
                subjectId = score.scope.subjectId,
                periodKey = score.scope.periodKey,
                sheetId = sheetId,
                linkId = score.linkId?.let(Uuid::parseOrNull)?.takeUnless { it == Uuid.NIL },
                tabGid = score.tabGid,
                keyColumn = score.keyColumn,
                choice = score.choice,
                formula = project.of(score.formula),
                official = score.official?.let(project::of),
            ).also { require(it.hasKnownMetadata()) }
        }

        private fun ownKey(isu: Int?): String {
            require(isu != null && isu in 1000..99_999_999)
            return isu.toString()
        }

        private inline fun <T> confirmed(block: () -> T): T? = try {
            block()
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun hasKnownMetadata(): Boolean =
        format == FORMAT && subjectId > 0 && PERIOD.matches(periodKey) &&
            SHEET_ID.matches(sheetId) && linkId != Uuid.NIL && tabGid in TAB_IDS && keyColumn in COLUMNS

    /** Check the shared formula budget before requesting any of the tabs. Include the identity tab. */
    fun requiredTabs(): Set<Long>? = confirmed {
        require(hasKnownMetadata())
        val limits = FormulaLimits(tabGid, keyColumn)
        fun collect(node: ProjectedNode, depth: Int) {
            limits.visit(depth)
            when (node) {
                is ProjectedNode.Cell -> limits.cell(node)
                is ProjectedNode.Apply -> {
                    limits.arguments(node.op, node.args.size)
                    node.args.forEach { collect(it, depth + 1) }
                }
                is ProjectedNode.Round -> collect(node.arg, depth + 1)
                is ProjectedNode.Number -> Unit
            }
        }
        limits.formula { collect(formula.node, 1) }
        official?.let { limits.formula { collect(it.node, 1) } }
        limits.tabs
    }

    /** A short-lived proof for this exact choice and context. Does not retain the workbook or a row. */
    class Verified private constructor(private val context: SheetSyncContext, val choice: SheetProjection) {
        fun matches(current: SheetSyncContext, candidate: SheetProjection): Boolean = context == current && choice == candidate

        companion object {
            fun from(context: SheetSyncContext, score: SheetScore, workbook: SheetWorkbook?): Verified? = confirmed {
                require(context.active && workbook != null)
                val choice = requireNotNull(project(score, context.ownerIsu))
                choice.bind(context.ownerIsu, workbook)
                Verified(context, choice)
            }
        }
    }

    private class Binding(
        val key: String, val row: ConfirmedTab, val main: SheetFormula, val teacher: SheetFormula?, val cells: FormulaRestore,
    )

    private fun bind(ownerIsu: Int?, workbook: SheetWorkbook): Binding {
        require(hasKnownMetadata() && workbook.url.spreadsheetId == sheetId)
        val key = ownKey(ownerIsu)
        val cells = FormulaRestore(workbook, key, FormulaLimits(tabGid, keyColumn))
        return Binding(key, cells.tab(tabGid), cells.of(formula), official?.let(cells::of), cells)
    }

    /** Rebuild from the current local subject and fresh workbook, never from another device's baseline. */
    fun restore(ownerIsu: Int?, scope: ResourceScope, workbook: SheetWorkbook, readAt: Instant): SheetScore? = confirmed {
        require(scope.subjectId == subjectId && scope.periodKey == periodKey && scope.subjectName.isNotBlank())
        val bound = bind(ownerIsu, workbook)
        val score = SheetScore(
            scope = scope, url = workbook.url.tabUrl(tabGid), tabGid = tabGid, tabName = bound.row.tab.name,
            rowKey = bound.key, keyColumn = bound.row.keyColumn, keyKind = KeyKind.ISU, linkId = linkId?.toString(),
            choice = choice, formula = bound.main, official = bound.teacher,
            connectedAt = readAt, updatedAt = null,
            value = null, baseline = null, status = SheetStatus.OK, tracked = false,
        )
        // Only use the cells just confirmed. The normal reader's index fallback is not safe here.
        val reading = SheetFormulas.evaluate(score.formula, bound.cells::read)
        val teacher = score.official?.let { SheetFormulas.evaluate(it, bound.cells::read).value }
        SheetScoreRules.apply(score, reading.copy(official = teacher), readAt, notify = false).score
    }
}

/** A direct cell has no blank policy. A computed tree always carries its explicit policy. */
internal data class ProjectedFormula(val kind: Kind, val node: ProjectedNode, val blanks: BlankPolicy? = null) {
    enum class Kind { DIRECT, COMPUTED }
}

internal sealed interface ProjectedNode {
    data class Cell(val gid: Long, val column: Int, val headerHash: String) : ProjectedNode
    data class Number(val value: Double) : ProjectedNode
    data class Round(val arg: ProjectedNode, val digits: Int) : ProjectedNode
    data class Apply(val op: SheetOp, val args: List<ProjectedNode>) : ProjectedNode
}

private val COLUMNS = 0..18_277
private val TAB_IDS = 0..999_999_999_999L

private fun headerHash(sheetId: String, gid: Long, normalized: String): String =
    "sheet-column-v1\u0000$sheetId\u0000$gid\u0000$normalized".encodeUtf8().sha256().hex()

/** One shared budget for both totals. Check before descending, including on locally stored rules. */
private class FormulaLimits(private val tabGid: Long, private val keyColumn: Int) {
    private val byColumn = mutableMapOf<Pair<Long, Int>, String>()
    private val byHash = mutableMapOf<Pair<Long, String>, Int>()
    val tabs = linkedSetOf<Long>()
    private var nodes = 0
    private var cells = 0

    init {
        require(keyColumn in COLUMNS)
        tab(tabGid)
    }

    private fun tab(gid: Long) {
        require(gid in TAB_IDS)
        tabs += gid
        require(tabs.size <= 50)
    }

    fun <T> formula(build: () -> T): T {
        val before = cells
        return build().also { require(cells > before) }
    }

    fun visit(depth: Int) {
        nodes++
        require(depth <= 12 && nodes <= 256)
    }

    fun cell(cell: ProjectedNode.Cell) {
        val (gid, column, hash) = cell
        tab(gid)
        require(column in COLUMNS && (gid != tabGid || column != keyColumn))
        // Reusing a cell in a formula is fine, but a header at two positions or two headers
        // assigned to the same position would make rebinding the formula ambiguous.
        require(byColumn.getOrPut(gid to column) { hash } == hash)
        require(byHash.getOrPut(gid to hash) { column } == column)
        cells++
    }

    fun arguments(op: SheetOp, size: Int) {
        require(if (op == SheetOp.SUBTRACT || op == SheetOp.DIVIDE) size == 2 else size in 1..64)
    }

    fun number(value: Double): Double = value.also { require(it in -1e6..1e6) }

    fun digits(value: Int): Int = value.also { require(it in 0..6) }
}

private class FormulaProjection(private val sheetId: String, private val limits: FormulaLimits) {
    fun of(formula: SheetFormula): ProjectedFormula = limits.formula {
        when (formula) {
            is SheetFormula.Direct -> ProjectedFormula(ProjectedFormula.Kind.DIRECT, node(SheetNode.Cell(formula.cell), 1))
            is SheetFormula.Computed -> ProjectedFormula(ProjectedFormula.Kind.COMPUTED, node(formula.node, 1), formula.blanks)
        }
    }

    private fun node(input: SheetNode, depth: Int): ProjectedNode {
        limits.visit(depth)
        return when (input) {
            is SheetNode.Cell -> {
                val (gid, column) = input.ref
                val header = SheetText.normalize(column.headerPath)
                require(header.isNotEmpty())
                ProjectedNode.Cell(gid, column.index, headerHash(sheetId, gid, header)).also(limits::cell)
            }
            is SheetNode.Number -> ProjectedNode.Number(limits.number(input.value))
            is SheetNode.Round -> ProjectedNode.Round(node(input.arg, depth + 1), limits.digits(input.digits))
            is SheetNode.Apply -> {
                limits.arguments(input.op, input.args.size)
                ProjectedNode.Apply(input.op, input.args.map { node(it, depth + 1) })
            }
        }
    }
}

private class FormulaRestore(
    private val workbook: SheetWorkbook,
    private val key: String,
    private val limits: FormulaLimits,
) {
    private val tabs = mutableMapOf<Long, ConfirmedTab>()

    fun read(ref: SheetCellRef): SheetCellRead = tabs.getValue(ref.gid).read(ref.column.index)

    fun tab(gid: Long): ConfirmedTab = tabs.getOrPut(gid) {
        val tab = requireNotNull(workbook.tabs.singleOrNull { it.tab.gid == gid })
        ConfirmedTab(tab.tab, tab.grid, key, workbook.url.spreadsheetId)
    }

    fun of(formula: ProjectedFormula): SheetFormula = limits.formula {
        val root = node(formula.node, 1)
        when (formula.kind) {
            ProjectedFormula.Kind.DIRECT -> {
                require(formula.blanks == null && root is SheetNode.Cell)
                SheetFormula.Direct(root.ref)
            }
            ProjectedFormula.Kind.COMPUTED -> SheetFormula.Computed(root, requireNotNull(formula.blanks))
        }
    }

    private fun node(input: ProjectedNode, depth: Int): SheetNode {
        limits.visit(depth)
        return when (input) {
            is ProjectedNode.Cell -> {
                limits.cell(input)
                SheetNode.Cell(tab(input.gid).resolve(input))
            }
            is ProjectedNode.Number -> SheetNode.Number(limits.number(input.value))
            is ProjectedNode.Round -> SheetNode.Round(node(input.arg, depth + 1), limits.digits(input.digits))
            is ProjectedNode.Apply -> {
                limits.arguments(input.op, input.args.size)
                SheetNode.Apply(input.op, input.args.map { node(it, depth + 1) })
            }
        }
    }
}

/** The ordinary reader can fall back to a column index. A restore must prove the row and header first. */
private class ConfirmedTab(val tab: SheetTab, private val grid: SheetGrid, key: String, sheetId: String) {
    val keyColumn: Int
    private val row: Int
    private val paths: List<String>
    private val columns = mutableMapOf<String, Int>()

    init {
        require(grid.width in 1..COLUMNS.last + 1)
        row = requireNotNull(grid.rows.indices.singleOrNull { i ->
            grid.rows[i].any { SheetIdentity.holds(it, key, KeyKind.ISU) }
        })
        keyColumn = requireNotNull(grid.rows[row].indices.singleOrNull {
            SheetIdentity.personKind(grid.cell(row, it)) == KeyKind.ISU
        })
        val first = SheetHeaders.firstDataRow(grid, row, keyColumn, KeyKind.ISU)
        paths = SheetHeaders.paths(grid, first, keyColumn)
        for ((column, path) in paths.withIndex()) {
            val normalized = SheetText.normalize(path)
            if (normalized.isEmpty()) continue
            val hash = headerHash(sheetId, tab.gid, normalized)
            columns[hash] = if (hash in columns) -1 else column
        }
    }

    fun read(column: Int) = SheetCellRead.Text(grid.cell(row, column))

    fun resolve(cell: ProjectedNode.Cell): SheetCellRef {
        // The original column is usable only with the same unique hash. A unique match elsewhere
        // is a move; even a match at the original position is unsafe if the header is repeated.
        val column = requireNotNull(columns[cell.headerHash])
        require(column >= 0 && column != keyColumn)
        return SheetCellRef(tab.gid, SheetColumnRef(paths[column], column))
    }
}
