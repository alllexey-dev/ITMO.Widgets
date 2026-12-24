package dev.alllexey.itmowidgets.feature.recap.data.page

import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.result.valueOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

class RecapPageBuilderTest : RecapYearHarness() {


    @Test
    fun everythingComesTogetherOnce() = runTest {
        val builder = builder()
        val year = assertNotNull(builder.build().valueOrNull())
        val data = year.data

        assertTrue(year.whole)
        assertEquals(1, data.student.lessons.size)
        assertEquals(321, data.student.hours?.n)
        assertEquals(20, data.student.sport?.points)
        assertEquals(3, data.student.grades.size)
        assertEquals(5, data.student.widgets?.rank)
        assertEquals(700, data.all?.students)
        val asked = requests
        clock.advanceBy(1.days)
        assertEquals(AppResult.Success(year), builder.build())
        assertEquals(asked, requests)
    }

    @Test
    fun aGapLeavesOnlyItsPagesOutAndIsAskedAgainLater() = runTest {
        failing += listOf("actual.itmo.su", "/api/sport/semesters/list")
        val backend = part
        part = null
        val builder = builder()
        val year = assertNotNull(builder.build().valueOrNull())
        val data = year.data

        assertFalse(year.whole)
        assertEquals(1, data.student.lessons.size)
        assertEquals(listOf(null, null, null, null), listOf(data.student.hours, data.student.sport, data.student.widgets, data.all))
        failing.clear()
        part = backend
        // The card collects the year and the tap opens it: the same answer, not a second round of requests.
        assertEquals(AppResult.Success(year), builder.build())
        clock.advanceBy(2.minutes)
        assertEquals(321, builder.build().valueOrNull()?.data?.student?.hours?.n)
    }

    @Test
    fun withoutTheScheduleThereIsNoRecap() = runTest {
        failing += "/api/schedule/schedule/personal"
        assertNull(builder().build().valueOrNull())
    }

    @Test
    fun signOutForgetsTheYear() = runTest {
        val builder = builder()
        builder.build()
        builder.clearSessionData()
        failing += "/api/schedule/schedule/personal"

        assertNull(builder.build().valueOrNull())
    }
}
