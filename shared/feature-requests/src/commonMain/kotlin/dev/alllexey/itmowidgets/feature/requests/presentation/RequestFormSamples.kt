package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormPresenter.OptionsState
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate

/**
 * Synthetic catalogs and forms for the Android previews and the iOS snapshot tests, built by the same presenter as the
 * app. Names, options and the student's e-mail are made up.
 */
object RequestFormSamples {

    private const val DOCUMENTS = "Заказ документов"

    /** A small catalog (the demo's size): every category unfolded. */
    val catalog: RequestCatalogUiState = catalogState(
        RequestCatalogPresenter.categories(
            listOf(
                RequestCatalogEntry(2706, "Справка с места учебы", DOCUMENTS),
                RequestCatalogEntry(2846, "Справка об обучении", DOCUMENTS),
                RequestCatalogEntry(9001, "Копия приказа о зачислении", DOCUMENTS),
                RequestCatalogEntry(3146, "Выписка из зачетной книжки с оценками за весь период обучения", DOCUMENTS),
                RequestCatalogEntry(3706, "Справка о размере стипендии", DOCUMENTS),
                RequestCatalogEntry(2966, "Справка-вызов", DOCUMENTS),
                RequestCatalogEntry(9002, "Материальная помощь", "Материальная поддержка"),
            ),
        ),
    )

    /** A catalog as long as My ITMO's live one, as it opens: every category folded, `Заказ документов` first. */
    val catalogLong: RequestCatalogUiState = catalogState(RequestCatalogFixture.categories)

    /** The long catalog with `Здоровье`, a category in the middle, unfolded. */
    val catalogLongExpanded: RequestCatalogUiState = catalogState(
        RequestCatalogFixture.categories,
        expanded = RequestCatalogPresenter.initiallyExpanded(RequestCatalogFixture.categories) + "Здоровье",
    )

    /** The long catalog searched for `справк`: certificates of several categories. */
    val catalogSearch: RequestCatalogUiState = catalogState(RequestCatalogFixture.categories, query = "справк")

    /** The long catalog searched for a word none of its templates has. */
    val catalogNothingFound: RequestCatalogUiState = catalogState(RequestCatalogFixture.categories, query = "ипотека")

    val catalogEmpty: RequestCatalogUiState = catalogState(emptyList())

    val catalogFailed: RequestCatalogUiState = RequestCatalogUiState(RequestCatalogContent.Failed(AppError.Network.toUiText()))

    private fun catalogState(
        categories: List<RequestCatalogCategory>,
        query: String = "",
        expanded: Set<String> = RequestCatalogPresenter.initiallyExpanded(categories),
    ) = RequestCatalogUiState(RequestCatalogPresenter.content(categories, query, expanded), query)

    private val russian = RequestFormOption("1", "Русский")
    private val english = RequestFormOption("2", "Английский")
    private val bank = RequestFormOption("1", "В банк")
    private val work = RequestFormOption("2", "По месту работы")
    private val visa = RequestFormOption("3", "В визовый центр")
    private val onDemand = RequestFormOption("4", "По месту требования")

    private fun field(
        id: Long,
        name: String,
        kind: RequestFormFieldKind,
        required: Boolean = false,
        readOnly: Boolean = false,
        multiple: Boolean = false,
        note: String = "",
    ) = RequestFormField(id, name, kind, required, readOnly, true, null, multiple, RequestFormValue.Untouched, note)

    private val language = field(1, "Язык справки", RequestFormFieldKind.CHOICE, required = true)
    private val copies = field(2, "Количество экземпляров", RequestFormFieldKind.NUMBER, required = true)
    private val purpose = field(3, "Куда предоставляется", RequestFormFieldKind.CHOICE, required = true, multiple = true, note = "Можно выбрать несколько")
    private val organization = field(4, "Название организации", RequestFormFieldKind.TEXT, required = true)
    private val since = field(5, "Обучение с", RequestFormFieldKind.DATE, required = true)
    private val pickup = field(6, "Когда удобно забрать", RequestFormFieldKind.DATE_TIME)
    private val email = field(7, "Электронная почта", RequestFormFieldKind.TEXT, readOnly = true)
    private val comment = field(8, "Комментарий", RequestFormFieldKind.TEXT)

