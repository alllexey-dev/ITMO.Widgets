package dev.alllexey.itmowidgets.feature.requests.domain

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * A template of My ITMO's catalog: [name] as My ITMO writes it, [category] its group (`Заказ документов`). A v1
 * template ([v2Alias] null) opens by [id], on the website for enrollment changes; a v2 form (a SurveyJS schema
 * the app does not render) has its [v2Alias] and opens its page on my.itmo.ru.
 */
data class RequestCatalogEntry(val id: Long, val name: String, val category: String, val v2Alias: String? = null) {
    internal val websiteOnly: Boolean get() = v2Alias != null || EnrollmentChanges.matches(name, category)
}

/**
 * The live form of a template: [name], [description] (My ITMO's HTML), the [units] that handle it, the files My ITMO
 * attaches to it ([attachments]: samples, instructions) and its [fields] in My ITMO's order, the hidden ones included.
 * [availability] says whether the app shows the form. Fields hold the student's prefilled data (e-mail, name, phone):
 * [toString] carries none of it.
 */
data class RequestForm(
    val templateId: Long,
    val name: String,
    val description: String,
    val units: List<String>,
    val availability: RequestFormAvailability,
    val fields: List<RequestFormField>,
    val attachments: List<RequestTemplateAttachment> = emptyList(),
) {
    override fun toString(): String = "RequestForm($templateId, $availability, ${fields.size} fields)"
}

/** A file My ITMO attaches to a template ([fileId] for `downloadRequestTemplateFile`), shown with its [name]. */
data class RequestTemplateAttachment(val fileId: String, val name: String) {
    override fun toString(): String = "RequestTemplateAttachment"
}

sealed interface RequestFormAvailability {
    /** The app shows the form. */
    data object Open : RequestFormAvailability

    /** My ITMO says the student cannot file it now (`user_can_apply_now = false`); [reason] is its text, if any. */
    data class Closed(val reason: String?) : RequestFormAvailability {
        override fun toString(): String = "Closed"
    }

    /**
     * Filed on my.itmo.ru only: an enrollment change or a visible or required field the app does not render (a kind My ITMO's
     * templates never had when this was written, or a `multiple_field` with such a sub-field).
     */
    data object OnWebsite : RequestFormAvailability
}

/**
 * One field of a form. [shownInitially] is My ITMO's starting visibility, later changed by its `form_update`;
 * [dependsOn] the field whose value filters this dictionary's options; [initial] the prefilled value. A
 * [RequestFormFieldKind.BLOCKS] field has [subFields], the columns of each block, and takes at most [maxBlocks] blocks
 * (null: no limit).
 */
data class RequestFormField(
    val id: Long,
    val name: String,
    val kind: RequestFormFieldKind,
    val required: Boolean,
    val readOnly: Boolean,
    val shownInitially: Boolean,
    val dependsOn: Long?,
    val multiple: Boolean,
    val initial: RequestFormValue,
    val note: String,
    val subFields: List<RequestFormSubField> = emptyList(),
    val maxBlocks: Int? = null,
) {
    override fun toString(): String = "RequestFormField($id, $kind)"
}

/**
 * A column of every block of a `multiple_field`: [name], its [kind] (text, number, date, choice or file), whether every
 * block must fill it ([required]), My ITMO's hint ([note]) and, for a choice, the top-level field its options depend
 * on ([dependsOn]).
 */
data class RequestFormSubField(
    val name: String,
    val kind: RequestFormFieldKind,
    val required: Boolean,
    val note: String,
    val dependsOn: Long?,
) {
    override fun toString(): String = "RequestFormSubField($kind)"
}

/**
 * The field kinds of the native form: My ITMO's `text`, `number`, `date`, `date_time`, `dictionary` ([CHOICE]),
 * `file` and `multiple_field` ([BLOCKS]); [UNSUPPORTED] for any other, which sends the form to the website.
 */
enum class RequestFormFieldKind {
    TEXT,
    NUMBER,
    DATE,
    DATE_TIME,
    CHOICE,
    FILE,
    BLOCKS,
    UNSUPPORTED,
    ;

    val supported: Boolean get() = this != UNSUPPORTED
}

/** A field's value as the student set it; personal, so [toString] never shows it. */
sealed interface RequestFormValue {
    val isEmpty: Boolean

    data class Text(val text: String) : RequestFormValue {
        override val isEmpty: Boolean get() = text.isBlank()

