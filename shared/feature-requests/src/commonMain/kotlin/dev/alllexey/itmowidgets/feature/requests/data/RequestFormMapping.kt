package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.requests.RequestCategory
import dev.alllexey.itmoapi.myitmo.requests.RequestField
import dev.alllexey.itmoapi.myitmo.requests.RequestFieldKind
import dev.alllexey.itmoapi.myitmo.requests.RequestOption
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestFormValue as ApiValue
import dev.alllexey.itmowidgets.feature.requests.domain.NativeRequestTemplates
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format.char

/** The catalog flattened in My ITMO's order: categories as listed, templates as listed in each. */
internal fun List<RequestCategory>.toEntries(): List<RequestCatalogEntry> = flatMap { category ->
    category.requests.map { RequestCatalogEntry(it.id, it.name.trim(), category.name.trim()) }
}

/**
 * The form of [templateId]: closed when My ITMO says so, on the website when the template is not native or a field
 * that is visible or required is of a kind the app does not fill.
 */
internal fun RequestTemplate.toForm(templateId: Long): RequestForm {
    val fields = fieldsData.map { it.toField() }
    val availability = when {
        !NativeRequestTemplates.isNative(templateId) -> RequestFormAvailability.OnWebsite
        userCanApplyNow == false -> RequestFormAvailability.Closed(userCannotApplyNowReason?.trim()?.takeIf { it.isNotEmpty() })
        fields.any { !it.kind.supported && (it.shownInitially || it.required) } -> RequestFormAvailability.OnWebsite
        else -> RequestFormAvailability.Open
    }
    return RequestForm(
        templateId = templateId,
        name = templateName.trim(),
        description = templateDescription,
        units = responsibleUnits.map { it.depName.trim() }.filter { it.isNotEmpty() },
        availability = availability,
        fields = fields,
    )
}

private fun RequestField.toField(): RequestFormField {
    val kind = when (kind) {
        RequestFieldKind.TEXT -> RequestFormFieldKind.TEXT
        RequestFieldKind.NUMBER -> RequestFormFieldKind.NUMBER
        RequestFieldKind.DATE -> RequestFormFieldKind.DATE
        RequestFieldKind.DATE_TIME -> RequestFormFieldKind.DATE_TIME
        RequestFieldKind.DICTIONARY -> RequestFormFieldKind.CHOICE
        RequestFieldKind.FILE, RequestFieldKind.MULTIPLE_FIELD, RequestFieldKind.UNKNOWN -> RequestFormFieldKind.UNSUPPORTED
    }
    return RequestFormField(
        id = fieldId,
        name = fieldName.trim(),
        kind = kind,
        required = required,
        readOnly = disabled,
        shownInitially = shownInitially,
        dependsOn = dependentFieldId,
        multiple = multipleChoice,
        initial = initialValue(kind),
        note = fieldNote,
    )
}

/** My ITMO's prefilled value as the site starts the form; a date it wrote otherwise is no date. */
private fun RequestField.initialValue(kind: RequestFormFieldKind): RequestFormValue = when (kind) {
    RequestFormFieldKind.TEXT, RequestFormFieldKind.NUMBER -> RequestFormValue.Text(defaultValue)
    RequestFormFieldKind.DATE -> RequestFormValue.Date(runCatching { LocalDate.parse(defaultValue.trim(), WIRE_DATE) }.getOrNull())
    RequestFormFieldKind.DATE_TIME ->
        RequestFormValue.DateTime(runCatching { LocalDateTime.parse(defaultValue.trim(), WIRE_DATE_TIME) }.getOrNull())
    RequestFormFieldKind.CHOICE ->
        RequestFormValue.Choice(listOfNotNull(initDictionary?.takeIf { it.id.isNotEmpty() }?.toOption()))
    RequestFormFieldKind.UNSUPPORTED -> RequestFormValue.Untouched
}

internal fun RequestOption.toOption() = RequestFormOption(id, text.trim())

/**
 * [value] of this field as My ITMO takes it, through MyItmoApi's builders: a number with a decimal comma gets a point,
 * text is trimmed; a field the app does not fill (or a value of another kind) goes as My ITMO prefilled it.
 */
internal fun RequestField.encode(value: RequestFormValue?): ApiValue = when {
    value is RequestFormValue.Text && kind == RequestFieldKind.TEXT -> ApiValue.text(this, value.text.trim())
    value is RequestFormValue.Text && kind == RequestFieldKind.NUMBER -> ApiValue.text(this, value.text.trim().replace(',', '.'))
    value is RequestFormValue.Date && kind == RequestFieldKind.DATE ->
        value.date?.let { ApiValue.date(this, it) } ?: ApiValue.empty(this)
    value is RequestFormValue.DateTime && kind == RequestFieldKind.DATE_TIME ->
        value.dateTime?.let { ApiValue.dateTime(this, it) } ?: ApiValue.empty(this)
    value is RequestFormValue.Choice && kind == RequestFieldKind.DICTIONARY ->
        ApiValue.options(this, value.options.map { it.id }.let { if (multipleChoice) it else it.take(1) })
    else -> ApiValue.initial(this)
}

private val WIRE_DATE = LocalDate.Format { day(); char('.'); monthNumber(); char('.'); year() }
private val WIRE_DATE_TIME = LocalDateTime.Format {
    day(); char('.'); monthNumber(); char('.'); year(); char(' '); hour(); char(':'); minute()
}
