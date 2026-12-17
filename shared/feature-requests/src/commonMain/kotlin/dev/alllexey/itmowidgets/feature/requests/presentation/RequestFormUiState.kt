package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText

/**
 * `Новая заявка` (docs/features/requests.md#new-request): My ITMO's templates grouped by its categories, the native
 * ones opening the form, the others my.itmo.ru. [query] is the search field's text, kept while the screen lives (a
 * rotation, a fold, a form opened and closed) and never stored.
 */
data class RequestCatalogUiState(
    val content: RequestCatalogContent = RequestCatalogContent.Loading,
    val query: String = "",
)

sealed interface RequestCatalogContent {
    data object Loading : RequestCatalogContent

    /** The catalog did not load: [text] says why, the screen offers `Повторить`. */
    data class Failed(val text: UiText) : RequestCatalogContent

    /** My ITMO's catalog lists no template now (in the demo: none of the native ones). */
    data object Empty : RequestCatalogContent

    /**
     * The catalog: [groups] are its categories, `Заказ документов` first, each folded or unfolded; [results] are the
     * templates the query finds, in the groups' order, or null while the query has no word (the screen shows the
     * groups then). An empty [results] is `Ничего не найдено`.
     */
    data class Shown(val groups: List<RequestCatalogGroup>, val results: List<RequestCatalogRow>?) : RequestCatalogContent
}

/**
 * A category of My ITMO's catalog: [key] names it for a toggle, [title] its name, [rows] its templates in My ITMO's
 * order, [count] (`17 заявок`) what a screen reader says after the title. Its rows show only while [expanded].
 */
data class RequestCatalogGroup(
    val key: String,
    val title: String,
    val rows: List<RequestCatalogRow>,
    val expanded: Boolean,
    val count: UiText,
)

/**
 * A template: [key] names it among the rows (`v1:2706`, `v2:p100`), [name] as My ITMO writes it, [category] its
 * group's name (the supporting text of a search result), [route] what a tap opens: the native form, or for a v2 form,
 * which the app does not file itself ([website]), its page on my.itmo.ru in the app's browser.
 */
data class RequestCatalogRow(
    val key: String,
    val name: String,
    val category: String,
    val route: AppRoute,
    val website: Boolean = false,
)

/** The native form of one template (docs/features/requests.md#form), one step at a time. */
data class RequestFormUiState(val content: RequestFormContent = RequestFormContent.Loading)

sealed interface RequestFormContent {
    /** The live template is on its way. */
    data object Loading : RequestFormContent

    /** The template did not load: [text] says why, the screen offers `Повторить`. */
    data class Failed(val text: UiText) : RequestFormContent

    /** My ITMO does not take the request now: [reason] is its own text, or the app's when it gave none. */
    data class Closed(val name: String, val reason: UiText) : RequestFormContent

    /** The form has fields the app does not fill: [route] opens my.itmo.ru in the app's browser. */
    data class OnWebsite(val name: String, val route: AppRoute) : RequestFormContent

    /**
     * The fields to fill. [banner] is My ITMO's refusal that names no field, or a failed visibility update with
     * `Повторить` ([RequestFormBanner.retry]); [busy] while My ITMO recomputes the visible fields or a file uploads,
     * which `Далее` waits for; [today] is where an empty date picker starts. [attachments] are the files My ITMO
     * attaches to the template (samples, instructions); [search] the open search of a searchable dictionary.
     */
    data class Editing(
        val header: RequestFormHeader,
        val fields: List<RequestFormFieldRow>,
        val banner: RequestFormBanner?,
        val busy: Boolean,
        val today: RequestFormMoment,
        val attachments: List<RequestFileRow> = emptyList(),
        val search: RequestFormSearch? = null,
    ) : RequestFormContent

    /**
     * The request as it will be sent: the template's name, prominent so that nobody files one form for another (an
     * expulsion for a certificate), and the visible fields' values; [banner] a refusal or an error.
     */
    data class Confirming(
        val header: RequestFormHeader,
        val rows: List<RequestConfirmRow>,
        val sending: Boolean,
        val banner: UiText?,
    ) : RequestFormContent

    /** After the submit: what is known about the request; [checking] while the list is read again. */
    data class Done(val name: String, val result: RequestFormResult, val checking: Boolean = false) : RequestFormContent
}

/** The template's [name], My ITMO's [description] as plain text and `Обрабатывает: ...`. */
data class RequestFormHeader(val name: String, val description: String?, val units: UiText?)

data class RequestFormBanner(val text: UiText, val retry: Boolean = false)

enum class RequestFormInput { TEXT, NUMBER, DATE, DATE_TIME, CHOICE, FILE, BLOCKS }

/**
 * Which value a control sets: the field [fieldId], or in a `multiple_field` the sub-field [sub] (0-based) of its block
 * [blockId]. [TOP] marks a field's own value.
 */
data class RequestFieldKey(val fieldId: Long, val blockId: Long = TOP, val sub: Int = TOP.toInt()) {
    val inBlock: Boolean get() = blockId != TOP

    companion object {
        const val TOP: Long = -1L

        /** The key of the field [fieldId] itself (Swift has no default arguments). */
        fun field(fieldId: Long): RequestFieldKey = RequestFieldKey(fieldId)
    }
}