        override fun toString(): String = "Text"
    }

    data class Date(val date: LocalDate?) : RequestFormValue {
        override val isEmpty: Boolean get() = date == null

        override fun toString(): String = "Date"
    }

    data class DateTime(val dateTime: LocalDateTime?) : RequestFormValue {
        override val isEmpty: Boolean get() = dateTime == null

        override fun toString(): String = "DateTime"
    }

    /** The chosen options of a dictionary, in the order picked; empty for none. */
    data class Choice(val options: List<RequestFormOption>) : RequestFormValue {
        override val isEmpty: Boolean get() = options.isEmpty()

        override fun toString(): String = "Choice(${options.size})"
    }

    /** The uploaded [file] of a file field; null while none is attached. */
    data class File(val file: RequestFormFile?) : RequestFormValue {
        override val isEmpty: Boolean get() = file == null

        override fun toString(): String = "File(${file != null})"
    }

    /** The blocks of a `multiple_field`, at least one; empty when every value of every block is. */
    data class Blocks(val blocks: List<RequestFormBlock>) : RequestFormValue {
        override val isEmpty: Boolean get() = blocks.all { block -> block.values.all { it.isEmpty } }

        override fun toString(): String = "Blocks(${blocks.size})"
    }

    /** A field the app does not fill: sent as My ITMO prefilled it. */
    data object Untouched : RequestFormValue {
        override val isEmpty: Boolean get() = true
    }
}

/**
 * One block of a `multiple_field`: [values] one per sub-field, in their order ([RequestFormValue.Text],
 * [RequestFormValue.Date], [RequestFormValue.Choice] or [RequestFormValue.File]); [id] names it while blocks are added
 * and removed.
 */
data class RequestFormBlock(val id: Long, val values: List<RequestFormValue>) {
    override fun toString(): String = "RequestFormBlock($id)"
}

/**
 * A file stored by My ITMO's upload: [serverName] is the field's value, [name] the file's own name and [size] its
 * bytes, both only for the student's eyes. Personal: [toString] shows none of it.
 */
data class RequestFormFile(val serverName: String, val name: String, val size: Long) {
    override fun toString(): String = "RequestFormFile"
}

/**
 * A file the student picked on the device, read only for its upload and never stored. [size] is what the platform
 * says before reading (null when it does not tell); [read] returns the bytes, or null when there are more than
 * [limit] of them. Platforms implement it over their pickers (Android a `content://` address, iOS a file or a photo).
 */
interface RequestPickedFile {
    val name: String
    val mimeType: String
    val size: Long?

    /** The bytes, blocking, at most [limit] of them; null when the file is larger. Throws when it cannot be read. */
    fun read(limit: Long): ByteArray?
}

/** The app's own limit on one attached file: My ITMO's is unknown, templates state theirs only in their hints. */
object RequestFileLimits {
    const val MAX_BYTES: Long = 25L * 1024 * 1024
}

/** What an upload of a picked file ended with. */
sealed interface RequestUploadOutcome {
    data class Uploaded(val file: RequestFormFile) : RequestUploadOutcome

    /** Larger than [RequestFileLimits.MAX_BYTES]: nothing was sent. */
    data object TooLarge : RequestUploadOutcome

    /** Not stored: [error] says why; uploading again is harmless. */
    data class Failed(val error: AppError) : RequestUploadOutcome
}

/** An option of a dictionary field: [id] is what My ITMO takes, [text] what it shows. */
data class RequestFormOption(val id: String, val text: String) {
    override fun toString(): String = "RequestFormOption"
}

/** What My ITMO's `form_update` answered: fields that became visible and hidden. */
data class RequestFormVisibility(val show: Set<Long>, val hide: Set<Long>)

/**
 * A field My ITMO rejected on submit: [fieldId] null or unknown when it named none; [text] as My ITMO wrote it;
 * [blocks] the errors of single blocks of a `multiple_field`.
 */
data class RequestFieldProblem(
    val fieldId: Long?,
    val text: String,
    val blocks: List<RequestBlockProblem> = emptyList(),
) {
    override fun toString(): String = "RequestFieldProblem($fieldId, ${blocks.size})"
}

/**
 * An error of a block of a `multiple_field`: [block] and [subField] 1-based as My ITMO numbers them (null when it gave
 * none; [subField] null for the whole block), [text] as it wrote it.
 */
data class RequestBlockProblem(val block: Int?, val subField: Int?, val text: String) {
    override fun toString(): String = "RequestBlockProblem($block, $subField)"
}

