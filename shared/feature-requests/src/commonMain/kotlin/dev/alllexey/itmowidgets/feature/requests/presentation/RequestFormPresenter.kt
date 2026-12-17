package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileLimits
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormBlock
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormSubField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestTemplateAttachment
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format

/** Builds every text of the form, so Compose and SwiftUI only lay them out; the catalog is [RequestCatalogPresenter]. */
internal object RequestFormPresenter {

    /**
     * A dictionary whose first answer has at least this many options is searched on My ITMO as one types: My ITMO's
     * people, students and events dictionaries answer a first page of 20 for an empty query (read 2026-12-17).
     */
    const val SEARCH_PAGE = 20

    /** The form of [templateId] on my.itmo.ru, `/requests/new/<id>` (the address the site's own catalog links to). */
    fun website(templateId: Long?): AppRoutes.ItmoWeb =
        templateId?.let { AppRoutes.ItmoWeb.myItmo("/requests/new/$it") } ?: AppRoutes.ItmoWeb()

    /** A v2 form on my.itmo.ru by its alias, `/requests/new/<alias>`, as the site's catalog links it. */
    fun websiteV2(alias: String): AppRoutes.ItmoWeb = AppRoutes.ItmoWeb.myItmo("/requests/new/$alias")

    /** The form's head; the confirmation leaves out the description, so the template's name stands out. */
    fun header(form: RequestForm, description: Boolean = true) = RequestFormHeader(
        name = form.name,
        description = if (description) plainText(form.description).takeIf { it.isNotEmpty() } else null,
        units = form.units.takeIf { it.isNotEmpty() }
            ?.let { UiText.Res(RequestsStrings.requests_form_units, listOf(it.joinToString(", "))) },
    )

    fun closedReason(reason: String?): UiText =
        reason?.let(::plainText)?.takeIf { it.isNotEmpty() }?.let(UiText::Dynamic)
            ?: UiText.Res(RequestsStrings.requests_form_closed_text)

    fun input(kind: RequestFormFieldKind): RequestFormInput? = when (kind) {
        RequestFormFieldKind.TEXT -> RequestFormInput.TEXT
        RequestFormFieldKind.NUMBER -> RequestFormInput.NUMBER
        RequestFormFieldKind.DATE -> RequestFormInput.DATE
        RequestFormFieldKind.DATE_TIME -> RequestFormInput.DATE_TIME
        RequestFormFieldKind.CHOICE -> RequestFormInput.CHOICE
        RequestFormFieldKind.FILE -> RequestFormInput.FILE
        RequestFormFieldKind.BLOCKS -> RequestFormInput.BLOCKS
        RequestFormFieldKind.UNSUPPORTED -> null
    }

    /**
     * A visible field with its [value], its dictionary's [options] (null while none were asked) and its [error]. A
     * file field takes its upload's [file] state, a `multiple_field` its [blocks] rows.
     */
    fun field(
        field: RequestFormField,
        value: RequestFormValue?,
        options: OptionsState?,
        error: UiText?,
        file: FileState? = null,
        blocks: RequestFormBlocks? = null,
    ): RequestFormFieldRow? {
        val input = input(field.kind) ?: return null
        return row(
            key = RequestFieldKey(field.id),
            label = plainText(field.name).ifEmpty { "-" },
            input = input,
            required = field.required,
            readOnly = field.readOnly,
            multiple = field.multiple,
            dependsOn = field.dependsOn,
            note = field.note,
            value = value,
            options = options,
            error = error,
            file = file,
        ).copy(blocks = blocks)
    }

    /** The sub-field [index] of the block [block] of [field]. */
    fun subField(
        field: RequestFormField,
        block: RequestFormBlock,
        index: Int,
        sub: RequestFormSubField,
        options: OptionsState?,
        error: UiText?,
        file: FileState?,
    ): RequestFormFieldRow? {
        val input = input(sub.kind)?.takeIf { it != RequestFormInput.BLOCKS && it != RequestFormInput.DATE_TIME } ?: return null
        return row(
            key = RequestFieldKey(field.id, block.id, index),
            label = plainText(sub.name).ifEmpty { "-" },
            input = input,
            required = sub.required,
            readOnly = field.readOnly,
            multiple = false,
            dependsOn = sub.dependsOn,
            note = sub.note,
            value = block.values.getOrNull(index),
            options = options,
            error = error,
            file = file,
        )
    }

    private fun row(
        key: RequestFieldKey,
        label: String,
        input: RequestFormInput,
        required: Boolean,
        readOnly: Boolean,
        multiple: Boolean,
        dependsOn: Long?,
        note: String,
        value: RequestFormValue?,
        options: OptionsState?,
        error: UiText?,
        file: FileState?,
    ): RequestFormFieldRow {
        val chosen = (value as? RequestFormValue.Choice)?.options.orEmpty()
        val fileState = if (input == RequestFormInput.FILE) fileState(value, file) else null
        return RequestFormFieldRow(
            id = key.fieldId,
            key = key,
            label = label,
            input = input,
            required = required,
            readOnly = readOnly,
            text = (value as? RequestFormValue.Text)?.text.orEmpty(),
            shown = value?.let(::shown),
            moment = moment(value),
            multiple = multiple,
            options = if (input == RequestFormInput.CHOICE) choiceOptions(options, chosen) else null,
            note = plainText(note).takeIf { it.isNotEmpty() },
            // A failed upload says why on the file itself; "Заполните поле" would only repeat it.
            error = if (fileState is RequestFormFileState.Failed) null else error,
            searchable = input == RequestFormInput.CHOICE && searchable(options, dependsOn),
            file = fileState,
        )
    }

