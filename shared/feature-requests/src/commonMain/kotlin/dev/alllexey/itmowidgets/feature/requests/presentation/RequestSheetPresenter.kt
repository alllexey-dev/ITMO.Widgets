package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCancelOutcome
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
import dev.alllexey.itmowidgets.feature.requests.domain.RequestEnteredBlocks
import dev.alllexey.itmowidgets.feature.requests.domain.RequestField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFile
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format
import kotlinx.datetime.format.char

/** Builds every text of a request's sheet, so Compose and SwiftUI only lay it out. */
internal object RequestSheetPresenter {

    /**
     * [request] is the stored list's request (null when the list lacks it), [details] my.itmo's answer for the sheet
     * (null before one), [failure] the last failed one; [downloading] and [failed] the files by key; [cancel] where
     * the cancel is, [asking] whether its question is shown.
     */
    fun present(
        request: Request?,
        details: RequestDetails?,
        failure: AppError?,
        downloading: String?,
        failed: Map<String, UiText>,
        time: AcademicTimeProvider,
        cancel: CancelState = CancelState.Idle,
        asking: Boolean = false,
    ): RequestSheetUiState {
        val cancelUi = cancel(details, cancel)
        // A withdrawn request gone from the list has only my.itmo's answer from before the cancel: its header says
        // what is known now instead of the stale status.
        val gone = cancelUi is RequestCancelUi.Cancelled && request == null
        return RequestSheetUiState(
            header = header(request, details, time)?.let {
                if (gone) it.copy(status = UiText.Res(RequestsStrings.requests_cancelled), tone = RequestStatusTone.PROCESSED) else it
            },
            cancel = if (gone) (cancelUi as RequestCancelUi.Cancelled).copy(pill = false) else cancelUi,
            notice = request?.let(RequestsPresenter::notice),
            cancelQuestion = if (asking) question(request, details) else null,
            content = when {
                details != null -> RequestSheetContent.Shown(
                    files = details.files.mapIndexed { index, file -> file(details.id, file, index, downloading, failed) },
                    fields = details.fields.mapIndexed { index, field -> field(field, index, downloading, failed) },
                )
                failure != null -> RequestSheetContent.Failed(failure.toUiText())
                else -> RequestSheetContent.Loading
            },
        )
    }

    /**
     * The cancel under the header. It is offered only from my.itmo's answer for the sheet, while its tag is neither
     * `processed` nor `rejected` ([RequestDetails.isOpen]): the rule MyItmoApi documents for `cancelMyRequest`. A
     * request withdrawn, or one the list cannot tell about, shows what is known instead of the button.
     */
    fun cancel(details: RequestDetails?, state: CancelState): RequestCancelUi? = when (state) {
        CancelState.Idle -> offered(details, null)
        CancelState.Sending -> RequestCancelUi.Offered(inProgress = true)
        is CancelState.Checking -> RequestCancelUi.Unknown(unknownText(state.check), checking = true)
        is CancelState.Done -> when (val outcome = state.outcome) {
            RequestCancelOutcome.Cancelled -> RequestCancelUi.Cancelled()
            is RequestCancelOutcome.Refused -> offered(details, UiText.Dynamic(outcome.text))
            is RequestCancelOutcome.Failed -> offered(details, outcome.error.toUiText())
            is RequestCancelOutcome.Unconfirmed -> when (val check = outcome.check) {
                RequestCancelCheck.Gone -> RequestCancelUi.Cancelled(UiText.Res(RequestsStrings.requests_cancel_lost_gone))
                RequestCancelCheck.Unchanged -> offered(details, UiText.Res(RequestsStrings.requests_cancel_not_done))
                is RequestCancelCheck.Changed, is RequestCancelCheck.Unknown -> RequestCancelUi.Unknown(unknownText(check))
            }
        }
    }

    private fun offered(details: RequestDetails?, problem: UiText?): RequestCancelUi? =
        if (details?.isOpen == true) RequestCancelUi.Offered(problem = problem) else null

    private fun unknownText(check: RequestCancelCheck): UiText = when (check) {
        is RequestCancelCheck.Changed -> UiText.Res(RequestsStrings.requests_cancel_changed, listOf(check.status))
        else -> UiText.Res(RequestsStrings.requests_cancel_unknown)
    }

    /** `Отменить заявку?` naming the request by the list's name, else my.itmo's. */
    private fun question(request: Request?, details: RequestDetails?): RequestCancelQuestion? {
        val name = request?.name?.trim()?.takeIf { it.isNotEmpty() } ?: details?.name?.trim() ?: return null
        return RequestCancelQuestion(UiText.Res(RequestsStrings.requests_cancel_question_text, listOf(name)))
    }

    /** Where the one cancel of the sheet's request is. */
    sealed interface CancelState {
        /** Not asked in this sheet. */
        data object Idle : CancelState

        /** On its way. */
        data object Sending : CancelState

        /** Ended with [outcome]. */
        data class Done(val outcome: RequestCancelOutcome) : CancelState

        /** `Проверить ещё раз` after a lost answer the list could not tell about ([check]). */
        data class Checking(val check: RequestCancelCheck) : CancelState
    }

    /** The key of [file], the [index]-th print file: its download id, or its place for a file without one. */
    fun key(file: RequestFile, index: Int): String = file.downloadId?.toString() ?: "file-$index"

    /** The key of the file attached to the [index]-th entered field. */
    fun enteredKey(index: Int): String = "entered-$index"