/** The one submit of a form and what is known after it. */
sealed interface RequestSubmitOutcome {
    /** The current catalog no longer allows native submission. No write took place. */
    data object OnWebsite : RequestSubmitOutcome

    /** My ITMO filed it as [requestId]; the list is read again. */
    data class Filed(val requestId: Long) : RequestSubmitOutcome

    /** My ITMO checked the values and filed nothing: [problems], one per rejected field. */
    data class Invalid(val problems: List<RequestFieldProblem>) : RequestSubmitOutcome

    /** My ITMO refused with its own [text] and filed nothing. */
    data class Refused(val text: String) : RequestSubmitOutcome {
        override fun toString(): String = "Refused"
    }

    /** Nothing was filed: the demo, no connection before the send, a rejected session, a 4xx without a text. */
    data class Failed(val error: AppError) : RequestSubmitOutcome

    /**
     * The answer was lost (no connection or timeout during the send, a 5xx without a text, an unreadable answer):
     * the request may or may not be filed. [check] is what a read of the own requests after it said.
     */
    data class Unconfirmed(val check: RequestFiledCheck) : RequestSubmitOutcome
}

/** Whether a new request of the template appeared in the own requests after a lost answer. */
sealed interface RequestFiledCheck {
    /** A request of the template that was not there before the send: it was filed. */
    data class Appeared(val requestId: Long) : RequestFiledCheck

    /** The list was read and has no new request of the template. */
    data object NotAppeared : RequestFiledCheck

    /** The list could not be read: [error]. Nobody can tell whether it was filed. */
    data class Unknown(val error: AppError) : RequestFiledCheck
}

/**
 * Where a dictionary's options are asked for: the field [fieldId], or with [subField] (0-based) the column of that
 * `multiple_field`.
 */
data class RequestDictionaryRef(val fieldId: Long, val subField: Int? = null)

/**
 * The native form's data: My ITMO's catalog, a template's live form, a dictionary's options, the visibility
 * `form_update` computes, file uploads and the one write, [submit]. Each call asks My ITMO; nothing is stored on the
 * disk.
 */
interface RequestFormRepository {
    /**
     * Every template of My ITMO's catalog in its order, then the v2 forms merged into its categories by name (a v2
     * category the catalog lacks comes last). A failed v2 list leaves only the v1 catalog.
     */
    suspend fun catalog(): AppResult<List<RequestCatalogEntry>>

    /** The live form of [templateId], checked against the kinds the app renders. */
    suspend fun form(templateId: Long): AppResult<RequestForm>

    /**
     * The options of the dictionary [ref], filtered by the current value of the field it depends on; [query] is the
     * typed text of a search, null for the first answer (which may be only a first page).
     */
    suspend fun options(
        templateId: Long,
        ref: RequestDictionaryRef,
        values: Map<Long, RequestFormValue>,
        query: String? = null,
    ): AppResult<List<RequestFormOption>>

    /** My ITMO's `form_update` after [changed] changed, with every field of the form in [values]. */
    suspend fun visibility(
        templateId: Long,
        changed: Long,
        values: Map<Long, RequestFormValue>,
    ): AppResult<RequestFormVisibility>

    /**
     * Uploads [file] for a file field: reads it (nothing is sent past [RequestFileLimits.MAX_BYTES]) and stores it on
     * My ITMO. Repeatable and harmless: an upload files nothing. The bytes are held only for the call.
     */
    suspend fun upload(file: RequestPickedFile): RequestUploadOutcome

    /** Downloads the template's attachment and saves it for the system viewer, as the request sheet's files. */
    suspend fun attachment(attachment: RequestTemplateAttachment): AppResult<OpenedRequestFile>

    /**
     * Files the request with the [visible] fields' values: reads the own requests first (nothing is sent when that
     * fails), sends once, never again on its own, then reads the own requests: to refresh the list, and after a lost
     * answer to tell whether a request of the template appeared. Runs to its end even when the screen closes.
     */
    suspend fun submit(templateId: Long, values: Map<Long, RequestFormValue>, visible: Set<Long>): RequestSubmitOutcome

    /**
     * Reads the own requests again after an [RequestSubmitOutcome.Unconfirmed] of [templateId], against the requests
     * known before that submit; sends nothing. Without such a submit in this process it cannot tell.
     */
    suspend fun check(templateId: Long): RequestFiledCheck
}
