package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.DateTexts
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.htmlText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.NativeRequestTemplates
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format

/** Builds every text of the catalog and the form, so Compose and SwiftUI only lay them out. */
internal object RequestFormPresenter {

    /**
     * Every template of [entries] in My ITMO's order, under its categories: a native one ([NativeRequestTemplates])
     * opens the form, any other (a template outside the whitelist: a file to attach, repeated fields, a v2 form)
     * its page on my.itmo.ru ([website]). The demo's repository lists only the native ones.
     */
    fun catalog(entries: List<RequestCatalogEntry>): RequestCatalogContent {
        val sections = entries
            .distinctBy { it.id }
            .groupBy { it.category }
            .map { (category, rows) -> RequestCatalogSection(category, rows.map(::catalogRow)) }
        return if (sections.isEmpty()) RequestCatalogContent.Empty else RequestCatalogContent.Shown(sections)
    }

    private fun catalogRow(entry: RequestCatalogEntry): RequestCatalogRow =
        if (NativeRequestTemplates.isNative(entry.id)) {
            RequestCatalogRow(entry.id, entry.name, AppRoutes.RequestForm(entry.id))
        } else {
            RequestCatalogRow(entry.id, entry.name, website(entry.id), website = true)
        }

    /**
     * The form of [templateId] on my.itmo.ru, `/requests/new/<id>` (the address the site's own catalog links to);
     * the service's home page when the template is not known. My ITMO addresses a v2 form by its alias, which its
     * catalog answer does not carry, so a v2 template opens by its id too.
     */
    fun website(templateId: Long?): AppRoutes.ItmoWeb =
        templateId?.let { AppRoutes.ItmoWeb.myItmo("/requests/new/$it") } ?: AppRoutes.ItmoWeb()

    fun header(form: RequestForm) = RequestFormHeader(
        name = form.name,
        description = plainText(form.description).takeIf { it.isNotEmpty() },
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
        RequestFormFieldKind.UNSUPPORTED -> null
    }

    /** A visible field with its [value], its dictionary's [options] (null while none were asked) and its [error]. */
    fun field(
        field: RequestFormField,
        value: RequestFormValue?,
        options: OptionsState?,
        error: UiText?,
    ): RequestFormFieldRow? {
        val input = input(field.kind) ?: return null
        val chosen = (value as? RequestFormValue.Choice)?.options.orEmpty()
        return RequestFormFieldRow(
            id = field.id,
            label = plainText(field.name).ifEmpty { "-" },
            input = input,
            required = field.required,
            readOnly = field.readOnly,
            text = (value as? RequestFormValue.Text)?.text.orEmpty(),
            shown = value?.let(::shown),
            moment = moment(value),
            multiple = field.multiple,
            options = if (input == RequestFormInput.CHOICE) choiceOptions(options, chosen) else null,
            note = plainText(field.note).takeIf { it.isNotEmpty() },
            error = error,
        )
    }

    private fun choiceOptions(state: OptionsState?, chosen: List<RequestFormOption>): RequestFormOptions = when (state) {
        null, is OptionsState.Loading -> RequestFormOptions.Loading
        is OptionsState.Failed -> RequestFormOptions.Failed
        is OptionsState.Ready -> {
            val ids = chosen.map { it.id }.toSet()
            RequestFormOptions.Ready(state.options.map { RequestFormOptionRow(it.id, it.text, it.id in ids) })
        }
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

    /** The value as text: trimmed text, `1 сентября 2025`, `18 декабря 2026, 14:30`, options comma-joined. */
    fun shown(value: RequestFormValue): String? = when (value) {
        is RequestFormValue.Text -> value.text.trim().takeIf { it.isNotEmpty() }
        is RequestFormValue.Date -> value.date?.format(DateTexts.DAY_MONTH_YEAR)
        is RequestFormValue.DateTime -> value.dateTime?.let { "${it.date.format(DateTexts.DAY_MONTH_YEAR)}, ${it.time.format(DateTexts.TIME)}" }
        is RequestFormValue.Choice -> value.options.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.text }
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

    fun unknown(error: AppError): RequestFormResult = RequestFormResult.Unknown(error.toUiText())

    /** A dictionary's options for one value of the field it depends on ([dependsOn], "" for none). */
    sealed interface OptionsState {
        val dependsOn: String

        data class Loading(override val dependsOn: String) : OptionsState

        data class Failed(override val dependsOn: String) : OptionsState

        data class Ready(override val dependsOn: String, val options: List<RequestFormOption>) : OptionsState
    }
}
