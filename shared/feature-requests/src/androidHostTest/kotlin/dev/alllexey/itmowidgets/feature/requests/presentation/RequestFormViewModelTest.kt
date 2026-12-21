package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.toUiText
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import dev.alllexey.itmowidgets.testkit.respondJson
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The catalog and the native form over the real MyItmoApi client on a `MockEngine` with synthetic fixtures
 * (`resources/myitmo/requests/form/`). Every `send` answer is set by the test; an unexpected one fails it.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RequestFormViewModelTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun harness(demo: Boolean = false) = RequestsHarness(main.dispatcher, demo).apply {
        catalog = fixture("form/catalog.json")
        templates[2706] = fixture("form/template.json")
        dictionaries[301L to null] = fixture("form/dict-languages.json")
        dictionaries[302L to null] = fixture("form/dict-purposes.json")
        dictionaries[303L to null] = fixture("form/dict-ways.json")
        dictionaries[304L to "1"] = fixture("form/dict-offices-personal.json")
        dictionaries[304L to "2"] = fixture("form/dict-offices-post.json")
        answers("form/my-before-send.json")
    }

    private fun RequestsHarness.form(templateId: Long = 2706): RequestFormViewModel =
        RequestFormViewModel(formRepository(repository()), time).also { it.start(templateId) }

    private fun RequestFormViewModel.editing() = uiState.value.content as RequestFormContent.Editing

    private fun RequestFormContent.Editing.field(id: Long) = fields.first { it.id == id }

    private fun RequestsHarness.sends() = paths().count { it == RequestsHarness.SEND }

    private fun RequestsHarness.lastBody(path: String): JsonObject =
        Json.parseToJsonElement(bodies.last { it.first == path }.second).jsonObject

    /** Fills the form so `Далее` passes: a purpose and an office, then the confirmation. */
    private fun TestScope.confirmed(form: RequestFormViewModel) {
        form.select(12, "1")
        advanceUntilIdle()
        form.select(19, "11")
        advanceUntilIdle()
        form.next()
        advanceUntilIdle()
        assertIs<RequestFormContent.Confirming>(form.uiState.value.content)
    }

    @Test
    fun theCatalogListsEveryTemplateInMyItmosNamesAndOrderEachOpeningTheNativeForm() = runTest(main.dispatcher) {
        val harness = harness()

        val state = RequestCatalogViewModel(harness.formRepository(harness.repository())).also { advanceUntilIdle() }.uiState.value

        val sections = (state.content as RequestCatalogContent.Shown).groups
        assertEquals(listOf("Заказ документов", "Синтетические заявления"), sections.map { it.title })
        // A catalog this small opens with every category unfolded.
        assertEquals(listOf(true, true), sections.map { it.expanded })
        assertEquals(
            listOf(
                listOf("Синтетическая копия приказа", "Справка об обучении", "Справка с места учебы", "Выписка из зачетной книжки"),
                listOf("Синтетическое заявление", "Справка-вызов"),
            ),
            sections.map { section -> section.rows.map { it.name } },
        )
        val rows = sections.flatMap { it.rows }
        assertEquals(listOf(9001L, 2846L, 2706L, 3146L, 9002L, 2966L).map(AppRoutes::RequestForm), rows.map { it.route })
        assertTrue(rows.none { it.website })
        // Listing asks the catalog and the v2 forms, nothing else.
        assertEquals(listOf(RequestsHarness.CATALOG, RequestsHarness.FORMS_V2), harness.paths())
    }

    @Test
    fun enrollmentChangesUseTheWebsiteFromTheCatalogAndSearch() = runTest(main.dispatcher) {
        val harness = harness().apply {
            catalog = fixture("form/catalog.json")
                .replace("Синтетические заявления", "Переводы и восстановления")
                .replace("Синтетическое заявление", "Персональная анкета")
        }
        val vm = RequestCatalogViewModel(harness.formRepository(harness.repository()))
        advanceUntilIdle()
        val rows = assertIs<RequestCatalogContent.Shown>(vm.uiState.value.content).groups.flatMap { it.rows }
        val status = rows.single { it.name == "Персональная анкета" }
        assertTrue(status.website)
        assertEquals(AppRoutes.ItmoWeb.myItmo("/requests/new/9002"), status.route)
        assertFalse(rows.single { it.key == "v1:2706" }.website)

        vm.onQueryChange("персон анк")
        advanceUntilIdle()
        assertEquals(listOf(status), assertIs<RequestCatalogContent.Shown>(vm.uiState.value.content).results)
        assertEquals(listOf(RequestsHarness.CATALOG, RequestsHarness.FORMS_V2), harness.paths())
    }

    @Test
    fun aDuplicateInTheOrdinaryCatalogCannotHideAnEnrollmentCategory() = runTest(main.dispatcher) {
        val harness = harness().apply {
            catalog = fixture("form/catalog.json")
                .replace("Синтетические заявления", "Отчисление")
                .replace("9002", "2706")
        }
        val repo = harness.formRepository(harness.repository())
        val vm = RequestCatalogViewModel(repo)
        advanceUntilIdle()
        val rows = assertIs<RequestCatalogContent.Shown>(vm.uiState.value.content).groups.flatMap { it.rows }
        assertTrue(rows.single { it.key == "v1:2706" }.website)
        val restored = RequestFormViewModel(repo, harness.time).also { it.start(2706) }
        advanceUntilIdle()
        assertIs<RequestFormContent.OnWebsite>(restored.uiState.value.content)
        assertEquals(listOf(RequestsHarness.CATALOG, RequestsHarness.FORMS_V2), harness.paths())
    }

    @Test
    fun aRestoredStatusFormCannotReadItsFieldsOrSubmitThroughAStaleAction() = runTest(main.dispatcher) {
        val harness = harness().apply {
            catalog = fixture("form/catalog.json").replace("Заказ документов", "Академический отпуск")
        }
        val repo = harness.formRepository(harness.repository())
        val vm = RequestFormViewModel(repo, harness.time)
        vm.start(2706)
        advanceUntilIdle()
        assertEquals(
            RequestFormContent.OnWebsite("Справка с места учебы", AppRoutes.ItmoWeb.myItmo("/requests/new/2706")),
            vm.uiState.value.content,
        )
        vm.next()
        vm.send()
        advanceUntilIdle()
        assertIs<RequestSubmitOutcome.Failed>(repo.submit(2706, emptyMap(), emptySet()))
        assertEquals(listOf(RequestsHarness.CATALOG), harness.paths())
    }

    @Test
    fun theTemplateNameCanRequireTheWebsiteEvenInAnUnrelatedCategory() = runTest(main.dispatcher) {
        val harness = harness().apply {
            templates[2706] = fixture("form/template.json").replace("Справка с места учебы", "Отчисление по собственному желанию")
        }
        val form = harness.form()
        advanceUntilIdle()
        val result = assertIs<RequestFormContent.OnWebsite>(form.uiState.value.content)
        assertEquals(RequestFormContent.OnWebsite("Отчисление по собственному желанию", AppRoutes.ItmoWeb.myItmo("/requests/new/2706")), result)
        assertEquals(listOf(RequestsHarness.CATALOG, "/api/requests/2706"), harness.paths())
    }

    @Test
    fun aFailedCatalogRecheckDoesNotWriteOrRetryTheRequest() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form()
        advanceUntilIdle()
        confirmed(form)
        harness.offline = true
        form.send()
        advanceUntilIdle()
        assertNotNull(assertIs<RequestFormContent.Confirming>(form.uiState.value.content).banner)
        harness.offline = false
        advanceUntilIdle()
        assertEquals(0, harness.sends())
        assertEquals(0, harness.paths().count { it == RequestsHarness.MY })
    }

    @Test
    fun aCatalogChangeBeforeConfirmationCannotSubmitAnOldNativeForm() = runTest(main.dispatcher) {
        val harness = harness()
        val repo = harness.formRepository(harness.repository())
        assertIs<AppResult.Success<*>>(repo.catalog())
        val vm = RequestFormViewModel(repo, harness.time).also { it.start(2706) }
        advanceUntilIdle()
        confirmed(vm)
        assertEquals(1, harness.paths().count { it == RequestsHarness.CATALOG })
        harness.catalog = harness.fixture("form/catalog.json").replace("Заказ документов", "Отчисление")
        vm.send()
        advanceUntilIdle()
        assertEquals(0, harness.sends())
        assertEquals(0, harness.paths().count { it == RequestsHarness.MY })
        assertIs<RequestFormContent.OnWebsite>(vm.uiState.value.content)
    }

    @Test
    fun v2FormsJoinTheirCategoryByNameOrANewOneAtTheEndAndOpenTheWebsite() = runTest(main.dispatcher) {
        val harness = harness().apply { formsV2 = fixture("form/forms-v2.json") }

        val state = RequestCatalogViewModel(harness.formRepository(harness.repository())).also { advanceUntilIdle() }.uiState.value

        val sections = (state.content as RequestCatalogContent.Shown).groups
        assertEquals(listOf("Заказ документов", "Синтетические заявления", "Цифровые сервисы"), sections.map { it.title })
        val v2 = sections.flatMap { it.rows }.filter { it.website }
        assertEquals(
            listOf(
                "Синтетическая справка v2" to AppRoutes.ItmoWeb.myItmo("/requests/new/p901"),
                // A form without an alias opens by its id.
                "Синтетическая форма без адреса" to AppRoutes.ItmoWeb.myItmo("/requests/new/83"),
                "Синтетический доступ к облаку" to AppRoutes.ItmoWeb.myItmo("/requests/new/p902"),
            ),
            v2.map { it.name to it.route },
        )
        assertEquals("Заказ документов", v2[0].category)

        // The search finds them as it finds the others.
        val viewModel = RequestCatalogViewModel(harness.formRepository(harness.repository())).also { advanceUntilIdle() }
        viewModel.onQueryChange("облак")
        val results = (viewModel.uiState.value.content as RequestCatalogContent.Shown).results
        assertEquals(listOf("Синтетический доступ к облаку"), results?.map { it.name })
    }

    @Test
    fun aFailedV2CatalogLeavesTheV1Catalog() = runTest(main.dispatcher) {
        val harness = harness().apply { formsV2 = null }

        val state = RequestCatalogViewModel(harness.formRepository(harness.repository())).also { advanceUntilIdle() }.uiState.value

        val rows = (state.content as RequestCatalogContent.Shown).groups.flatMap { it.rows }
        assertEquals(6, rows.size)
        assertTrue(rows.none { it.website })
    }

    @Test
    fun aCatalogThatFailsOffersRetry() = runTest(main.dispatcher) {
        val harness = harness().apply { offline = true }
        val catalog = RequestCatalogViewModel(harness.formRepository(harness.repository())).also { advanceUntilIdle() }

        assertEquals(RequestCatalogContent.Failed(AppError.Network.toUiText()), catalog.uiState.value.content)

        harness.offline = false
        catalog.retry()
        advanceUntilIdle()
        assertIs<RequestCatalogContent.Shown>(catalog.uiState.value.content)
    }

    @Test
    fun theFormShowsMyItmosPrefilledValuesAndTheOptionsOfEveryVisibleDictionary() = runTest(main.dispatcher) {
        val harness = harness()

        val form = harness.form().also { advanceUntilIdle() }.editing()

        assertEquals(RequestFormHeader("Справка с места учебы", "Синтетическое описание & срок", UiText.Res(RequestsStrings.requests_form_units, listOf("Синтетический офис"))), form.header)
        // The organization is hidden at first and the file field never shows.
        assertEquals(listOf(11L, 12L, 14L, 15L, 16L, 17L, 18L, 19L), form.fields.map { it.id })
        assertEquals("Русский", form.field(11).shown)
        assertEquals(listOf(true, false), (form.field(11).options as RequestFormOptions.Ready).options.map { it.selected })
        assertEquals("1", form.field(14).text)
        assertTrue(form.field(15).readOnly)
        assertEquals("synthetic@example.com", form.field(15).text)
        assertEquals("1 сентября 2024", form.field(16).shown)
        assertNull(form.field(17).shown)
        assertEquals("Можно несколько", form.field(12).note)
        // The pickup office is asked with the pickup way's value.
        assertEquals(listOf("Синтетический корпус", "Другой корпус"), (form.field(19).options as RequestFormOptions.Ready).options.map { it.text })
        assertEquals(0, harness.paths().count { it == RequestsHarness.FORM_UPDATE })
    }

    @Test
    fun everyChangeReplaysFormUpdateWithEveryFieldAndTheFieldsFollowIt() = runTest(main.dispatcher) {
        val harness = harness()
        harness.formUpdate = { body ->
            val purpose = Json.parseToJsonElement(body).jsonObject["current_values"]!!.jsonArray
                .first { it.jsonObject["field_id"]!!.jsonPrimitive.content == "12" }.jsonObject["value"]!!.jsonPrimitive.content
            harness.fixture(if ("4" in purpose.split(',')) "form/form-update-show.json" else "form/form-update-hide.json")
        }
        val form = harness.form().also { advanceUntilIdle() }

        form.select(12, "4")
        advanceUntilIdle()

        assertTrue(13L in form.editing().fields.map { it.id })
        val body = harness.lastBody(RequestsHarness.FORM_UPDATE)
        assertEquals("12", body["changed_field"]!!.jsonPrimitive.content)
        val values = body["current_values"]!!.jsonArray.map { it.jsonObject }
        assertEquals((11..20).map { "$it" }, values.map { it["field_id"]!!.jsonPrimitive.content })
        val byId = values.associateBy { it["field_id"]!!.jsonPrimitive.content }
        assertEquals("1", byId["11"]!!["value"]!!.jsonPrimitive.content)
        assertNull(byId["11"]!!["field_type"], "a dictionary goes without its type")
        assertEquals("number", byId["14"]!!["field_type"]!!.jsonPrimitive.content)
        assertEquals("01.09.2024", byId["16"]!!["value"]!!.jsonPrimitive.content)
        assertEquals("", byId["20"]!!["value"]!!.jsonPrimitive.content)

        form.select(12, "4")
        advanceUntilIdle()
        assertFalse(13L in form.editing().fields.map { it.id })
    }

    @Test
    fun typingReplaysFormUpdateOnceAfterAPause() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }

        form.setText(14, "2")
        form.setText(14, "23")
        runCurrent()
        assertTrue(form.editing().busy)
        advanceUntilIdle()

        assertEquals(1, harness.paths().count { it == RequestsHarness.FORM_UPDATE })
        assertEquals("14", harness.lastBody(RequestsHarness.FORM_UPDATE)["changed_field"]!!.jsonPrimitive.content)
        assertFalse(form.editing().busy)
    }

    @Test
    fun aDependentDictionaryEmptiesReloadsAndTakesItsOnlyRequiredOption() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }
        form.select(19, "12")
        advanceUntilIdle()
        assertEquals("Другой корпус", form.editing().field(19).shown)

        form.select(18, "2")
        advanceUntilIdle()

        assertEquals(listOf("Почта"), (form.editing().field(19).options as RequestFormOptions.Ready).options.map { it.text })
        assertEquals("Почта", form.editing().field(19).shown)
    }

    @Test
    fun aFieldTheAppDoesNotFillThatBecomesVisibleSendsTheStudentToTheWebsite() = runTest(main.dispatcher) {
        val harness = harness().apply { formUpdate = { fixture("form/form-update-file.json") } }
        val form = harness.form().also { advanceUntilIdle() }

        form.select(11, "2")
        advanceUntilIdle()

        assertEquals(RequestFormContent.OnWebsite("Справка с места учебы", AppRoutes.ItmoWeb.myItmo("/requests/new/2706")), form.uiState.value.content)
    }

    @Test
    fun aRequiredFieldTheAppDoesNotFillShowsTheWebsiteAtOnce() = runTest(main.dispatcher) {
        val harness = harness().apply { templates[2706] = fixture("form/template-file.json") }

        val form = harness.form().also { advanceUntilIdle() }

        assertEquals(RequestFormContent.OnWebsite("Справка с места учебы", AppRoutes.ItmoWeb.myItmo("/requests/new/2706")), form.uiState.value.content)
        assertEquals(listOf(RequestsHarness.CATALOG, "/api/requests/2706"), harness.paths())
    }

    @Test
    fun aClosedTemplateShowsMyItmosReasonInsteadOfTheForm() = runTest(main.dispatcher) {
        val harness = harness().apply { templates[2706] = fixture("form/template-closed.json") }

        val form = harness.form().also { advanceUntilIdle() }

        assertEquals(
            RequestFormContent.Closed("Справка с места учебы", UiText.Dynamic("Синтетическая причина")),
            form.uiState.value.content,
        )
    }

    @Test
    fun nextChecksRequiredAndNumberFieldsBeforeTheConfirmation() = runTest(main.dispatcher) {
        val harness = harness().apply { formUpdate = { fixture("form/form-update-show.json") } }
        val form = harness.form().also { advanceUntilIdle() }

        form.setText(14, "два")
        form.next()
        advanceUntilIdle()

        val editing = form.editing()
        assertEquals(UiText.Res(RequestsStrings.requests_form_required), editing.field(12).error)
        assertEquals(UiText.Res(RequestsStrings.requests_form_required), editing.field(13).error)
        assertEquals(UiText.Res(RequestsStrings.requests_form_number), editing.field(14).error)
        assertNull(editing.field(11).error)
    }

    @Test
    fun theConfirmationRepeatsTheValuesAndOneSendFilesOnlyTheVisibleFields() = runTest(main.dispatcher) {
        val harness = harness().apply { send = { respondJson(fixture("form/send.json")) } }
        val form = harness.form().also { advanceUntilIdle() }
        form.setText(14, "2,5")
        form.setDateTime(17, 2026, 12, 18, 14, 30)
        confirmed(form)

        val confirming = form.uiState.value.content as RequestFormContent.Confirming
        assertEquals(
            listOf(
                "Язык справки" to "Русский",
                "Куда предоставляется" to "В банк",
                "Количество экземпляров" to "2,5",
                "Электронная почта" to "synthetic@example.com",
                "Обучение с" to "1 сентября 2024",
                "Когда забрать" to "18 декабря 2026, 14:30",
                "Способ получения" to "Лично",
                "Где забрать" to "Синтетический корпус",
            ),
            confirming.rows.map { it.label to (it.value as UiText.Dynamic).value },
        )

        harness.answers("form/my-after-send.json")
        val readsBefore = harness.paths().count { it == RequestsHarness.MY }
        form.send()
        form.send()
        advanceUntilIdle()

        assertEquals(1, harness.sends())
        val body = harness.lastBody(RequestsHarness.SEND)
        assertEquals("2706", body["request_id"]!!.jsonPrimitive.content)
        val sent = body["values"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("11", "12", "14", "15", "16", "17", "18", "19"), sent.map { it["field_id"]!!.jsonPrimitive.content })
        assertEquals("2.5", sent[2]["value"]!!.jsonPrimitive.content)
        assertEquals("18.12.2026 14:30", sent[5]["value"]!!.jsonPrimitive.content)
        assertEquals(RequestFormContent.Done("Справка с места учебы", RequestFormResult.Filed(afterLostAnswer = false)), form.uiState.value.content)
        // The list is read right before the send and again after it.
        assertEquals(readsBefore + 2, harness.paths().count { it == RequestsHarness.MY })
    }

    @Test
    fun aLostAnswerWithTheRequestInTheListIsFiled() = runTest(main.dispatcher) {
        val harness = harness()
        harness.send = {
            harness.answers("form/my-after-send.json")
            throw IOException("timeout")
        }
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        form.send()
        advanceUntilIdle()

        assertEquals(RequestFormResult.Filed(afterLostAnswer = true), (form.uiState.value.content as RequestFormContent.Done).result)
        assertEquals(1, harness.sends())
    }

    @Test
    fun aServerErrorWithoutTextAndNoNewRequestOffersTheConfirmationAgainButSendsNothingByItself() = runTest(main.dispatcher) {
        val harness = harness().apply {
            send = { respondJson(fixture("form/send-server-error.json"), HttpStatusCode.InternalServerError) }
        }
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        form.send()
        advanceUntilIdle()
        assertEquals(RequestFormResult.NotInList, (form.uiState.value.content as RequestFormContent.Done).result)

        form.recheck()
        advanceUntilIdle()
        form.returnToRequest()
        advanceUntilIdle()

        assertIs<RequestFormContent.Confirming>(form.uiState.value.content)
        assertEquals(1, harness.sends())
    }

    @Test
    fun aBadGatewayWithAnEmptyBodyIsALostAnswerToo() = runTest(main.dispatcher) {
        val harness = harness().apply { send = { respond("", HttpStatusCode.BadGateway) } }
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        form.send()
        advanceUntilIdle()

        assertEquals(RequestFormResult.NotInList, (form.uiState.value.content as RequestFormContent.Done).result)
    }

    @Test
    fun whenTheListDoesNotLoadAfterALostAnswerTheScreenSaysNobodyCanTell() = runTest(main.dispatcher) {
        val harness = harness()
        harness.send = {
            harness.offline = true
            throw IOException("connection reset")
        }
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        form.send()
        advanceUntilIdle()
        assertEquals(RequestFormResult.Unknown(AppError.Network.toUiText()), (form.uiState.value.content as RequestFormContent.Done).result)
        form.returnToRequest()
        assertIs<RequestFormContent.Done>(form.uiState.value.content, "no way back to sending while nobody can tell")

        harness.offline = false
        harness.answers("form/my-after-send.json")
        form.recheck()
        advanceUntilIdle()

        assertEquals(RequestFormResult.Filed(afterLostAnswer = true), (form.uiState.value.content as RequestFormContent.Done).result)
        assertEquals(1, harness.sends())
    }

    @Test
    fun myItmosFieldErrorsGoUnderTheirFieldsAndTheRestAsWritten() = runTest(main.dispatcher) {
        val harness = harness().apply {
            formUpdate = { fixture("form/form-update-show.json") }
            send = { respondJson(fixture("form/send-invalid.json"), HttpStatusCode.BadRequest) }
        }
        val form = harness.form().also { advanceUntilIdle() }
        form.setText(13, "Синтетическая организация")
        confirmed(form)

        form.send()
        advanceUntilIdle()

        val editing = form.editing()
        assertEquals(UiText.Dynamic("Заполните поле"), editing.field(13).error)
        assertEquals(RequestFormBanner(UiText.Dynamic("Синтетическая ошибка без поля")), editing.banner)
    }

    @Test
    fun aRefusalWithMyItmosTextStaysOnTheConfirmationAsWritten() = runTest(main.dispatcher) {
        val harness = harness().apply { send = { respondJson(fixture("form/send-refused.json"), HttpStatusCode.BadRequest) } }
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        form.send()
        advanceUntilIdle()

        val confirming = form.uiState.value.content as RequestFormContent.Confirming
        assertEquals(UiText.Dynamic("Синтетический отказ: заявка уже подана"), confirming.banner)
        assertFalse(confirming.sending)
    }

    @Test
    fun offlineBeforeTheSendSendsNothing() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)
        harness.offline = true

        form.send()
        advanceUntilIdle()

        assertEquals(AppError.Network.toUiText(), (form.uiState.value.content as RequestFormContent.Confirming).banner)
        assertEquals(0, harness.sends())
    }

    @Test
    fun backOnTheConfirmationReturnsToTheFormWithTheValues() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }
        confirmed(form)

        assertTrue(form.back())
        advanceUntilIdle()

        assertEquals("В банк", form.editing().field(12).shown)
        assertFalse(form.back())
    }

    @Test
    fun noModelOrStateTellsThePrefilledPersonalData() = runTest(main.dispatcher) {
        val harness = harness()
        val repository = harness.formRepository(harness.repository())
        val form = RequestFormViewModel(repository, harness.time).also { it.start(2706); advanceUntilIdle() }

        val loaded = (repository.form(2706) as AppResult.Success).value
        listOf(loaded.toString(), loaded.fields.toString(), form.uiState.value.toString()).forEach {
            assertFalse("synthetic@example.com" in it, it)
            assertFalse("Русский" in it, it)
        }
    }
}
