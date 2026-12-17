package dev.alllexey.itmowidgets.feature.requests.data

import dev.alllexey.itmoapi.myitmo.requests.RequestCategory
import dev.alllexey.itmoapi.myitmo.requests.RequestCatalogTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestField
import dev.alllexey.itmoapi.myitmo.requests.RequestSubField
import dev.alllexey.itmoapi.myitmo.requests.RequestTemplate
import dev.alllexey.itmoapi.myitmo.requests.RequestV2Category
import dev.alllexey.itmoapi.myitmo.requests.RequestV2Form
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormAvailability
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormBlock
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFieldKind
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Which templates the app files itself: every one of the kinds My ITMO's v1 templates use, the website only for a
 * visible or required field of an unknown kind; and the v2 forms merged into the catalog.
 */
class RequestFormMappingTest {

    private fun template(vararg fields: RequestField, canApply: Boolean? = true) =
        RequestTemplate(templateName = "Синтетический шаблон", userCanApplyNow = canApply, fieldsData = fields.toList())

    private val known = listOf("text", "number", "date", "date_time", "dictionary", "file").mapIndexed { index, type ->
        RequestField(fieldId = index + 1L, fieldName = type, fieldType = type, dictionaryId = if (type == "dictionary") 9 else null)
    }

    private fun blocks(vararg sub: RequestSubField, shown: Boolean = true, required: Boolean = false) = RequestField(
        fieldId = 50, fieldName = "Блок", fieldType = "multiple_field", shownInitially = shown, required = required,
        multipleFieldData = sub.toList(),
    )

    @Test
    fun everyKnownKindIsFiledInTheApp() {
        val form = template(*known.toTypedArray(), blocks(RequestSubField("Название", "text"), RequestSubField("Скан", "file"))).toForm(1)

        assertEquals(RequestFormAvailability.Open, form.availability)
        assertEquals(
            listOf(
                RequestFormFieldKind.TEXT, RequestFormFieldKind.NUMBER, RequestFormFieldKind.DATE, RequestFormFieldKind.DATE_TIME,
                RequestFormFieldKind.CHOICE, RequestFormFieldKind.FILE, RequestFormFieldKind.BLOCKS,
            ),
            form.fields.map { it.kind },
        )
        // A file starts empty, blocks with one empty block.
        assertEquals(RequestFormValue.File(null), form.fields[5].initial)
        assertEquals(1, (form.fields[6].initial as RequestFormValue.Blocks).blocks.size)
    }

    @Test
    fun anUnknownKindSendsToTheWebsiteOnlyWhenVisibleOrRequired() {
        val hidden = RequestField(fieldId = 60, fieldName = "Подпись", fieldType = "synthetic_signature", shownInitially = false)

        assertEquals(RequestFormAvailability.Open, template(known[0], hidden).toForm(1).availability)
        assertEquals(RequestFormAvailability.OnWebsite, template(known[0], hidden.copy(shownInitially = true)).toForm(1).availability)
        assertEquals(RequestFormAvailability.OnWebsite, template(known[0], hidden.copy(required = true)).toForm(1).availability)
    }

    @Test
    fun aBlockWithAnUnknownSubFieldOrNoSubFieldsIsUnknown() {
        val unknownSub = blocks(RequestSubField("Название", "text"), RequestSubField("Будущее", "synthetic_sub_kind"))
        val noDictionary = blocks(RequestSubField("Оценка", "dictionary"))

        assertEquals(RequestFormAvailability.OnWebsite, template(unknownSub).toForm(1).availability)
        assertEquals(RequestFormAvailability.OnWebsite, template(blocks()).toForm(1).availability)
        assertEquals(RequestFormAvailability.OnWebsite, template(noDictionary).toForm(1).availability)
        assertEquals(RequestFormAvailability.Open, template(blocks(shown = false)).toForm(1).availability)
    }

    @Test
    fun aClosedTemplateStaysClosedWhateverItsFields() {
        val form = template(RequestField(fieldId = 60, fieldType = "synthetic_signature"), canApply = false).toForm(1)

        assertEquals(RequestFormAvailability.Closed::class, form.availability::class)
    }

    @Test
    fun blocksEncodeOneArrayPerBlockInSubFieldOrderUpToTheMost() {
        val field = blocks(
            RequestSubField("Название", "text"),
            RequestSubField("Кредиты", "number"),
            RequestSubField("Скан", "file"),
        ).copy(multipleFieldMaxBlock = 1)
        val value = RequestFormValue.Blocks(
            listOf(
                RequestFormBlock(1, listOf(RequestFormValue.Text(" Анализ "), RequestFormValue.Text("2,5"), RequestFormValue.File(RequestFormFile("stored-1", "a.pdf", 1)))),
                RequestFormBlock(2, listOf(RequestFormValue.Text("Лишний"), RequestFormValue.Text(""), RequestFormValue.File(null))),
            ),
        )

        assertEquals("""[["Анализ","2.5","stored-1"]]""", field.encode(value).value)
    }

    @Test
    fun aFileEncodesItsStoredNameAndAnEmptyOneNothing() {
        val field = known[5]

        assertEquals("stored-1", field.encode(RequestFormValue.File(RequestFormFile("stored-1", "Скан.pdf", 10))).value)
        assertEquals("", field.encode(RequestFormValue.File(null)).value)
    }

    @Test
    fun v2FormsJoinTheirCategoryByNameAndOthersFollowInTheirOrder() {
        val v1 = listOf(RequestCategory(id = 1, name = "Заказ документов", requests = listOf(RequestCatalogTemplate(id = 2706, name = "Справка")))).toEntries()
        val v2 = listOf(
            RequestV2Category(id = 3, name = "Последняя", sortOrder = null, forms = listOf(RequestV2Form(id = "33", name = "В", alias = "p3"))),
            RequestV2Category(id = 2, name = "Цифровые сервисы", sortOrder = 2, forms = listOf(RequestV2Form(id = "22", name = "Б", alias = "p2"))),
            RequestV2Category(id = 1, name = " ЗАКАЗ документов", sortOrder = 1, forms = listOf(RequestV2Form(id = "11", name = "А", alias = ""))),
        )

        assertEquals(
            listOf(
                RequestCatalogEntry(2706, "Справка", "Заказ документов"),
                RequestCatalogEntry(0, "А", "Заказ документов", v2Alias = "11"),
                RequestCatalogEntry(0, "Б", "Цифровые сервисы", v2Alias = "p2"),
                RequestCatalogEntry(0, "В", "Последняя", v2Alias = "p3"),
            ),
            mergeV2(v1, v2),
        )
    }
}
