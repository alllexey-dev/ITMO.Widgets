package dev.alllexey.itmowidgets.feature.requests.data.demo

import dev.alllexey.itmoapi.myitmo.requests.RequestCatalogTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestCategory
import dev.alllexey.itmoapi.myitmo.requests.RequestField
import dev.alllexey.itmoapi.myitmo.requests.RequestFormValue
import dev.alllexey.itmoapi.myitmo.requests.RequestOption
import dev.alllexey.itmoapi.myitmo.requests.RequestResponsibleUnit
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormVisibility

/**
 * The demo session's catalog and forms, in MyItmoApi's own shapes so they go through the app's mapping: fictional
 * names, options and a made-up student. Five native certificates (one closed for now), and two templates of other
 * categories that the catalog does not list natively. The purpose `По месту требования` shows the organization
 * field, as My ITMO's `form_update` would; the pickup office depends on the pickup way.
 */
internal object DemoRequestForms {
    private const val DOCUMENTS = 9_100L
    private const val MONEY = 9_101L

    val catalog: List<RequestCategory> = listOf(
        RequestCategory(
            DOCUMENTS, "Заказ документов", requests = listOf(
                RequestCatalogTemplate(2706, "Справка с места учебы", DOCUMENTS),
                RequestCatalogTemplate(2846, "Справка об обучении", DOCUMENTS),
                RequestCatalogTemplate(9_001, "Копия приказа", DOCUMENTS),
                RequestCatalogTemplate(3146, "Выписка из зачетной книжки", DOCUMENTS),
                RequestCatalogTemplate(3706, "Справка о размере стипендии", DOCUMENTS),
                RequestCatalogTemplate(2966, "Справка-вызов", DOCUMENTS),
            ),
        ),
        RequestCategory(MONEY, "Материальная поддержка", requests = listOf(RequestCatalogTemplate(9_002, "Материальная помощь", MONEY))),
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

    private const val LANGUAGES = 801L
    private const val PURPOSES = 802L
    private const val WAYS = 803L
    private const val OFFICES = 804L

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
        else -> null
    }

    /** The options of the demo dictionary [dictionary]; [dependsOn] is the pickup way for the offices. */
    fun options(dictionary: Long, dependsOn: String?): List<RequestOption> = when (dictionary) {
        LANGUAGES -> listOf(RequestOption("1", "Русский"), RequestOption("2", "Английский"))
        PURPOSES -> listOf(
            RequestOption("1", "В банк"),
            RequestOption("2", "По месту работы"),
            RequestOption("3", "В визовый центр"),
            RequestOption(ON_DEMAND, "По месту требования"),
        )
        WAYS -> listOf(RequestOption("1", "Лично"), RequestOption("2", "Почтой"))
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
