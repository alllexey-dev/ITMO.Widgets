package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmoapi.myitmo.requests.RequestCatalogTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestCategory
import dev.alllexey.itmoapi.myitmo.requests.RequestField
import dev.alllexey.itmoapi.myitmo.requests.RequestFormValue
import dev.alllexey.itmoapi.myitmo.requests.RequestOption
import dev.alllexey.itmoapi.myitmo.requests.RequestResponsibleUnit
import dev.alllexey.itmoapi.myitmo.requests.RequestSubField
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplateFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility

/**
 * The demo session's catalog and forms, in MyItmoApi's own shapes so they go through the app's mapping: fictional
 * names, options and a made-up student. Five certificates (one closed for now) and three forms of other categories:
 * a re-credit with repeatable blocks, a required file and a sample attached to the template; a medical certificate
 * with a required file; a consultation with a searchable dictionary of people and a multiple choice. The purpose
 * `По месту требования` shows the organization field, as My ITMO's `form_update` would; the pickup office depends on
 * the pickup way. Every template listed opens; there are no v2 forms (they open my.itmo.ru, which the demo refuses).
 */
internal object DemoRequestForms {
    private const val DOCUMENTS = 9_100L
    private const val RECREDIT = 9_101L
    private const val HEALTH = 9_102L
    private const val ACTIVITIES = 9_103L

    /** Demo templates of other categories than the certificates. */
    const val RECREDIT_ID = 9_003L
    const val MEDICAL_ID = 9_004L
    const val CONSULTATION_ID = 9_005L

    val catalog: List<RequestCategory> = listOf(
        RequestCategory(
            DOCUMENTS, "Заказ документов", requests = listOf(
                RequestCatalogTemplate(2706, "Справка с места учебы", DOCUMENTS),
                RequestCatalogTemplate(2846, "Справка об обучении", DOCUMENTS),
                RequestCatalogTemplate(3146, "Выписка из зачетной книжки", DOCUMENTS),
                RequestCatalogTemplate(3706, "Справка о размере стипендии", DOCUMENTS),
                RequestCatalogTemplate(2966, "Справка-вызов", DOCUMENTS),
            ),
        ),
        RequestCategory(
            RECREDIT, "Перезачёт и переаттестация",
            requests = listOf(RequestCatalogTemplate(RECREDIT_ID, "Заявление на перезачёт", RECREDIT)),
        ),
        RequestCategory(HEALTH, "Здоровье", requests = listOf(RequestCatalogTemplate(MEDICAL_ID, "Медицинская справка", HEALTH))),
        RequestCategory(
            ACTIVITIES, "Внеучебная деятельность",
            requests = listOf(RequestCatalogTemplate(CONSULTATION_ID, "Запись на консультацию", ACTIVITIES)),
        ),
    )

    private const val LANGUAGE = 101L
    private const val COPIES = 102L
    private const val PURPOSE = 103L
    private const val ORGANIZATION = 104L
    private const val EMAIL = 105L
    private const val COMMENT = 106L
    private const val PERIOD = 107L
    private const val WAY = 108L
    private const val OFFICE = 109L
    private const val SESSION_START = 110L
    private const val SESSION_END = 111L
    private const val PICKUP = 112L

    private const val BASIS = 113L
    private const val DISCIPLINES = 114L
    private const val TRANSCRIPT = 115L
    private const val SCAN = 116L
    private const val ISSUED = 117L
    private const val CONSULTANT = 118L
    private const val TOPICS = 119L

    private const val LANGUAGES = 801L
    private const val PURPOSES = 802L
    private const val WAYS = 803L
    private const val OFFICES = 804L
    private const val BASES = 805L
    private const val GRADES = 806L
    private const val PEOPLE = 807L
    private const val TOPIC_LIST = 808L

    /** The sample attached to the re-credit template. */
    private const val SAMPLE = "demo-sample"

    /** The purpose that shows [ORGANIZATION]. */
    private const val ON_DEMAND = "4"

    private val office = listOf(RequestResponsibleUnit("Студенческий офис"))