    private val fields = listOf(language, copies, purpose, organization, since, pickup, email, comment)

    private val values: Map<Long, RequestFormValue> = mapOf(
        1L to RequestFormValue.Choice(listOf(russian)),
        2L to RequestFormValue.Text("2"),
        3L to RequestFormValue.Choice(listOf(bank, onDemand)),
        4L to RequestFormValue.Text(""),
        5L to RequestFormValue.Date(LocalDate(2024, 9, 1)),
        6L to RequestFormValue.DateTime(null),
        7L to RequestFormValue.Text("student@example.com"),
        8L to RequestFormValue.Text(""),
    )

    private val form = RequestForm(
        templateId = 2846,
        name = "Справка об обучении",
        description = "<p>Справка будет готова в течение трёх рабочих дней.&nbsp;Оригинал выдаёт студенческий офис.</p>",
        units = listOf("Студенческий офис"),
        availability = RequestFormAvailability.Open,
        fields = fields,
    )

    private val header = RequestFormPresenter.header(form)
    private val today = RequestFormMoment(2026, 12, 15)

    private fun rows(errors: Map<Long, UiText> = emptyMap(), failedOptions: Set<Long> = emptySet()) = fields.mapNotNull {
        val options = when {
            it.id in failedOptions -> OptionsState.Failed("")
            it.id == 1L -> OptionsState.Ready("", listOf(russian, english))
            it.id == 3L -> OptionsState.Ready("", listOf(bank, work, visa, onDemand))
            else -> null
        }
        RequestFormPresenter.field(it, values[it.id], options, errors[it.id])
    }

    /** Every kind of field: a single and a multiple choice, a number, text, a date, an empty date-time, a prefilled e-mail. */
    val editing: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Editing(header, rows(), banner = null, busy = false, today = today),
    )

    /** `Далее` with an empty required field, My ITMO's refusal without a field, options that failed and an update running. */
    val editingProblems: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Editing(
            header,
            rows(errors = mapOf(4L to UiText.Res(RequestsStrings.requests_form_required)), failedOptions = setOf(1L)),
            banner = RequestFormBanner(UiText.Dynamic("Справку можно заказать не чаще одного раза в неделю")),
            busy = true,
            today = today,
        ),
    )

    private val confirmRows = fields.filter { it.id != 4L }.map { RequestFormPresenter.confirmRow(it, values[it.id]) }

    val confirming: RequestFormUiState =
        RequestFormUiState(RequestFormContent.Confirming(header, confirmRows, sending = false, banner = null))

    val sending: RequestFormUiState =
        RequestFormUiState(RequestFormContent.Confirming(header, confirmRows, sending = true, banner = null))

    /** My ITMO refused with its own text, nothing filed. */
    val refused: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Confirming(
            header, confirmRows, sending = false,
            banner = UiText.Dynamic("Заявка на этот вид справки уже подана и находится в обработке"),
        ),
    )

    val filed: RequestFormUiState =
        RequestFormUiState(RequestFormContent.Done(form.name, RequestFormResult.Filed(afterLostAnswer = false)))

    val filedAfterLostAnswer: RequestFormUiState =
        RequestFormUiState(RequestFormContent.Done(form.name, RequestFormResult.Filed(afterLostAnswer = true)))

    val notInList: RequestFormUiState = RequestFormUiState(RequestFormContent.Done(form.name, RequestFormResult.NotInList))

    val unknown: RequestFormUiState =
        RequestFormUiState(RequestFormContent.Done(form.name, RequestFormPresenter.unknown(AppError.Network), checking = false))

    val closed: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Closed(
            "Справка о размере стипендии",
            RequestFormPresenter.closedReason("Справку о размере стипендии можно заказать раз в месяц."),
        ),
    )

    val onWebsite: RequestFormUiState =
        RequestFormUiState(RequestFormContent.OnWebsite("Справка-вызов", RequestFormPresenter.website(2966)))

    val loading: RequestFormUiState = RequestFormUiState()
}
