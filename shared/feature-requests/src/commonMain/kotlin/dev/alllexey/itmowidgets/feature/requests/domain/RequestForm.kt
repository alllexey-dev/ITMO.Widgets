package dev.alllexey.itmowidgets.feature.requests.domain

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * The templates the app files with its own form (issue #712): the certificates of My ITMO's `Заказ документов`. A
 * whitelist, not "every template that fits": a request the app files creates work for an office, so each one was
 * looked at. Templates about the student's status are never here.
 */
object NativeRequestTemplates {
    /** Справка с места учебы, Справка об обучении, Выписка из зачётки, Справка о стипендии, Справка-вызов, 7826. */
    val IDS: Set<Long> = setOf(2706L, 2846L, 3146L, 3706L, 2966L, 7826L)

    fun isNative(templateId: Long): Boolean = templateId in IDS
}

/** A template of My ITMO's catalog: [name] as My ITMO writes it, [category] its group (`Заказ документов`). */
data class RequestCatalogEntry(val id: Long, val name: String, val category: String)

/**
 * The live form of a template: [name], [description] (My ITMO's HTML), the [units] that handle it and its [fields] in
 * My ITMO's order, the hidden ones included. [availability] says whether the app shows the form. Fields hold the
 * student's prefilled data (e-mail, name, phone): [toString] carries none of it.
 */
data class RequestForm(
    val templateId: Long,
    val name: String,
    val description: String,
    val units: List<String>,
    val availability: RequestFormAvailability,
    val fields: List<RequestFormField>,
) {
    override fun toString(): String = "RequestForm($templateId, $availability, ${fields.size} fields)"
}

sealed interface RequestFormAvailability {
    /** The app shows the form. */
    data object Open : RequestFormAvailability

    /** My ITMO says the student cannot file it now (`user_can_apply_now = false`); [reason] is its text, if any. */
    data class Closed(val reason: String?) : RequestFormAvailability {
        override fun toString(): String = "Closed"
    }

    /**
     * Filed on my.itmo.ru only: a visible or required field of a kind the app does not fill (`file`,
     * `multiple_field`, an unknown one), or a template outside [NativeRequestTemplates].
     */
    data object OnWebsite : RequestFormAvailability
}

/**
 * One field of a form. [shownInitially] is My ITMO's starting visibility, later changed by its `form_update`;
 * [dependsOn] the field whose value filters this dictionary's options; [initial] the prefilled value.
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
) {
    override fun toString(): String = "RequestFormField($id, $kind)"
}

/** The field kinds the native form fills, and [UNSUPPORTED] for the rest (`file`, `multiple_field`, unknown ones). */
enum class RequestFormFieldKind {
    TEXT,
    NUMBER,
    DATE,
    DATE_TIME,
    CHOICE,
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

    /** A field the app does not fill: sent as My ITMO prefilled it. */
    data object Untouched : RequestFormValue {
        override val isEmpty: Boolean get() = true
    }
}

/** An option of a dictionary field: [id] is what My ITMO takes, [text] what it shows. */
data class RequestFormOption(val id: String, val text: String) {
    override fun toString(): String = "RequestFormOption"
}

/** What My ITMO's `form_update` answered: fields that became visible and hidden. */
data class RequestFormVisibility(val show: Set<Long>, val hide: Set<Long>)

/** A field My ITMO rejected on submit: [fieldId] null or unknown when it named none; [text] as My ITMO wrote it. */
data class RequestFieldProblem(val fieldId: Long?, val text: String) {
    override fun toString(): String = "RequestFieldProblem($fieldId)"
}

/** The one submit of a form and what is known after it. */
sealed interface RequestSubmitOutcome {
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
 * The native form's data: My ITMO's catalog, a template's live form, a dictionary's options, the visibility
 * `form_update` computes and the one write, [submit]. Each call asks My ITMO; nothing is stored on the disk.
 */
interface RequestFormRepository {
    /** Every template of My ITMO's catalog in its order; the screen picks the native ones. */
    suspend fun catalog(): AppResult<List<RequestCatalogEntry>>

    /** The live form of [templateId], checked against the kinds the app fills. */
    suspend fun form(templateId: Long): AppResult<RequestForm>

    /** The options of the dictionary [fieldId], filtered by the current value of the field it depends on. */
    suspend fun options(
        templateId: Long,
        fieldId: Long,
        values: Map<Long, RequestFormValue>,
    ): AppResult<List<RequestFormOption>>

    /** My ITMO's `form_update` after [changed] changed, with every field of the form in [values]. */
    suspend fun visibility(
        templateId: Long,
        changed: Long,
        values: Map<Long, RequestFormValue>,
    ): AppResult<RequestFormVisibility>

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