    /**
     * Whether a dictionary is searched on My ITMO: its first answer is a full page or longer ([SEARCH_PAGE]), or it
     * answered nothing for an empty query while depending on no other field (an events dictionary answers only to a
     * search).
     */
    fun searchable(options: OptionsState?, dependsOn: Long?): Boolean {
        val ready = options as? OptionsState.Ready ?: return false
        return ready.options.size >= SEARCH_PAGE || ready.options.isEmpty() && dependsOn == null
    }

    private fun fileState(value: RequestFormValue?, file: FileState?): RequestFormFileState = when (file) {
        is FileState.Uploading -> RequestFormFileState.Uploading(file.name, file.size?.let(::size))
        is FileState.Failed -> RequestFormFileState.Failed(file.name, file.size?.let(::size), file.reason, retry = true)
        is FileState.TooLarge -> RequestFormFileState.Failed(
            file.name,
            file.size?.let(::size),
            UiText.Res(RequestsStrings.requests_form_file_too_large, listOf(RequestFileLimits.MAX_BYTES / MEGABYTE)),
            retry = false,
        )
        null -> (value as? RequestFormValue.File)?.file
            ?.let { RequestFormFileState.Uploaded(it.name, size(it.size)) }
            ?: RequestFormFileState.Empty
    }

    /** `340 КБ`, `1,2 МБ`: a file's size as the student reads it. */
    fun size(bytes: Long): UiText {
        if (bytes < MEGABYTE) return UiText.Res(RequestsStrings.requests_form_file_kb, listOf(((bytes + KILOBYTE - 1) / KILOBYTE).coerceAtLeast(1)))
        val tenths = (bytes * 10 + MEGABYTE / 2) / MEGABYTE
        return UiText.Res(RequestsStrings.requests_form_file_mb, listOf(tenths / 10, tenths % 10))
    }

    private fun choiceOptions(state: OptionsState?, chosen: List<RequestFormOption>): RequestFormOptions = when (state) {
        null, is OptionsState.Loading -> RequestFormOptions.Loading
        is OptionsState.Failed -> RequestFormOptions.Failed
        is OptionsState.Ready -> optionRows(state.options, chosen)
    }

    /** [options] with the [chosen] ones marked. */
    fun optionRows(options: List<RequestFormOption>, chosen: List<RequestFormOption>): RequestFormOptions.Ready {
        val ids = chosen.map { it.id }.toSet()
        return RequestFormOptions.Ready(options.map { RequestFormOptionRow(it.id, it.text, it.id in ids) })
    }

    /** The blocks of [field] as rows: numbered, each with its sub-fields, remove while more than one, add below the max. */
    fun blocks(
        field: RequestFormField,
        value: RequestFormValue?,
        sub: (RequestFormBlock, Int, RequestFormSubField) -> RequestFormFieldRow?,
        blockError: (RequestFormBlock) -> UiText?,
    ): RequestFormBlocks {
        val blocks = (value as? RequestFormValue.Blocks)?.blocks.orEmpty()
        val name = plainText(field.name).ifEmpty { "-" }
        val editable = !field.readOnly
        return RequestFormBlocks(
            blocks = blocks.mapIndexed { index, block ->
                val title = "$name ${index + 1}"
                RequestFormBlockRow(
                    id = block.id,
                    title = title,
                    fields = field.subFields.mapIndexedNotNull { column, subField -> sub(block, column, subField) },
                    error = blockError(block),
                    remove = if (editable && blocks.size > 1) UiText.Res(RequestsStrings.requests_form_block_remove, listOf(title)) else null,
                )
            },
            add = if (editable && blocks.size < (field.maxBlocks ?: Int.MAX_VALUE)) {
                UiText.Res(RequestsStrings.requests_form_block_add, listOf(name))
            } else {
                null
            },
        )
    }

    /** The template's attachments as file rows: a tap downloads and opens one, as a request's print files. */
    fun attachments(
        attachments: List<RequestTemplateAttachment>,
        downloading: String?,
        failed: Map<String, UiText>,
    ): List<RequestFileRow> = attachments.map { attachment ->
        val key = attachmentKey(attachment)
        RequestFileRow(
            key = key,
            name = attachment.name.takeIf { it.isNotBlank() }?.let(UiText::Dynamic) ?: UiText.Res(RequestsStrings.requests_file_unnamed),
            kind = UiText.Res(RequestsStrings.requests_form_attachment),
            status = when {
                downloading == key -> RequestFileStatus.DOWNLOADING
                key in failed -> RequestFileStatus.FAILED
                else -> RequestFileStatus.READY
            },
            note = if (downloading == key) null else failed[key],
        )
    }

