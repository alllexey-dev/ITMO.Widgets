package dev.alllexey.itmowidgets.feature.requests.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class RequestCountTest {
    private val time = Instant.fromEpochSeconds(0)
    private val pending = Request(1, "", "", 10, "Принята в обработку", null, time, time)

    @Test
    fun rejectedRequestsListedAsProcessedDoNotInflateTheOpenCount() {
        // Synthetic numbers. The list and the detail sheet can use different labels for a rejection.
        val rejected = pending.copy(id = 3, status = 42, statusName = "Обработана", notice = "Заявка отклонена")
        val answer = RequestsAnswer(listOf(pending, pending.copy(id = 2), rejected, rejected.copy(id = 4)), time)

        assertEquals(2, answer.openCount)
        assertFalse(rejected.isOpen)
        assertTrue(pending.isOpen)
    }

    @Test
    fun onlyKnownFinalCodesOrWholeFinalLabelsCloseARequest() {
        assertFalse(pending.copy(status = RequestStatus.PROCESSED, statusName = "").isOpen)
        assertFalse(pending.copy(statusName = " ОТКЛОНЕНА ").isOpen)
        assertFalse(pending.copy(statusName = "Обработана").isOpen)
        assertTrue(pending.copy(statusName = "Не обработана").isOpen)
        assertTrue(pending.copy(statusName = "").isOpen)
    }
}
