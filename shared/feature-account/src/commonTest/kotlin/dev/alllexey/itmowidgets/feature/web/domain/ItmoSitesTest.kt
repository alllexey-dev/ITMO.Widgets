package dev.alllexey.itmowidgets.feature.web.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItmoSitesTest {
    @Test fun aStudentOfTheVtFacultyHasAGroupThatStartsWithTheLatinP() {
        for (groups in listOf(
            listOf("P3219"), listOf("p3219"), listOf("  P4119 "), listOf("\tp33151\n"), listOf("P"),
            listOf("M3205", "P3219"), listOf("K3221", " p3110"),
        )) {
            assertTrue(ItmoSites.isVtStudent(groups), groups.toString())
        }
    }

    @Test fun otherFacultiesTheCyrillicLetterAndNoGroupsAreNot() {
        for (groups in listOf(
            emptyList(), listOf(""), listOf("   "), listOf("K3221"), listOf("M3205", "R3138"),
            // The Cyrillic letters that look like the Latin one, and a `P` that is not the first character.
            listOf("\u04203219"), listOf("\u04403219"), listOf("3219P"), listOf("K3221P"), listOf("-P3219"),
        )) {
            assertFalse(ItmoSites.isVtStudent(groups), groups.toString())
        }
    }

    @Test fun theVtSitesCloseTheListOnlyForAVtStudent() {
        val common = listOf(ItmoSite.BARS, ItmoSite.HELPDESK, ItmoSite.PHYSICS)
        assertEquals(common, ItmoSites.more(vtStudent = false))
        assertEquals(common + listOf(ItmoSite.SE, ItmoSite.SE_LMS), ItmoSites.more(vtStudent = true))
        assertEquals(listOf(ItmoSite.MY_ITMO, ItmoSite.ISU), ItmoSites.cards)
    }
}
