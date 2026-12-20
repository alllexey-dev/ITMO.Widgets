package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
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
        for (text in listOf(
            "  ЗАЯВКА&nbsp;ОТКЛОНЕНА: нужна подпись",
            "Заявка&#160;отклонена&#8211;нужна подпись",
            "Заявка отклонена, нужна подпись",
            "Заявка отклонена\u2014нужна подпись",
            "Заявка отклонена-нет подписи",
            "Заявка отклонена",
        )) {
            assertEquals(RequestStatusTone.REJECTED, requestStatusTone(processed.copy(notice = text)), text)
        }
        for (text in listOf(
            "",
            "Заявка не отклонена",
            "Заявка отклонена?",
            "Если заявка отклонена, обратитесь в офис",
            "Заявка отклоненачерновик",
            "Заявка отклонена2",
            "Заявка отклонена_черновик",
        )) {
            assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(processed.copy(notice = text)), text)
        }
        val pending = rejected.copy(statusName = "Принята в обработку")
        assertEquals(RequestStatusTone.PENDING, requestStatusTone(pending))
        assertTrue(pending.isOpen)
    }

    @Test
    fun withoutAListOrKnownTagTheSheetsLabelStillDistinguishesTheOutcomes() {
        val noTag = details.copy(statusTag = "")
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(null, noTag))
        assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(null, noTag.copy(status = " оБраБоТана ")))
        assertEquals(RequestStatusTone.PENDING, requestStatusTone(null, noTag.copy(status = "Принята в обработку")))
        assertEquals(RequestStatusTone.PENDING, requestStatusTone(null, noTag.copy(status = "", statusTag = "other")))
    }

    @Test
    fun theSheetsFinalTagTakesPrecedenceEvenWithoutAListEntry() {
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(null, details))
        assertEquals(RequestStatusTone.REJECTED, requestStatusTone(processed, details))
        val success = details.copy(status = "Обработана", statusTag = "processed")
        assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(rejected, success))
    }

    @Test
    fun aFinalTagUsesOneMatchingLabelOrALocalisedFallback() {
        val refusal = processed.copy(statusName = "Отклонена")
        val generic = details.copy(status = "Обработана")
        assertEquals(UiText.Dynamic("Отклонена"), requestSheetStatus(refusal, generic))
        assertEquals(UiText.Res(RequestsStrings.requests_status_rejected), requestSheetStatus(processed, generic))
        val conflict = details.copy(statusTag = "processed")
        assertEquals(UiText.Res(RequestsStrings.requests_status_processed), requestSheetStatus(refusal, conflict))
        assertEquals(RequestStatusTone.PROCESSED, requestStatusTone(refusal, conflict))
        val unknown = details.copy(statusTag = "other", status = "На рассмотрении")
        assertEquals(UiText.Dynamic("На рассмотрении"), requestSheetStatus(processed, unknown))
        assertEquals(RequestStatusTone.PENDING, requestStatusTone(processed, unknown))
    }
}
