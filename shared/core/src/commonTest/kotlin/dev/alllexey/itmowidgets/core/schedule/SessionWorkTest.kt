package dev.alllexey.itmowidgets.core.schedule

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionWorkTest {

    @Test
    fun theSessionTypesOfMyItmoHaveTheirWork() {
        assertEquals(SessionWork.EXAM, SessionWork.of(5))
        assertEquals(SessionWork.CREDIT, SessionWork.of(6))
        assertEquals(SessionWork.GRADED_CREDIT, SessionWork.of(9))
        assertEquals(SessionWork.CONSULTATION, SessionWork.of(10))
    }

    @Test
    fun anOrdinaryLessonIsNoSessionWork() {
        listOf(-2, -1, 0, 1, 2, 3, 4, 7, 8, 11).forEach { assertNull(SessionWork.of(it), "type $it") }
    }

    @Test
    fun onlyAConsultationIsNotAnAssessment() {
        assertTrue(SessionWork.EXAM.isAssessment)
        assertTrue(SessionWork.CREDIT.isAssessment)
        assertTrue(SessionWork.GRADED_CREDIT.isAssessment)
        assertFalse(SessionWork.CONSULTATION.isAssessment)
    }
}
