package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class RequestStatusToneTest {
    private val time = Instant.fromEpochSeconds(0)
    private val processed = Request(1, "", "Заявка успешно обработана", 42, "Обработана", null, time, time)
    private val rejected = processed.copy(notice = "Заявка отклонена по следующим причинам:нужна подпись")
    private val details = RequestDetails(1, "", "Отклонена", "rejected", emptyList(), emptyList())

    @Test
    fun theSameFinalLabelCanHaveTwoOutcomes() {
        assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(processed))
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(rejected))
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(processed.copy(statusName = "Отклонена")))
        assertFalse(rejected.isOpen)
    }

    @Test
    fun onlyALeadingRejectionStatementOnAProcessedRequestChangesTheColour() {
        val refusal = processed.copy(notice = "  ЗАЯВКА&nbsp;ОТКЛОНЕНА: нужна подпись")
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(refusal))
        for (text in listOf("", "Заявка не отклонена", "Если заявка отклонена, обратитесь в офис")) {
            assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(processed.copy(notice = text)))
        }
        val pending = rejected.copy(statusName = "Принята в обработку")
        assertEquals(RequestStatusTone.PENDING, requestStatusTone(pending))
        assertTrue(pending.isOpen)
    }

    @Test
    fun theSheetsFinalTagTakesPrecedenceEvenWithoutAListEntry() {
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(null, details))
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(processed, details))
        val success = details.copy(status = "Обработана", statusTag = "processed")
        assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(rejected, success))
    }
}