/** A date, or a date with a time, in plain numbers both platforms' pickers take. */
data class RequestFormMoment(val year: Int, val month: Int, val day: Int, val hour: Int = 0, val minute: Int = 0)

/**
 * A visible field, or a sub-field of a block: [key] what its control sets, [label], [input] the control, [text] the
 * typed value of a text or number field, [shown] the chosen date, time or options as text (null when empty),
 * [moment] the chosen date for the picker, [options] the dictionary's options for a choice ([searchable] when My ITMO
 * searches the dictionary as one types: a long list or a first page of one). [file] the state of a file field,
 * [blocks] the blocks of a `multiple_field`. [note] My ITMO's hint, [error] the app's check or My ITMO's refusal. The
 * values are personal: [toString] shows none.
 */
data class RequestFormFieldRow(
    val id: Long,
    val key: RequestFieldKey,
    val label: String,
    val input: RequestFormInput,
    val required: Boolean,
    val readOnly: Boolean,
    val text: String = "",
    val shown: String? = null,
    val moment: RequestFormMoment? = null,
    val multiple: Boolean = false,
    val options: RequestFormOptions? = null,
    val note: String? = null,
    val error: UiText? = null,
    val searchable: Boolean = false,
    val file: RequestFormFileState? = null,
    val blocks: RequestFormBlocks? = null,
) {
    /** A choice the student can open: not read-only, and a list to pick from or a search. */
    val pickable: Boolean
        get() = !readOnly && when (val options = options) {
            null -> input != RequestFormInput.TEXT && input != RequestFormInput.NUMBER
            RequestFormOptions.Loading -> false
            RequestFormOptions.Failed -> true
            is RequestFormOptions.Ready -> searchable || options.options.isNotEmpty()
        }

    override fun toString(): String = "RequestFormFieldRow($id, $input)"
}

/**
 * A file field: [Empty] with the pick action; [Uploading] while My ITMO stores it (a busy state, `Далее` waits);
 * [Uploaded] with its name and size, to replace or remove; [Failed] with the reason, and `Повторить` when [retry]
 * (an upload failed; a file over the app's limit has none, another one is picked instead). Names are personal.
 */
sealed interface RequestFormFileState {
    data object Empty : RequestFormFileState

    data class Uploading(val name: String, val size: UiText?) : RequestFormFileState {
        override fun toString(): String = "Uploading"
    }

    data class Uploaded(val name: String, val size: UiText) : RequestFormFileState {
        override fun toString(): String = "Uploaded"
    }

    data class Failed(val name: String, val size: UiText?, val reason: UiText, val retry: Boolean) : RequestFormFileState {
        override fun toString(): String = "Failed($retry)"
    }
}

/**
 * The blocks of a `multiple_field`, numbered; [add] the label of the add action (`Добавить «Дисциплина»`), null at
 * My ITMO's most blocks.
 */
data class RequestFormBlocks(val blocks: List<RequestFormBlockRow>, val add: UiText?)

/**
 * One block: [title] `Дисциплина 2`, its sub-fields' rows, [error] My ITMO's error of the whole block, [remove] the
 * label of its remove action (`Удалить «Дисциплина 2»`), null while it is the only block.
 */
data class RequestFormBlockRow(
    val id: Long,
    val title: String,
    val fields: List<RequestFormFieldRow>,
    val error: UiText? = null,
    val remove: UiText? = null,
) {
    override fun toString(): String = "RequestFormBlockRow($id)"
}

/**
 * The open search of a searchable dictionary [key]: [query] as typed, [results] My ITMO's answer for it (the first
 * answer while the query is blank), [selected] the ids chosen now, also those no result lists.
 */
data class RequestFormSearch(
    val key: RequestFieldKey,
    val query: String,
    val results: RequestFormOptions,
    val selected: List<String> = emptyList(),
) {
    override fun toString(): String = "RequestFormSearch($key)"
}

sealed interface RequestFormOptions {
    data object Loading : RequestFormOptions

    /** The options did not load; a tap on the field asks again. */
    data object Failed : RequestFormOptions

    data class Ready(val options: List<RequestFormOptionRow>) : RequestFormOptions
}

data class RequestFormOptionRow(val id: String, val text: String, val selected: Boolean) {
    override fun toString(): String = "RequestFormOptionRow($selected)"
}

/** A line of the confirmation: [label] over [value] (several lines for a block); [quiet] for `Не заполнено`. */
data class RequestConfirmRow(val label: String, val value: UiText, val quiet: Boolean = false) {
    override fun toString(): String = "RequestConfirmRow"
}

sealed interface RequestFormResult {
    /** Filed; [afterLostAnswer] when My ITMO did not answer but the request appeared in the list. */
    data class Filed(val afterLostAnswer: Boolean) : RequestFormResult

    /** My ITMO did not answer and the list read after it has no new request of the template. */
    data object NotInList : RequestFormResult

    /** My ITMO did not answer and the list did not load either: [error] says why. Nobody can tell. */
    data class Unknown(val error: UiText) : RequestFormResult
}

/** What the form asks of its platform. */
sealed interface RequestFormEvent {
    /**
     * Show the downloaded attachment [key] at [uri] in the system viewer; without one the platform calls
     * [RequestFormViewModel.onOpenFailed].
     */
    data class OpenFile(val key: String, val uri: String, val mimeType: String) : RequestFormEvent
}
