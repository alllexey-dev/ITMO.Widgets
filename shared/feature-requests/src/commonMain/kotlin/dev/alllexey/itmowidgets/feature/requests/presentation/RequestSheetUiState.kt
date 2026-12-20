package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.UiText

/**
 * The sheet of one request (docs/features/requests.md#sheet). [header] is the request's name, dates and status, from
 * the stored list at once (from my.itmo's answer for a request the list lacks), null until either is there; [cancel]
 * the cancel under the header, null when there is none; [notice] the office's comment in full; [content] the files
 * and fields my.itmo answers for the request. [cancelQuestion] is the question before the cancel, while it is asked.
 */
data class RequestSheetUiState(
    val header: RequestHeader? = null,
    val cancel: RequestCancelUi? = null,
    val notice: String? = null,
    val content: RequestSheetContent = RequestSheetContent.Loading,
    val cancelQuestion: RequestCancelQuestion? = null,
)

/** The cancel of a request (docs/features/requests.md#cancel) as the sheet shows it under the header. */
sealed interface RequestCancelUi {
    /**
     * `Отменить заявку`: my.itmo's answer says the request is neither processed nor rejected. [inProgress] while the
     * cancel is on its way (a spinner, taps do nothing); [problem] why the last one withdrew nothing: My ITMO's
     * refusal as it wrote it, an error, or a lost answer with the request unchanged in the list.
     */
    data class Offered(val inProgress: Boolean = false, val problem: UiText? = null) : RequestCancelUi

    /**
     * Withdrawn: `Заявка отменена` in a pill ([pill]; false when the header already says it, for a request gone from
     * the list), [text] the lost answer's note when the list told it.
     */
    data class Cancelled(val text: UiText? = null, val pill: Boolean = true) : RequestCancelUi

    /**
     * The answer was lost and the list cannot tell whether the request is withdrawn: [text] says why, with
     * `Проверить ещё раз` ([checking] while that reads the list); the app does not offer the cancel again.
     */
    data class Unknown(val text: UiText, val checking: Boolean = false) : RequestCancelUi
}

/** `Отменить заявку?` over [text], which names the request and says that a cancel cannot be undone. */
data class RequestCancelQuestion(val text: UiText)

/** [dates] is `Подана 12 ноября · обновлена 3 декабря`, null for a request the stored list lacks. */
data class RequestHeader(val name: String, val dates: UiText?, val status: UiText, val tone: RequestStatusTone)

sealed interface RequestSheetContent {
    /** my.itmo has not answered yet and no answer of this process is kept. */
    data object Loading : RequestSheetContent

    /** my.itmo did not answer and nothing is kept: [text] says why, the sheet offers `Повторить`. */
    data class Failed(val text: UiText) : RequestSheetContent

    /** The print files, then the fields; [fields] empty when my.itmo lists none. */
    data class Shown(val files: List<RequestFileRow>, val fields: List<RequestFieldRow>) : RequestSheetContent
}

/**
 * A print file: [name] my.itmo's file name (`Файл заявки` without one), [kind] `Заявление` (the request's own
 * application), `Готовый документ` (another download id) or `Файл заявки` (no id), [status] what a tap does, [note] the reason a download
 * failed or why the file does not open here. [key] names the file for [RequestSheetViewModel.openFile].
 */
data class RequestFileRow(
    val key: String,
    val name: UiText,
    val kind: UiText,
    val status: RequestFileStatus,
    val note: UiText? = null,
)

enum class RequestFileStatus {
    /** A tap downloads and opens it. */
    READY,

    /** On its way: a spinner, a tap does nothing. */
    DOWNLOADING,

    /** The last download failed ([RequestFileRow.note]); a tap tries again. */
    FAILED,

    /** my.itmo gives no id to download it by: no action. */
    UNAVAILABLE,
}

/**
 * A field of the request: [label] over [value]. [quiet] draws the value in the secondary colour: `Не заполнено`, or
 * a file field my.itmo gives no file of. A file field with its file has [file], a row to download and open it, in
 * place of the value; a `multiple_field` has its [blocks].
 */
data class RequestFieldRow(
    val label: String,
    val value: UiText,
    val quiet: Boolean = false,
    val file: RequestFileRow? = null,
    val blocks: List<RequestBlockRow> = emptyList(),
)

/** An entered block: [title] `Дисциплина 1` (the field's name and its number) over its sub-fields' [lines]. */
data class RequestBlockRow(val title: String, val lines: List<RequestFieldRow>)

/** What the sheet asks of its platform. */
sealed interface RequestSheetEvent {
    /**
     * Show the downloaded print file [key] at [uri] (`content://` or `file://`) in the system viewer; without one the
     * platform calls [RequestSheetViewModel.onOpenFailed].
     */
    data class OpenFile(val key: String, val uri: String, val mimeType: String) : RequestSheetEvent
}
