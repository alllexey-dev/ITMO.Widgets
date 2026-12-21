package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.requests.RequestCategory
import dev.alllexey.itmoapi.myitmo.requests.RequestField
import dev.alllexey.itmoapi.myitmo.requests.RequestFieldKind
import dev.alllexey.itmoapi.myitmo.requests.RequestOption
import dev.alllexey.itmoapi.myitmo.requests.RequestSubField
import dev.alllexey.itmoapi.myitmo.requests.RequestSubFieldKind
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestV2Category
import dev.alllexey.itmoapi.myitmo.requests.RequestFormValue as ApiValue
import dev.alllexey.itmowidgets.feature.requests.domain.EnrollmentChanges
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormBlock
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormSubField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestTemplateAttachment
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format.char

/** The catalog flattened in My ITMO's order: categories as listed, templates as listed in each. */
internal fun List<RequestCategory>.toEntries(): List<RequestCatalogEntry> {
    val byId = linkedMapOf<Long, RequestCatalogEntry>()
    for (category in this) {
        for (request in category.requests) {
            val entry = RequestCatalogEntry(request.id, request.name.trim(), category.name.trim())
            // A duplicate in a generic category cannot override a website-only entry.
            if (request.id !in byId || entry.websiteOnly) byId[request.id] = entry
        }
    }
    return byId.values.toList()
}

internal fun websiteForm(id: Long, name: String) =
    RequestForm(id, name.trim(), "", emptyList(), RequestFormAvailability.OnWebsite, emptyList())

/**
 * The v2 forms after the v1 [entries], as the site's catalog merges them: a v2 category takes the name of the v1
 * category of the same name (letter case and spaces at the ends aside), so its forms join that group after its v1
 * templates; a category the v1 catalog lacks becomes a group of its own at the end, in My ITMO's `sortOrder` (those
 * without one last). A form without an alias (and without an id to fall back on) cannot be opened and is left out.
 */
internal fun mergeV2(entries: List<RequestCatalogEntry>, v2: List<RequestV2Category>): List<RequestCatalogEntry> {
    val v1Names = entries.map { it.category }.distinct().associateBy { it.lowercase() }
    val forms = v2
        .withIndex()
        .sortedWith(compareBy({ it.value.sortOrder == null }, { it.value.sortOrder ?: 0 }, { it.index }))
        .flatMap { (_, category) ->
            val name = category.name.trim()
            val group = v1Names[name.lowercase()] ?: name
            category.forms.mapNotNull { form ->
                val alias = form.alias.trim().ifEmpty { form.id.trim() }.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                RequestCatalogEntry(0, form.name.trim(), group, v2Alias = alias)
            }
        }
    return entries + forms
}

/**
 * The form of [templateId]: closed when My ITMO says so, on the website when a field that is visible or required is of
 * a kind the app does not render ([RequestFormFieldKind.UNSUPPORTED]).
 */
internal fun RequestTemplate.toForm(templateId: Long): RequestForm {
    if (EnrollmentChanges.matches(templateName)) return websiteForm(templateId, templateName)
    val fields = fieldsData.map { it.toField() }
    val availability = when {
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
        attachments = templateFiles
            .filter { it.fileId.isNotBlank() }
            .map { RequestTemplateAttachment(it.fileId.trim(), it.fileName.trim()) },
    )
}

private fun RequestField.toField(): RequestFormField {
    val subFields = multipleFieldData.map { it.toSubField() }
    val kind = when (kind) {
        RequestFieldKind.TEXT -> RequestFormFieldKind.TEXT
        RequestFieldKind.NUMBER -> RequestFormFieldKind.NUMBER
        RequestFieldKind.DATE -> RequestFormFieldKind.DATE
        RequestFieldKind.DATE_TIME -> RequestFormFieldKind.DATE_TIME
        RequestFieldKind.DICTIONARY -> RequestFormFieldKind.CHOICE
        RequestFieldKind.FILE -> RequestFormFieldKind.FILE
        // Blocks are rendered when every column is of a kind the app renders; a block without columns has nothing to fill.
        RequestFieldKind.MULTIPLE_FIELD ->
            if (subFields.isNotEmpty() && subFields.all { it.kind.supported }) RequestFormFieldKind.BLOCKS else RequestFormFieldKind.UNSUPPORTED
        RequestFieldKind.UNKNOWN -> RequestFormFieldKind.UNSUPPORTED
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
        initial = initialValue(kind, subFields),
        note = fieldNote,
        subFields = subFields,
        maxBlocks = multipleFieldMaxBlock?.coerceAtLeast(1),
    )
}

