package dev.alllexey.itmowidgets.feature.resources.domain

import dev.alllexey.itmowidgets.core.resources.LinkCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SharedSheetTest {
    private val id = "SyntheticSheetForVisibility123"
    private val sheet = "https://docs.google.com/spreadsheets/d/$id/edit?usp=sharing#gid=42"
    private val drive = "https://drive.google.com/open?id=$id"
    private val flows = listOf(7101L, 7102L)

    @Test fun onlyPeopleSheetsWithAvailableFlowsAreEligible() {
        assertNull(SharedSheet.from(sheet, LinkCategory.SCORES, emptyList()))
        assertNull(SharedSheet.from(sheet, null, flows))
        assertNull(SharedSheet.from(sheet, LinkCategory.NOTES, flows))
        assertNull(SharedSheet.from(drive, LinkCategory.QUEUE, flows))

        val target = assertNotNull(SharedSheet.from(sheet, LinkCategory.QUEUE, flows))
        assertEquals(id, target.sheetId)
        assertEquals(flows, target.flowIds)
        assertEquals(target, SharedSheet.from(drive, LinkCategory.SCORES, flows))
        assertFalse(id in target.toString())
    }

    @Test fun unsupportedUrlsAreNotTurnedIntoValidPreviewTargets() {
        for (invalid in listOf(
            sheet.replace("https:", "http:"),
            sheet.replace("docs.", "name@docs."),
            sheet.replace("google.com", "google.com:8080"),
            sheet.replace("google.com", "google.com.example.org"),
            sheet.replace(id, "a".repeat(129)),
        )) {
            assertNull(SharedSheet.from(invalid, LinkCategory.SCORES, flows))
        }
    }
}
