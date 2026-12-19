package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SheetProjectionTest {
    private val owner = 123456
    private val id = "test_sheet-ID_1234567890"
    private val link = "00000000-0000-0000-0000-000000000042"
    private val edited = Instant.parse("2026-09-11T09:00:00Z")
    private val readAt = Instant.parse("2026-09-14T09:00:00Z")
    private val local = ResourceScope(71, "Local subject", "2026-1")
    private val original = SheetScore(
        scope = local.copy(subjectName = "Old subject"),
        url = "https://drive.google.com/open?id=$id&other=private",
        tabGid = 42, tabName = "Old tab", rowKey = owner.toString(), keyColumn = 0, keyKind = KeyKind.ISU,
        formula = SheetFormula.Direct(cell()), choice = TotalChoice.MANUAL, linkId = link,
        value = "old grade", baseline = "old baseline", tracked = false, status = SheetStatus.NETWORK,
        officialValue = "old official", summary = "private note",
        connectedAt = Instant.parse("2026-09-10T09:00:00Z"), editedAt = edited, updatedAt = readAt,
    )

    private fun cell(gid: Long = 42, header: String = "  ИТОГ\u00A0  зачёт ", column: Int = 1) =
        SheetCellRef(gid, SheetColumnRef(header, column))

    private fun tab(
        gid: Long = 42,
        headers: List<String> = listOf("ИСУ", "Итог зачет"),
        vararg rows: List<String>,
    ): SheetTabGrid = SheetTabGrid(
        SheetTab(gid, "Current tab $gid"),
        SheetGrid(listOf(headers) + rows.toList().ifEmpty { listOf(listOf("123 456", "71")) }),
    )

    private fun book(vararg tabs: SheetTabGrid) = SheetWorkbook(GoogleSheetUrl(id, null), tabs.toList())
    private fun project(score: SheetScore = original) = assertNotNull(SheetProjection.project(score, owner))

    @Test
    fun onlyAConfirmedOwnIsuIsEligible() {
        assertNull(SheetProjection.project(original, 654321))
        for (isu in listOf(null, 0, -1234, 999, 100000000)) {
            assertNull(SheetProjection.project(original.copy(rowKey = isu.toString()), isu))
            assertNull(project().restore(isu, local, book(tab()), readAt))
        }
        for (isu in listOf(1000, 99999999)) {
            assertNotNull(SheetProjection.project(original.copy(rowKey = isu.toString()), isu))
        }
        for (score in listOf(
            original.copy(keyKind = KeyKind.NAME), original.copy(rowKey = "Синтетический Студент"),
            original.copy(rowKey = "123 456"), original.copy(rowOccurrence = 1),
            original.copy(url = "https://outside.test/$id"), original.copy(scope = local.copy(subjectId = 0)),
            original.copy(scope = local.copy(periodKey = "2026-3")),
        )) assertNull(SheetProjection.project(score, owner))
    }

    @Test
    fun projectionCarriesOnlyTheChoiceNotTheUsersRowOrSheetText() {
        val expected = SheetProjection(
            subjectId = 71, periodKey = "2026-1", sheetId = id, linkId = Uuid.parse(link),
            tabGid = 42, keyColumn = 0, choice = TotalChoice.MANUAL,
            formula = ProjectedFormula(
                ProjectedFormula.Kind.DIRECT,
                ProjectedNode.Cell(42, 1, "7ff7fc9b628221a3382cc4182e75e05dac7d0c37bdd100101986b601b6522379"),
            ),
        )
        assertEquals(expected, project())
        assertFalse(project().toString().contains(id))
        assertEquals(expected, project(original.copy(
            scope = local, tabName = "Different tab", url = GoogleSheetUrl(id, 1).tabUrl(1),
            value = null, baseline = null, officialValue = null, summary = null, updatedAt = null, editedAt = readAt, tracked = true,
            status = SheetStatus.OK, formula = SheetFormula.Direct(cell(header = "итог зачет")),
        )))
        assertNull(project(original.copy(linkId = "not a link")).linkId)
        assertNull(project(original.copy(linkId = "00000000-0000-0000-0000-000000000000")).linkId)
    }

    @Test
    fun typesetHeadersMatchTheSameColumnOnBothPhonesAndTheAgent() {
        val expected = project()
        for (space in listOf("\u00a0", "\u202f", "\u2009", "\u2007", "\u2002", "\u2003", "\u0085", "\t", "\n")) {
            val label = "ИТОГ" + space + space + "зачёт"
            val choice = project(original.copy(formula = SheetFormula.Direct(cell(header = label))))
            assertEquals(expected.formula, choice.formula, "separator " + space.first().code)
            assertNotNull(choice.restore(owner, local, book(tab()), readAt))
            val shifted = tab(42, listOf("ИСУ", "Другое", label), listOf("123456", "11", "72"))
            assertEquals("72", expected.restore(owner, local, book(shifted), readAt)?.value)
        }
    }

    @Test
    fun restoredChoiceUsesLocalLabelsAndFreshValuesEvenWhenTheColumnsMove() {
        val moved = tab(42, listOf("Note", "ИСУ", "Итог зачет"), listOf("", "123456", "81"))
        val score = assertNotNull(project().restore(owner, local, book(moved), readAt))
        assertEquals(local, score.scope)
        assertEquals("Current tab 42", score.tabName)
        assertEquals("https://docs.google.com/spreadsheets/d/$id/edit#gid=42", score.url)
        assertEquals(1, score.keyColumn)
        assertEquals(SheetFormula.Direct(cell(header = "Итог зачет", column = 2)), score.formula)
        assertEquals("81", score.value)
        assertEquals("81", score.baseline)
        assertTrue(score.tracked)
        assertNull(score.summary)
        assertNull(score.officialValue)
        assertEquals(link, score.linkId)
        assertEquals(readAt, score.editedAt)
        assertEquals(readAt, score.updatedAt)
        assertNull(SheetScoreRules.apply(score, SheetReading("81", SheetStatus.OK), readAt, notify = true).change)
    }

    @Test
    fun anUnconfirmedRowOrHeaderDoesNotFallBackToTheOldPosition() {
        val headers = listOf("ИСУ", "Итог зачет")
        val own = listOf("123456", "60")
        for (workbook in listOf(
            book(), book(tab(43)), book(tab(), tab()),
            book(tab(42, headers, listOf("654321", "60"))),
            book(tab(42, headers, own, own)),
            book(tab(42, headers, listOf("123456", "654321"))),
            book(tab(42, headers, listOf("123456", "123456"))),
            book(tab(42, listOf("ИСУ", "Another column"), own)),
            book(tab(42, headers + "Итог ЗАЧЁТ", own + "89")),
            book(tab(42, listOf("ИСУ", ""), own)),
            book(tab()).copy(url = GoogleSheetUrl(id + "other", null)),
        )) assertNull(project().restore(owner, local, workbook, readAt))
        val movedToAnotherWorkbook = project().copy(sheetId = id + "other")
        val different = book(tab()).copy(url = GoogleSheetUrl(id + "other", null))
        assertNull(movedToAnotherWorkbook.restore(owner, local, different, readAt))
        assertNull(project().restore(654321, local, book(tab()), readAt))
    }

    @Test
    fun unknownFormatMissingScopeAndMalformedSelectorsStayUnconfirmed() {
        val choice = project()
        for (scope in listOf(local.copy(subjectId = 72), local.copy(periodKey = "2026-2"), local.copy(subjectName = " "))) {
            assertNull(choice.restore(owner, scope, book(tab()), readAt))
        }
        val cell = choice.formula.node as ProjectedNode.Cell
        fun direct(node: ProjectedNode) = ProjectedFormula(ProjectedFormula.Kind.DIRECT, node)
        fun computed(node: ProjectedNode) = ProjectedFormula(ProjectedFormula.Kind.COMPUTED, node, BlankPolicy.PRESERVE)
        for (invalid in listOf(
            choice.copy(format = 99), choice.copy(keyColumn = -1), choice.copy(tabGid = -1),
            choice.copy(linkId = Uuid.NIL),
            choice.copy(formula = direct(cell.copy(headerHash = cell.headerHash.uppercase()))),
            choice.copy(formula = direct(cell.copy(headerHash = "Итог зачет"))),
            choice.copy(formula = direct(cell.copy(column = 18278))),
            choice.copy(formula = direct(ProjectedNode.Round(cell, 1))),
            choice.copy(formula = computed(ProjectedNode.Number(1.0))),
            choice.copy(formula = computed(ProjectedNode.Apply(SheetOp.DIVIDE, listOf(cell)))),
            choice.copy(official = direct(cell.copy(column = 2))),
            choice.copy(formula = direct(cell).copy(blanks = BlankPolicy.PRESERVE)),
            choice.copy(formula = computed(cell).copy(blanks = null)),
        )) assertNull(invalid.restore(owner, local, book(tab()), readAt))
        assertEquals(2, choice.format)
        assertEquals("old baseline", original.baseline)
    }

    @Test
    fun everyTabIncludingTheOfficialTotalNeedsItsOwnConfirmedRow() {
        val sum = SheetFormula.sum(listOf(cell(), cell(43)))
        val teacher = SheetFormula.Direct(cell(44))
        val projection = project(original.copy(choice = TotalChoice.AI, formula = sum, official = teacher))
        val otherRow = tab(43, listOf("ИСУ", "Итог зачет"), listOf("654321", "99"))
        assertNull(projection.restore(owner, local, book(tab(), tab(43)), readAt))
        assertNull(projection.restore(owner, local, book(tab(), otherRow, tab(44)), readAt))
        assertNull(projection.restore(owner, local, book(tab(43), tab(44)), readAt))
        val differentKeyColumn = tab(43, listOf("Итог зачет", "ИСУ"), listOf("3", "123456"))
        val score = assertNotNull(projection.restore(owner, local, book(tab(), differentKeyColumn, tab(44)), readAt))
        assertEquals("74", score.value)
        assertEquals("74", score.baseline)
        assertEquals("71", score.officialValue)
        assertEquals(TotalChoice.AI, score.choice)
        assertEquals(0, score.formula.cells.last().column.index)
        val again = project(score)
        assertEquals(projection.official, again.official)
        assertEquals(readAt, score.editedAt)
    }

    @Test
    fun anEmptyOwnCellIsAValidFreshBaselineNotAnOldGrade() {
        val empty = tab(42, listOf("ИСУ", "Итог зачет"), listOf("123456", ""))
        for (choice in TotalChoice.entries) {
            val score = assertNotNull(project(original.copy(choice = choice)).restore(owner, local, book(empty), readAt))
            assertEquals(choice, score.choice)
            assertNull(score.value)
            assertNull(score.baseline)
            assertEquals(SheetStatus.OK, score.status)
        }
    }

    @Test
    fun everyArithmeticOperationAndBlankPolicyRoundTripsWithoutLabels() {
        for (op in SheetOp.entries) for (policy in BlankPolicy.entries) {
            val node = SheetNode.Round(
                SheetNode.Apply(op, listOf(SheetNode.Cell(cell(header = "Итог зачет")), SheetNode.Number(2.0))), 2,
            )
            val formula = SheetFormula.Computed(node, policy)
            val projection = project(original.copy(formula = formula))
            val restored = assertNotNull(projection.restore(owner, local, book(tab()), readAt))
            assertEquals(formula, restored.formula)
            assertEquals(projection, project(restored))
        }
    }

    @Test
    fun invalidReferencesAndArithmeticAreNotProjected() {
        val ref = SheetNode.Cell(cell())
        for (bad in listOf(
            cell(header = " "), cell(column = 0), cell(column = -1), cell(column = 18278),
            cell(gid = -1), cell(gid = 1_000_000_000_000L),
        )) assertNull(SheetProjection.project(original.copy(formula = SheetFormula.Direct(bad)), owner))
        for (bad in listOf(
            SheetNode.Apply(SheetOp.SUM, emptyList()), SheetNode.Apply(SheetOp.MIN, List(65) { ref }),
            SheetNode.Apply(SheetOp.SUBTRACT, listOf(ref)), SheetNode.Apply(SheetOp.DIVIDE, List(3) { ref }),
            SheetNode.Round(ref, -1), SheetNode.Round(ref, 7), SheetNode.Number(2.0),
            SheetNode.Apply(SheetOp.SUM, listOf(ref, SheetNode.Number(Double.NaN))),
            SheetNode.Apply(SheetOp.SUM, listOf(ref, SheetNode.Number(-1_000_001.0))),
        )) assertNull(SheetProjection.project(original.copy(formula = SheetFormula.Computed(bad, BlankPolicy.PRESERVE)), owner))
        for (bad in listOf(
            original.copy(keyColumn = 18278), original.copy(tabGid = -1),
            original.copy(url = GoogleSheetUrl("x".repeat(129), 42).tabUrl(42)),
            original.copy(formula = SheetFormula.sum(listOf(cell(), cell(column = 2)))),
            original.copy(formula = SheetFormula.sum(listOf(cell(), cell(header = "Different header")))),
        )) assertNull(SheetProjection.project(bad, owner))
    }

    @Test
    fun depthAndSharedNodeAndTabBudgetsApplyBeforeRecursing() {
        val ref = SheetNode.Cell(cell())
        fun computed(node: SheetNode) = SheetFormula.Computed(node, BlankPolicy.PRESERVE)
        fun nested(count: Int) = computed((1..count).fold<Int, SheetNode>(ref) { node, _ -> SheetNode.Round(node, 0) })
        assertNotNull(project(original.copy(formula = nested(11))))
        assertNull(SheetProjection.project(original.copy(formula = nested(12)), owner))
        fun group(size: Int) = SheetNode.Apply(SheetOp.SUM, List(size) { ref })
        val tree = computed(SheetNode.Apply(SheetOp.SUM, listOf(group(64), group(64), group(64), group(58))))
        val atLimit = original.copy(formula = tree, official = original.formula)
        assertNotNull(project(atLimit).restore(owner, local, book(tab()), readAt))
        assertNull(SheetProjection.project(atLimit.copy(official = nested(1)), owner))
        val manyTabs = original.copy(formula = SheetFormula.sum((1L..49).map { cell(100 + it) }))
        assertNotNull(project(manyTabs))
        assertNull(SheetProjection.project(manyTabs.copy(official = SheetFormula.Direct(cell(200))), owner))
    }
}
