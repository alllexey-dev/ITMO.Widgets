package dev.alllexey.itmowidgets.core.model

import dev.alllexey.itmowidgets.core.session.CurrentUser
import dev.alllexey.itmowidgets.core.session.ownGroups
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StudyGroupTest {

    @Test
    fun thePrimaryGroupIsTheChoiceBackendsGroupsGet() {
        val backend = listOf(UserGroup("P3119", 1, "ФПИиКТ"), UserGroup("P3219", 2, "ФПИиКТ"), UserGroup("P3210", 2, "ФПИиКТ"))
        val token = backend.map { StudyGroup(it.name, it.course, it.facultyShortName) }

        assertEquals("P3210", summary(backend).primaryGroup()?.name)
        assertEquals(StudyGroup("P3210", 2, "ФПИиКТ"), token.primaryGroup())
        assertEquals(StudyGroup("P3210", 2, "ФПИиКТ"), token.reversed().primaryGroup())
    }

    @Test
    fun aGroupWithoutACourseComesAfterEveryGroupThatHasOne() {
        assertEquals(StudyGroup("P3119", 1), listOf(StudyGroup("A0000"), StudyGroup("P3119", 1)).primaryGroup())
        assertEquals(StudyGroup("A0000"), listOf(StudyGroup("B0000"), StudyGroup("A0000")).primaryGroup())
        assertNull(emptyList<StudyGroup>().primaryGroup())
    }

    @Test
    fun theOwnGroupsAreTheTokensAndBackendsOnlyWhenTheTokenNamesNone() {
        val backend = summary(listOf(UserGroup("M3100", 1, "ФИТиП")))
        val token = CurrentUser(isu = 1, name = null, pictureUrl = null, groups = listOf(StudyGroup("P3219")))
        val noGroups = token.copy(groups = emptyList())

        assertEquals(listOf(StudyGroup("P3219")), ownGroups(token, backend))
        assertEquals(listOf(StudyGroup("P3219")), ownGroups(token, null))
        assertEquals(listOf(StudyGroup("M3100", 1, "ФИТиП")), ownGroups(noGroups, backend))
        assertEquals(listOf(StudyGroup("M3100", 1, "ФИТиП")), ownGroups(null, backend))
        assertEquals(emptyList(), ownGroups(noGroups, null))
        assertEquals(emptyList(), ownGroups(null, null))
    }

    private fun summary(groups: List<UserGroup>) =
        UserSummary(isu = 1, name = "Иванов Иван", pictureUrl = null, groups = groups, sharing = UserSharing(sport = false, schedule = false))
}