    private fun header(request: Request?, details: RequestDetails?, time: AcademicTimeProvider): RequestHeader? = when {
        request != null -> RequestHeader(
            name = request.name.trim(),
            dates = RequestsPresenter.dates(request, time),
            status = RequestsPresenter.status(request.statusName),
            tone = requestStatusTone(request, details),
        )
        details != null -> RequestHeader(
            name = details.name,
            dates = null,
            status = RequestsPresenter.status(details.status),
            tone = requestStatusTone(null, details),
        )
        else -> null
    }

    private fun file(
        requestId: Long,
        file: RequestFile,
        index: Int,
        downloading: String?,
        failed: Map<String, UiText>,
    ): RequestFileRow {
        val key = key(file, index)
        val error = failed[key]
        return RequestFileRow(
            key = key,
            name = file.name.takeIf { it.isNotBlank() }?.let(UiText::Dynamic)
                ?: UiText.Res(RequestsStrings.requests_file_unnamed),
            kind = UiText.Res(
                when (file.downloadId) {
                    requestId -> RequestsStrings.requests_file_application
                    null -> RequestsStrings.requests_file_unnamed
                    else -> RequestsStrings.requests_file_ready
                },
            ),
            status = when {
                file.downloadId == null -> RequestFileStatus.UNAVAILABLE
                downloading == key -> RequestFileStatus.DOWNLOADING
                error != null -> RequestFileStatus.FAILED
                else -> RequestFileStatus.READY
            },
            note = when {
                file.downloadId == null -> UiText.Res(RequestsStrings.requests_file_unavailable)
                downloading == key -> null
                else -> error
            },
        )
    }

    /** `Нет сети` offline, `Не скачалось` for anything else. */
    fun fileError(error: AppError): UiText =
        UiText.Res(if (error == AppError.Network) RequestsStrings.requests_file_offline else RequestsStrings.requests_file_failed)

    private fun field(field: RequestField, index: Int, downloading: String?, failed: Map<String, UiText>): RequestFieldRow {
        val label = htmlText(field.name).trim().ifEmpty { "-" }
        if (field.kind == RequestFieldKind.FILE) return fileField(label, field, enteredKey(index), downloading, failed)
        val blocks = field.blocks
        if (field.kind == RequestFieldKind.BLOCKS && blocks != null && blocks.rows.isNotEmpty()) {
            return RequestFieldRow(label, UiText.Dynamic(""), blocks = blocks(label, blocks))
        }
        val value = htmlText(field.value).trim()
        if (value.isEmpty()) return RequestFieldRow(label, UiText.Res(RequestsStrings.requests_field_empty), quiet = true)
        val shown = when (field.kind) {
            RequestFieldKind.DATE -> date(value)
            RequestFieldKind.DATE_TIME -> dateTime(value)
            else -> null
        }
        return RequestFieldRow(label, UiText.Dynamic(shown ?: value))
    }

    /**
     * A file field: with my.itmo's stored file (`data`) a row that downloads and opens it under its name; without one
     * its name, or `Файл - в My ITMO`, in the secondary colour.
     */
    private fun fileField(
        label: String,
        field: RequestField,
        key: String,
        downloading: String?,
        failed: Map<String, UiText>,
    ): RequestFieldRow {
        val name = htmlText(field.fileName).trim()
        if (field.value.isBlank()) {
            val shown = name.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_field_file)
            return RequestFieldRow(label, shown, quiet = true)
        }
        val error = failed[key]
        val file = RequestFileRow(
            key = key,
            name = name.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_file_unnamed),
            kind = UiText.Res(RequestsStrings.requests_file_attached),
            status = when {
                downloading == key -> RequestFileStatus.DOWNLOADING
                error != null -> RequestFileStatus.FAILED
                else -> RequestFileStatus.READY
            },
            note = if (downloading == key) null else error,
        )
        return RequestFieldRow(label, file.name, file = file)
    }

    /** The blocks of a `multiple_field`: `<field> 1`, `<field> 2`, each with its sub-fields' values in my.itmo's order. */
    private fun blocks(label: String, blocks: RequestEnteredBlocks): List<RequestBlockRow> =
        blocks.rows.mapIndexed { index, row ->
            RequestBlockRow(
                title = "$label ${index + 1}",
                lines = blocks.headers.mapIndexedNotNull { column, header ->
                    // A sub-field the block does not show (null) is left out, as on the site.
                    val raw = row.getOrNull(column) ?: return@mapIndexedNotNull null
                    val name = htmlText(header).trim().ifEmpty { "-" }
                    val value = htmlText(raw).trim()
                    if (value.isEmpty()) {
                        RequestFieldRow(name, UiText.Res(RequestsStrings.requests_field_empty), quiet = true)
                    } else {
                        RequestFieldRow(name, UiText.Dynamic(date(value) ?: value))
                    }
                },
            )
        }

    /** `01.09.2025` as `1 сентября 2025`; anything else as my.itmo wrote it. */
    private fun date(value: String): String? =
        runCatching { LocalDate.parse(value, WIRE_DATE) }.getOrNull()?.format(DateTexts.DAY_MONTH_YEAR)

    /** `15.09.2025 14:30` as `15 сентября 2025, 14:30`; anything else as my.itmo wrote it. */
    private fun dateTime(value: String): String? = runCatching { LocalDateTime.parse(value, WIRE_DATE_TIME) }.getOrNull()
        ?.let { "${it.date.format(DateTexts.DAY_MONTH_YEAR)}, ${it.time.format(DateTexts.TIME)}" }

    private val WIRE_DATE = LocalDate.Format { day(); char('.'); monthNumber(); char('.'); year() }
    private val WIRE_DATE_TIME = LocalDateTime.Format {
        day(); char('.'); monthNumber(); char('.'); year(); char(' '); hour(); char(':'); minute()
    }
}
