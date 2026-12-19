package dev.alllexey.itmowidgets.feature.recordbook.data.sheets

import dev.alllexey.itmowidgets.core.resources.GoogleSheetUrl
import dev.alllexey.itmowidgets.core.resources.ResourceScope
import dev.alllexey.itmowidgets.core.result.valueOrNull
import dev.alllexey.itmowidgets.feature.recordbook.domain.RecordbookRepository
import dev.alllexey.itmowidgets.feature.recordbook.domain.marks.studyHalf
import dev.alllexey.itmowidgets.feature.recordbook.domain.model.RecordbookProgram
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetProjection
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetSyncKey
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTab
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetTabGrid
import dev.alllexey.itmowidgets.feature.recordbook.domain.sheets.SheetWorkbook

/** Short-lived reads of one synchronization pass. Never keep a grid or a subject across sessions or wakes. */
internal class SheetSyncReader(
    private val recordbook: RecordbookRepository,
    private val client: PublicSheetClient,
    private val allowed: suspend () -> Boolean,
) : SheetSyncInputs {
    private var programs: List<RecordbookProgram>? = null
    private val subjects = mutableMapOf<String, Map<Long, ResourceScope>>()
    private var sheet: String? = null
    private val tabs = mutableMapOf<Long, SheetTabGrid?>()

    // A restore uses the phone's own discipline id, period and title. Do not fetch
    // controls, BARS or any semester outside the requested study half.
    override suspend fun scope(key: SheetSyncKey): ResourceScope? {
        val period = key.periodKey
        if (period !in subjects) subjects[period] = readSubjects(period)
        return subjects[period]?.get(key.subjectId)
    }

    private suspend fun readSubjects(period: String): Map<Long, ResourceScope> {
        if (!allowed()) return emptyMap()
        val known = programs ?: (recordbook.cachedPrograms() ?: recordbook.getPrograms().valueOrNull().orEmpty())
            .also { programs = it }
        val found = mutableSetOf<ResourceScope>()
        for (program in known) {
            for (term in program.periods.filter { it.studyHalf()?.periodKey == period }.distinctBy { it.semester }) {
                if (!allowed()) return emptyMap()
                val rows = recordbook.cachedSubjects(program.id, term.semester)
                    ?: recordbook.getSubjects(program.id, term.semester).valueOrNull() ?: return emptyMap()
                for (row in rows) {
                    if (row.disciplineId > 0 && row.name.isNotBlank()) {
                        found += ResourceScope(row.disciplineId, row.name, period)
                    }
                }
            }
        }
        return found.groupBy { it.subjectId }.mapNotNull { (id, matches) ->
            matches.singleOrNull()?.let { id to it }
        }.toMap()
    }

    // Only the referenced tabs, including the identity tab and the optional official total.
    // Reuse a shared tab while reading this workbook, never accumulate the whole account's grids.
    override suspend fun workbook(choice: SheetProjection): SheetWorkbook? {
        val ids = choice.requiredTabs() ?: return null
        if (sheet != choice.sheetId) {
            tabs.clear()
            sheet = choice.sheetId
        } else {
            tabs.keys.retainAll(ids)
        }
        val selected = mutableListOf<SheetTabGrid>()
        for (gid in ids) {
            if (!allowed()) return null
            if (gid !in tabs) {
                val grid = client.grid(choice.sheetId, gid)
                tabs[gid] = (grid as? SheetFetch.Loaded)?.let { SheetTabGrid(SheetTab(gid, ""), it.value) }
            }
            selected += tabs[gid] ?: return null
        }
        return SheetWorkbook(GoogleSheetUrl(choice.sheetId, choice.tabGid), selected)
    }
}
