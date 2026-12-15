package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.core.time.AcademicTimeProvider
import dev.alllexey.itmowidgets.feature.requests.domain.Request
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDetails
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
     * (null before one), [failure] the last failed one; [downloading] and [failed] the files by key.
     */
    fun present(
        request: Request?,
        details: RequestDetails?,
        failure: AppError?,
        downloading: String?,
        failed: Map<String, UiText>,
        time: AcademicTimeProvider,
    ) = RequestSheetUiState(
        header = header(request, details, time),
        notice = request?.let(RequestsPresenter::notice),
        content = when {
            details != null -> RequestSheetContent.Shown(
                files = details.files.mapIndexed { index, file -> file(details.id, file, index, downloading, failed) },
                fields = details.fields.map(::field),
            )
            failure != null -> RequestSheetContent.Failed(failure.toUiText())
            else -> RequestSheetContent.Loading
        },
    )

    /** The key of [file], the [index]-th print file: its download id, or its place for a file without one. */
    fun key(file: RequestFile, index: Int): String = file.downloadId?.toString() ?: "file-$index"

    private fun header(request: Request?, details: RequestDetails?, time: AcademicTimeProvider): RequestHeader? = when {
        request != null -> RequestHeader(
            name = request.name.trim(),
            dates = RequestsPresenter.dates(request, time),
            status = RequestsPresenter.status(request.statusName),
            open = request.isOpen,
        )
        details != null -> RequestHeader(details.name, null, RequestsPresenter.status(details.status), details.isOpen)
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

    private fun field(field: RequestField): RequestFieldRow {
        val label = htmlText(field.name).trim().ifEmpty { "-" }
        if (field.kind == RequestFieldKind.FILE) {
            return RequestFieldRow(label, UiText.Res(RequestsStrings.requests_field_file), quiet = true)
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