    fun attachmentKey(attachment: RequestTemplateAttachment): String = "attachment-${attachment.fileId}"

    /** The lines of the confirmation for [field]: one, or one per block of a `multiple_field`. */
    fun confirmRows(field: RequestFormField, value: RequestFormValue?): List<RequestConfirmRow> {
        val label = plainText(field.name).ifEmpty { "-" }
        if (value is RequestFormValue.Blocks && field.kind == RequestFormFieldKind.BLOCKS) {
            return value.blocks.mapIndexed { index, block ->
                val lines = field.subFields.mapIndexedNotNull { column, sub ->
                    block.values.getOrNull(column)?.let(::shown)?.let { "${plainText(sub.name).ifEmpty { "-" }}: $it" }
                }
                val title = "$label ${index + 1}"
                if (lines.isEmpty()) {
                    RequestConfirmRow(title, UiText.Res(RequestsStrings.requests_field_empty), quiet = true)
                } else {
                    RequestConfirmRow(title, UiText.Dynamic(lines.joinToString("\n")))
                }
            }
        }
        return listOf(confirmRow(field, value))
    }

    /** A line of the confirmation: the value as the student will send it, `Не заполнено` for an empty one. */
    fun confirmRow(field: RequestFormField, value: RequestFormValue?): RequestConfirmRow {
        val label = plainText(field.name).ifEmpty { "-" }
        val text = value?.let(::shown)
        return if (text == null) {
            RequestConfirmRow(label, UiText.Res(RequestsStrings.requests_field_empty), quiet = true)
        } else {
            RequestConfirmRow(label, UiText.Dynamic(text))
        }
    }

    /** The value as text: trimmed text, `1 сентября 2025`, `18 декабря 2026, 14:30`, options comma-joined, a file's name. */
    fun shown(value: RequestFormValue): String? = when (value) {
        is RequestFormValue.Text -> value.text.trim().takeIf { it.isNotEmpty() }
        is RequestFormValue.Date -> value.date?.format(DateTexts.DAY_MONTH_YEAR)
        is RequestFormValue.DateTime -> value.dateTime?.let { "${it.date.format(DateTexts.DAY_MONTH_YEAR)}, ${it.time.format(DateTexts.TIME)}" }
        is RequestFormValue.Choice -> value.options.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.text }
        is RequestFormValue.File -> value.file?.name
        is RequestFormValue.Blocks -> null
        RequestFormValue.Untouched -> null
    }

    fun moment(value: RequestFormValue?): RequestFormMoment? = when (value) {
        is RequestFormValue.Date -> value.date?.let(::moment)
        is RequestFormValue.DateTime -> value.dateTime?.let { moment(it.date).copy(hour = it.hour, minute = it.minute) }
        else -> null
    }

    fun moment(date: LocalDate) = RequestFormMoment(date.year, date.month.ordinal + 1, date.day)

    fun date(moment: RequestFormMoment): LocalDate? = runCatching { LocalDate(moment.year, moment.month, moment.day) }.getOrNull()

    fun dateTime(moment: RequestFormMoment): LocalDateTime? =
        runCatching { LocalDateTime(moment.year, moment.month, moment.day, moment.hour, moment.minute) }.getOrNull()

    /**
     * My ITMO's HTML (a template's description, a field's hint) as plain text: a line break for `<br>` and the end of a
     * paragraph or list item, other tags dropped, character references decoded, blank lines collapsed.
     */
    fun plainText(html: String): String = htmlText(
        html.replace(BREAK, "\n").replace(TAG, ""),
    ).replace('\u00A0', ' ').replace(BLANK_LINES, "\n\n").lines().joinToString("\n") { it.trim() }.trim()

    private val BREAK = Regex("""<br\s*/?>|</p>|</li>|</div>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]*>""")
    private val BLANK_LINES = Regex("""\n\s*\n+""")
    private const val KILOBYTE = 1024L
    private const val MEGABYTE = 1024L * 1024

    fun unknown(error: AppError): RequestFormResult = RequestFormResult.Unknown(error.toUiText())

    /** A dictionary's options for one value of the field it depends on ([dependsOn], "" for none). */
    sealed interface OptionsState {
        val dependsOn: String

        data class Loading(override val dependsOn: String) : OptionsState

        data class Failed(override val dependsOn: String) : OptionsState

        data class Ready(override val dependsOn: String, val options: List<RequestFormOption>) : OptionsState
    }

    /** A file field's upload that is not (yet) its value: on its way, failed, or over the app's limit. */
    sealed interface FileState {
        val name: String
        val size: Long?

        data class Uploading(override val name: String, override val size: Long?) : FileState {
            override fun toString(): String = "Uploading"
        }

        data class Failed(override val name: String, override val size: Long?, val reason: UiText) : FileState {
            override fun toString(): String = "Failed"
        }

        data class TooLarge(override val name: String, override val size: Long?) : FileState {
            override fun toString(): String = "TooLarge"
        }
    }
}