private fun RequestSubField.toSubField() = RequestFormSubField(
    name = name.trim(),
    kind = when (kind) {
        RequestSubFieldKind.TEXT -> RequestFormFieldKind.TEXT
        RequestSubFieldKind.NUMBER -> RequestFormFieldKind.NUMBER
        RequestSubFieldKind.DATE -> RequestFormFieldKind.DATE
        RequestSubFieldKind.DICTIONARY -> if (dictionary != null) RequestFormFieldKind.CHOICE else RequestFormFieldKind.UNSUPPORTED
        RequestSubFieldKind.FILE -> RequestFormFieldKind.FILE
        RequestSubFieldKind.UNKNOWN -> RequestFormFieldKind.UNSUPPORTED
    },
    required = required,
    note = notice,
    dependsOn = dependsId,
)

/** My ITMO's prefilled value as the site starts the form; a date it wrote otherwise is no date. */
private fun RequestField.initialValue(kind: RequestFormFieldKind, subFields: List<RequestFormSubField>): RequestFormValue = when (kind) {
    RequestFormFieldKind.TEXT, RequestFormFieldKind.NUMBER -> RequestFormValue.Text(defaultValue)
    RequestFormFieldKind.DATE -> RequestFormValue.Date(runCatching { LocalDate.parse(defaultValue.trim(), WIRE_DATE) }.getOrNull())
    RequestFormFieldKind.DATE_TIME ->
        RequestFormValue.DateTime(runCatching { LocalDateTime.parse(defaultValue.trim(), WIRE_DATE_TIME) }.getOrNull())
    RequestFormFieldKind.CHOICE ->
        RequestFormValue.Choice(listOfNotNull(initDictionary?.takeIf { it.id.isNotEmpty() }?.toOption()))
    RequestFormFieldKind.FILE -> RequestFormValue.File(null)
    // One empty block, as the site starts every multiple_field.
    RequestFormFieldKind.BLOCKS -> RequestFormValue.Blocks(listOf(emptyBlock(0, subFields)))
    RequestFormFieldKind.UNSUPPORTED -> RequestFormValue.Untouched
}

/** A block of empty values, one per sub-field of [subFields]. */
internal fun emptyBlock(id: Long, subFields: List<RequestFormSubField>) = RequestFormBlock(id, subFields.map { emptyValue(it.kind) })

/** The empty value of a sub-field of [kind]. */
internal fun emptyValue(kind: RequestFormFieldKind): RequestFormValue = when (kind) {
    RequestFormFieldKind.DATE -> RequestFormValue.Date(null)
    RequestFormFieldKind.DATE_TIME -> RequestFormValue.DateTime(null)
    RequestFormFieldKind.CHOICE -> RequestFormValue.Choice(emptyList())
    RequestFormFieldKind.FILE -> RequestFormValue.File(null)
    else -> RequestFormValue.Text("")
}

internal fun RequestOption.toOption() = RequestFormOption(id, text.trim())

/**
 * [value] of this field as My ITMO takes it, through MyItmoApi's builders: a number with a decimal comma gets a point,
 * text is trimmed, a file is its uploaded name, blocks are the library's JSON of their sub-values; a field the app
 * does not fill (or a value of another kind) goes as My ITMO prefilled it.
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
    value is RequestFormValue.File && kind == RequestFieldKind.FILE -> ApiValue.file(this, value.file?.serverName.orEmpty())
    value is RequestFormValue.Blocks && kind == RequestFieldKind.MULTIPLE_FIELD && value.blocks.isNotEmpty() -> {
        val width = multipleFieldData.size
        val max = multipleFieldMaxBlock?.coerceAtLeast(1) ?: Int.MAX_VALUE
        ApiValue.blocks(
            this,
            value.blocks.take(max).map { block ->
                List(width) { index -> encodeSub(multipleFieldData[index], block.values.getOrNull(index)) }
            },
        )
    }
    else -> ApiValue.initial(this)
}

/** A sub-value of a block as the site sends it: text as typed (trimmed), a date `DD.MM.YYYY`, an option id, a file's name. */
internal fun encodeSub(sub: RequestSubField, value: RequestFormValue?): String = when (value) {
    is RequestFormValue.Text ->
        value.text.trim().let { if (sub.kind == RequestSubFieldKind.NUMBER) it.replace(',', '.') else it }
    is RequestFormValue.Date -> value.date?.let(ApiValue::dateText).orEmpty()
    is RequestFormValue.Choice -> value.options.firstOrNull()?.id.orEmpty()
    is RequestFormValue.File -> value.file?.serverName.orEmpty()
    else -> ""
}

private val WIRE_DATE = LocalDate.Format { day(); char('.'); monthNumber(); char('.'); year() }
private val WIRE_DATE_TIME = LocalDateTime.Format {
    day(); char('.'); monthNumber(); char('.'); year(); char(' '); hour(); char(':'); minute()
}