    private val language = RequestField(
        LANGUAGE, "Язык справки", "dictionary", required = true, dictionaryId = LANGUAGES,
        initDictionary = RequestOption("1", "Русский"),
    )
    private val copies = RequestField(COPIES, "Количество экземпляров", "number", required = true, defaultValue = "1")
    private val purpose = RequestField(
        PURPOSE, "Куда предоставляется", "dictionary", required = true, dictionaryId = PURPOSES, multipleChoice = true,
        fieldNote = "Можно выбрать несколько",
    )
    private val organization = RequestField(
        ORGANIZATION, "Название организации", "text", required = true, shownInitially = false,
    )
    private val email = RequestField(
        EMAIL, "Электронная почта", "text", disabled = true, defaultValue = "student@example.com",
    )
    private val comment = RequestField(COMMENT, "Комментарий", "text")

    fun template(id: Long): RequestTemplate? = when (id) {
        2706L -> certificate("Справка с места учебы", listOf(language, copies, purpose, organization, email, comment))
        2846L -> certificate(
            "Справка об обучении",
            listOf(language, copies, RequestField(PERIOD, "Обучение с", "date", required = true, defaultValue = "01.09.2024"), purpose, organization, email),
        )
        3146L -> certificate(
            "Выписка из зачетной книжки",
            listOf(
                copies,
                RequestField(WAY, "Способ получения", "dictionary", required = true, dictionaryId = WAYS, initDictionary = RequestOption("1", "Лично")),
                RequestField(OFFICE, "Где забрать", "dictionary", required = true, dictionaryId = OFFICES, dependentFieldId = WAY),
                RequestField(PICKUP, "Когда удобно забрать", "date_time"),
                email,
            ),
        )
        3706L -> RequestTemplate(
            templateName = "Справка о размере стипендии",
            responsibleUnits = office,
            userCanApplyNow = false,
            userCannotApplyNowReason = "Справку о размере стипендии можно заказать раз в месяц: следующую можно заказать с 1 января.",
        )
        2966L -> certificate(
            "Справка-вызов",
            listOf(
                RequestField(SESSION_START, "Начало сессии", "date", required = true),
                RequestField(SESSION_END, "Конец сессии", "date", required = true),
                RequestField(ORGANIZATION, "Место работы", "text", required = true),
                email,
            ),
        )
        RECREDIT_ID -> RequestTemplate(
            templateName = "Заявление на перезачёт",
            templateDescription = "<p>Перезачёт дисциплин, изученных в другом университете. Образец заявления приложен к заявке.</p>",
            templateFiles = listOf(RequestTemplateFile(SAMPLE, "Образец заявления.pdf")),
            responsibleUnits = listOf(RequestResponsibleUnit("Учебный офис")),
            userCanApplyNow = true,
            fieldsData = listOf(
                RequestField(
                    BASIS, "Основания", "dictionary", required = true, dictionaryId = BASES, multipleChoice = true,
                    fieldNote = "Выберите все подходящие",
                ),
                RequestField(
                    DISCIPLINES, "Дисциплина", "multiple_field", required = true, multipleFieldMaxBlock = 5,
                    multipleFieldData = listOf(
                        RequestSubField("Название дисциплины", "text", required = true, size = "M"),
                        RequestSubField("Зачётные единицы", "number", required = true, size = "S"),
                        RequestSubField("Дата сдачи", "date"),
                        RequestSubField("Оценка", "dictionary", required = true, dictionary = GRADES),
                    ),
                ),
                RequestField(
                    TRANSCRIPT, "Справка об обучении", "file", required = true,
                    fieldNote = "Один файл pdf, jpeg или png",
                ),
                email,
            ),
        )
        MEDICAL_ID -> RequestTemplate(
            templateName = "Медицинская справка",
            responsibleUnits = listOf(RequestResponsibleUnit("Медицинский центр")),
            userCanApplyNow = true,
            fieldsData = listOf(
                RequestField(SCAN, "Скан справки", "file", required = true, fieldNote = "pdf до 10 МБ"),
                RequestField(ISSUED, "Дата выдачи", "date", required = true),
            ),
        )
        CONSULTATION_ID -> RequestTemplate(
            templateName = "Запись на консультацию",
            responsibleUnits = listOf(RequestResponsibleUnit("Центр карьеры")),
            userCanApplyNow = true,
            fieldsData = listOf(
                RequestField(
                    CONSULTANT, "Консультант", "dictionary", required = true, dictionaryId = PEOPLE,
                    fieldNote = "Начните вводить фамилию",
                ),
                RequestField(TOPICS, "Темы", "dictionary", dictionaryId = TOPIC_LIST, multipleChoice = true),
                comment,
            ),
        )
        else -> null
    }

