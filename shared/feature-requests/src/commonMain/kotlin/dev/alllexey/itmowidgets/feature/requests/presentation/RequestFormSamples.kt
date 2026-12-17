package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormBlock
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormOption
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormSubField
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestTemplateAttachment
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormPresenter.OptionsState
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import kotlinx.datetime.LocalDate

/**
 * Synthetic catalogs and forms for the Android previews and the iOS snapshot tests, built by the same presenter as the
 * app. Names, options and the student's e-mail are made up.
 */
object RequestFormSamples {

    private const val DOCUMENTS = "Заказ документов"

    /**
     * A small catalog (the demo's size): every category unfolded, with v2 forms merged in, one into `Заказ документов`
     * and one in a category of its own, which open my.itmo.ru.
     */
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
                RequestCatalogEntry(0, "Электронная справка об обучении", DOCUMENTS, v2Alias = "p100"),
                RequestCatalogEntry(0, "Доступ к облачному хранилищу университета", "Цифровые сервисы", v2Alias = "cloud-access"),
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
        subFields: List<RequestFormSubField> = emptyList(),
        maxBlocks: Int? = null,
    ) = RequestFormField(id, name, kind, required, readOnly, true, null, multiple, RequestFormValue.Untouched, note, subFields, maxBlocks)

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

    // Files, blocks and searchable dictionaries: a re-credit form, made up.

    private val recredit = RequestForm(
        templateId = 9_003,
        name = "Заявление на перезачёт",
        description = "<p>Перезачёт дисциплин, изученных в другом университете. Образец заявления приложен к заявке.</p>",
        units = listOf("Учебный офис"),
        availability = RequestFormAvailability.Open,
        fields = emptyList(),
        attachments = listOf(
            RequestTemplateAttachment("1", "Образец заявления на перезачёт дисциплин.pdf"),
            RequestTemplateAttachment("2", "Инструкция.docx"),
        ),
    )

    private val transcript = field(21, "Справка об обучении", RequestFormFieldKind.FILE, required = true, note = "Один файл pdf, jpeg или png")
    private val passport = field(22, "Скан паспорта", RequestFormFieldKind.FILE, required = true)
    private val photo = field(23, "Фотография", RequestFormFieldKind.FILE, note = "JPEG, JPG, PNG, не больше 1 МБ")
    private val consent = field(24, "Согласие на обработку данных", RequestFormFieldKind.FILE)
    private val extra = field(25, "Дополнительные документы", RequestFormFieldKind.FILE, note = "Несколько файлов объедините в архив")

    private fun uploaded(name: String, size: Long) = RequestFormValue.File(RequestFormFile("stored", name, size))

    /** A file field in each state: empty, uploading, uploaded with a long name, failed with retry, over the limit. */
    val editingFiles: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Editing(
            RequestFormPresenter.header(recredit),
            listOfNotNull(
                RequestFormPresenter.field(transcript, uploaded("Справка об обучении из прежнего университета, 2025.pdf", 1_288_490), null, null),
                RequestFormPresenter.field(
                    passport, RequestFormValue.File(null), null, null,
                    RequestFormPresenter.FileState.Uploading("passport-scan.jpg", 845_000),
                ),
                RequestFormPresenter.field(
                    photo, RequestFormValue.File(null), null, null,
                    RequestFormPresenter.FileState.TooLarge("IMG_2041.HEIC", 31_457_280),
                ),
                RequestFormPresenter.field(
                    consent, RequestFormValue.File(null), null, null,
                    RequestFormPresenter.FileState.Failed("Согласие.pdf", 120_000, AppError.Network.toUiText()),
                ),
                RequestFormPresenter.field(extra, RequestFormValue.File(null), null, null),
            ),
            banner = null,
            busy = true,
            today = today,
            attachments = RequestFormPresenter.attachments(
                recredit.attachments,
                downloading = "attachment-1",
                failed = mapOf("attachment-2" to UiText.Res(RequestsStrings.requests_file_failed)),
            ),
        ),
    )

    private val grades = listOf(
        RequestFormOption("5", "Отлично"),
        RequestFormOption("4", "Хорошо"),
        RequestFormOption("3", "Удовлетворительно"),
        RequestFormOption("0", "Зачтено"),
    )

    private val disciplines = field(
        31, "Дисциплина", RequestFormFieldKind.BLOCKS, required = true, maxBlocks = 5,
        subFields = listOf(
            RequestFormSubField("Название дисциплины", RequestFormFieldKind.TEXT, required = true, note = "", dependsOn = null),
            RequestFormSubField("Зачётные единицы", RequestFormFieldKind.NUMBER, required = true, note = "", dependsOn = null),
            RequestFormSubField("Дата сдачи", RequestFormFieldKind.DATE, required = false, note = "", dependsOn = null),
            RequestFormSubField("Оценка", RequestFormFieldKind.CHOICE, required = true, note = "", dependsOn = null),
            RequestFormSubField("Подтверждающий документ", RequestFormFieldKind.FILE, required = false, note = "pdf", dependsOn = null),
        ),
    )

    private val blockValues = RequestFormValue.Blocks(
        listOf(
            RequestFormBlock(
                1,
                listOf(
                    RequestFormValue.Text("Математический анализ (углублённый курс для инженерных направлений)"),
                    RequestFormValue.Text("6"),
                    RequestFormValue.Date(LocalDate(2025, 6, 20)),
                    RequestFormValue.Choice(listOf(grades[0])),
                    uploaded("Выписка.pdf", 240_000),
                ),
            ),
            RequestFormBlock(
                2,
                listOf(
                    RequestFormValue.Text("Иностранный язык"),
                    RequestFormValue.Text(""),
                    RequestFormValue.Date(null),
                    RequestFormValue.Choice(emptyList()),
                    RequestFormValue.File(null),
                ),
            ),
        ),
    )

    private val basis = field(32, "Основания", RequestFormFieldKind.CHOICE, required = true, multiple = true, note = "Выберите все подходящие")
    private val bases = listOf(
        RequestFormOption("1", "Обучение в другом университете"),
        RequestFormOption("2", "Академическая мобильность"),
        RequestFormOption("3", "Онлайн-курс"),
    )

    private fun blocksRow(errors: Map<RequestFieldKey, UiText>) = RequestFormPresenter.field(
        disciplines, blockValues, null, errors[RequestFieldKey(31)],
        blocks = RequestFormPresenter.blocks(
            disciplines,
            blockValues,
            sub = { block, index, sub ->
                RequestFormPresenter.subField(
                    disciplines, block, index, sub,
                    if (sub.kind == RequestFormFieldKind.CHOICE) OptionsState.Ready("", grades) else null,
                    errors[RequestFieldKey(31, block.id, index)],
                    null,
                )
            },
            blockError = { block -> errors[RequestFieldKey(31, block.id)] },
        ),
    )

    /**
     * Two blocks of a `multiple_field`, the second with My ITMO's error on its credits and on the whole block, a
     * multiple choice above them.
     */
    val editingBlocks: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Editing(
            RequestFormPresenter.header(recredit),
            listOfNotNull(
                RequestFormPresenter.field(basis, RequestFormValue.Choice(bases.take(2)), OptionsState.Ready("", bases), null),
                blocksRow(
                    mapOf(
                        RequestFieldKey(31, 2, 1) to UiText.Dynamic("Укажите количество зачётных единиц"),
                        RequestFieldKey(31, 2) to UiText.Dynamic("Дисциплина не найдена в учебном плане"),
                    ),
                ),
            ),
            banner = null,
            busy = false,
            today = today,
        ),
    )

    private val people = listOf(
        "Алексеева Анна Викторовна", "Белов Борис Андреевич", "Васильева Вера Олеговна", "Григорьев Глеб Ильич",
        "Давыдова Дарья Сергеевна", "Егоров Евгений Павлович", "Жукова Жанна Игоревна", "Зайцев Захар Романович",
    ).mapIndexed { index, name -> RequestFormOption("${7_000 + index}", name) }

    private val consultant = field(41, "Консультант", RequestFormFieldKind.CHOICE, required = true, note = "Начните вводить фамилию")

    /** A searchable dictionary of people, its picker open with My ITMO's results for `ва`, one of them chosen. */
    val searchPicker: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Editing(
            RequestFormPresenter.header(recredit.copy(name = "Запись на консультацию", description = "", attachments = emptyList())),
            listOfNotNull(
                RequestFormPresenter.field(
                    consultant, RequestFormValue.Choice(listOf(people[2])),
                    OptionsState.Ready("", List(RequestFormPresenter.SEARCH_PAGE) { people[it % people.size].copy(id = "$it") }), null,
                ),
            ),
            banner = null,
            busy = false,
            today = today,
            search = RequestFormSearch(
                RequestFieldKey(41),
                "ва",
                RequestFormPresenter.optionRows(listOf(people[2], people[4], people[6]), listOf(people[2])),
                selected = listOf(people[2].id),
            ),
        ),
    )

    /** The search answered nothing for the query. */
    val searchNothing: RequestFormSearch =
        RequestFormSearch(RequestFieldKey(41), "щщ", RequestFormOptions.Ready(emptyList()))

    /** The rows of the multiple choice `Основания` with two chosen, for the picker's capture. */
    val multipleChoice: RequestFormFieldRow =
        RequestFormPresenter.field(basis, RequestFormValue.Choice(bases.take(2)), OptionsState.Ready("", bases), null)!!

    private val leave = RequestForm(
        templateId = 2626,
        name = "Отчисление по собственному желанию",
        description = "<p>После отчисления восстановиться можно только на свободное место.</p>",
        units = listOf("Дирекция образовательных программ"),
        availability = RequestFormAvailability.Open,
        fields = emptyList(),
    )

    /** The confirmation of a status template: its full name stands out above the values. */
    val confirmingStatus: RequestFormUiState = RequestFormUiState(
        RequestFormContent.Confirming(
            RequestFormPresenter.header(leave, description = false),
            listOf(
                RequestConfirmRow("Причина", UiText.Dynamic("Перевод в другой университет")),
                RequestConfirmRow("Дата отчисления", UiText.Dynamic("1 февраля 2027")),
            ),
            sending = false,
            banner = null,
        ),
    )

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