    /** The demo "upload": a made-up stored name; nothing leaves the device. */
    fun uploadedName(size: Int): String = "demo-upload-$size"

    /** The sample attached to the re-credit template; null for any other file id. */
    fun attachment(fileId: String): ByteArray? = if (fileId == SAMPLE) {
        DemoPdf.document("Sample application", listOf("ITMO.Widgets demo session.", "A fictional sample: fill it in by hand."))
    } else {
        null
    }

    /** Fictional consultants: more than one answer of a searchable dictionary holds. */
    private val people: List<RequestOption> = listOf(
        "Алексеева", "Белов", "Васильева", "Григорьев", "Давыдова", "Егоров", "Жукова", "Зайцев", "Иванова", "Котов",
        "Лебедева", "Морозов", "Никитина", "Орлов", "Павлова", "Романов", "Соколова", "Тихонов", "Ульянова", "Фёдоров",
        "Харитонова", "Цветков", "Чернова", "Шестаков", "Щукина", "Юдин", "Яковлева",
    ).mapIndexed { index, surname -> RequestOption("${7_000 + index}", "$surname А. В., консультант") }

    /** The first answer of a searchable dictionary: a page of [PAGE] options, as My ITMO's people dictionaries. */
    private const val PAGE = 20

    /**
     * The options of the demo dictionary [dictionary]; [dependsOn] is the pickup way for the offices; [query] searches
     * the people by the start of a word, as a server-side dictionary would.
     */
    fun options(dictionary: Long, dependsOn: String?, query: String? = null): List<RequestOption> = when (dictionary) {
        PEOPLE -> if (query == null) {
            people.take(PAGE)
        } else {
            people.filter { option -> option.text.lowercase().split(' ').any { it.startsWith(query.lowercase()) } }
        }
        LANGUAGES -> listOf(RequestOption("1", "Русский"), RequestOption("2", "Английский"))
        PURPOSES -> listOf(
            RequestOption("1", "В банк"),
            RequestOption("2", "По месту работы"),
            RequestOption("3", "В визовый центр"),
            RequestOption(ON_DEMAND, "По месту требования"),
        )
        WAYS -> listOf(RequestOption("1", "Лично"), RequestOption("2", "Почтой"))
        BASES -> listOf(
            RequestOption("1", "Обучение в другом университете"),
            RequestOption("2", "Академическая мобильность"),
            RequestOption("3", "Онлайн-курс"),
        )
        GRADES -> listOf(
            RequestOption("5", "Отлично"),
            RequestOption("4", "Хорошо"),
            RequestOption("3", "Удовлетворительно"),
            RequestOption("0", "Зачтено"),
        )
        TOPIC_LIST -> listOf(
            RequestOption("1", "Резюме"),
            RequestOption("2", "Собеседование"),
            RequestOption("3", "Стажировка"),
            RequestOption("4", "Выбор направления"),
        )
        OFFICES -> when (dependsOn) {
            "1" -> listOf(RequestOption("11", "Кронверкский пр., 49"), RequestOption("12", "ул. Ломоносова, 9"))
            "2" -> listOf(RequestOption("21", "Почта России"))
            else -> emptyList()
        }
        else -> emptyList()
    }

    /** `form_update` of the demo: the organization while `По месту требования` is chosen. */
    fun visibility(templateId: Long, current: List<RequestFormValue>): RequestFormVisibility {
        if (templateId != 2706L && templateId != 2846L) return RequestFormVisibility(emptySet(), emptySet())
        val purposes = current.firstOrNull { it.fieldId == PURPOSE }?.value.orEmpty().split(',')
        return if (ON_DEMAND in purposes) {
            RequestFormVisibility(show = setOf(ORGANIZATION), hide = emptySet())
        } else {
            RequestFormVisibility(show = emptySet(), hide = setOf(ORGANIZATION))
        }
    }

    private fun certificate(name: String, fields: List<RequestField>) = RequestTemplate(
        templateName = name,
        templateDescription = "<p>Справка будет готова в течение трёх рабочих дней.</p>",
        responsibleUnits = office,
        userCanApplyNow = true,
        fieldsData = fields,
    )
}
