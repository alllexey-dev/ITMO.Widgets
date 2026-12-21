package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.FakePickedFile
import dev.alllexey.itmowidgets.feature.requests.RequestsHarness
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFileLimits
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Files, blocks, searched dictionaries and attachments of the native form over the real MyItmoApi client on a
 * `MockEngine` with the synthetic template `form/template-blocks.json` (9003): a multiple-choice dictionary (31), a
 * required file (32), a `multiple_field` of at most two blocks (33) and a people dictionary that answers a full page
 * (34).
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RequestFormFilesBlocksTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun harness() = RequestsHarness(main.dispatcher).apply {
        catalog = fixture("form/catalog.json").replace("9002", TEMPLATE.toString())
        templates[TEMPLATE] = fixture("form/template-blocks.json")
        dictionaries[403L to null] = fixture("form/dict-bases.json")
        dictionaries[402L to null] = fixture("form/dict-grades.json")
        dictionaries[404L to null] = fixture("form/dict-people-first.json")
        answers("form/my-before-send.json")
    }

    private fun RequestsHarness.form(): RequestFormViewModel =
        RequestFormViewModel(formRepository(repository()), time).also { it.start(TEMPLATE) }

    private fun RequestFormViewModel.editing() = uiState.value.content as RequestFormContent.Editing

    private fun RequestFormContent.Editing.field(id: Long) = fields.first { it.id == id }

    private fun RequestsHarness.uploads() = paths().count { it == RequestsHarness.UPLOAD }

    private fun RequestsHarness.lastSend(): List<JsonObject> =
        Json.parseToJsonElement(bodies.last { it.first == RequestsHarness.SEND }.second).jsonObject["values"]!!
            .jsonArray.map { it.jsonObject }

    /** Uploads answer with `form/upload.json`, each once [gate] opens (open from the start unless given). */
    private fun RequestsHarness.uploadsAnswer(gate: CompletableDeferred<Unit> = CompletableDeferred(Unit)) {
        upload = {
            gate.await()
            respondJson(fixture("form/upload.json"))
        }
    }

    private fun block(form: RequestFormViewModel, index: Int) = form.editing().field(BLOCKS).blocks!!.blocks[index]

    /** Fills every required value so `Далее` passes. */
    private fun TestScope.filled(form: RequestFormViewModel) {
        form.setChoices(RequestFieldKey(31), listOf("1", "3"))
        form.pickFile(RequestFieldKey(FILE), FakePickedFile("scan.pdf", ByteArray(1500)))
        advanceUntilIdle()
        val first = block(form, 0).id
        form.setText(RequestFieldKey(BLOCKS, first, 0), "Синтетическая дисциплина")
        form.setText(RequestFieldKey(BLOCKS, first, 1), "3,5")
        form.setDate(RequestFieldKey(BLOCKS, first, 2), 2026, 6, 20)
        form.select(RequestFieldKey(BLOCKS, first, 3), "5")
        advanceUntilIdle()
    }

    @Test
    fun aTemplateOfFilesBlocksAndDictionariesOpensNativelyWithItsAttachment() = runTest(main.dispatcher) {
        val harness = harness()

        val editing = harness.form().also { advanceUntilIdle() }.editing()

        assertEquals(listOf(31L, 32L, 33L, 34L), editing.fields.map { it.id })
        assertEquals(RequestFormInput.FILE, editing.field(FILE).input)
        assertEquals(RequestFormFileState.Empty, editing.field(FILE).file)
        assertEquals("pdf до 5 МБ", editing.field(FILE).note)
        val blocks = assertNotNull(editing.field(BLOCKS).blocks)
        assertEquals(listOf("Дисциплина 1"), blocks.blocks.map { it.title })
        assertEquals(listOf("Название", "Кредиты", "Дата", "Оценка", "Подтверждение"), blocks.blocks[0].fields.map { it.label })
        // The only block cannot go.
        assertNull(blocks.blocks[0].remove)
        assertNotNull(blocks.add)
        assertTrue(editing.field(31).multiple)
        assertTrue(editing.field(34).searchable)
        assertFalse(editing.field(31).searchable)
        assertEquals(listOf(UiText.Dynamic("Синтетический образец.pdf")), editing.attachments.map { it.name })
    }

    @Test
    fun aPickedFileUploadsAtOnceAndItsStoredNameIsTheValue() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val harness = harness().apply { uploadsAnswer(gate) }
        val form = harness.form().also { advanceUntilIdle() }
        val file = FakePickedFile("Скан.pdf", ByteArray(3000))

        form.pickFile(RequestFieldKey(FILE), file)
        advanceUntilIdle()
        assertIs<RequestFormFileState.Uploading>(form.editing().field(FILE).file)
        assertTrue(form.editing().busy)
        gate.complete(Unit)
        advanceUntilIdle()

        val uploaded = assertIs<RequestFormFileState.Uploaded>(form.editing().field(FILE).file)
        assertEquals("Скан.pdf", uploaded.name)
        assertEquals(UiText.Res(RequestsStrings.requests_form_file_kb, listOf(3L)), uploaded.size)
        assertEquals(1, harness.uploads())
        assertFalse(form.editing().busy)
        // The stored name goes to My ITMO's visibility update, as the site sends it.
        val update = Json.parseToJsonElement(harness.bodies.last { it.first == RequestsHarness.FORM_UPDATE }.second).jsonObject
        val sent = update.values.flatMap { (it as? kotlinx.serialization.json.JsonArray).orEmpty() }.map { it.jsonObject }
        assertTrue(sent.any { it["value"]?.jsonPrimitive?.content == "synthetic-upload-0001.pdf" }, "$update")
    }

    @Test
    fun aFailedUploadOffersRetryWhichReadsTheFileAgain() = runTest(main.dispatcher) {
        val harness = harness().apply { upload = { respond("", HttpStatusCode.BadGateway) } }
        val form = harness.form().also { advanceUntilIdle() }
        val file = FakePickedFile("scan.pdf", ByteArray(10))

        form.pickFile(RequestFieldKey(FILE), file)
        advanceUntilIdle()
        val failed = assertIs<RequestFormFileState.Failed>(form.editing().field(FILE).file)
        assertTrue(failed.retry)

        harness.uploadsAnswer()
        form.retryUpload(RequestFieldKey(FILE))
        advanceUntilIdle()

        assertIs<RequestFormFileState.Uploaded>(form.editing().field(FILE).file)
        assertEquals(2, file.reads)
        assertEquals(2, harness.uploads())
    }

    @Test
    fun aFileOverTheLimitIsNeverSentWhetherTheSizeIsKnownOrOnlyRead() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }

        val stated = FakePickedFile("big.pdf", ByteArray(1), size = RequestFileLimits.MAX_BYTES + 1)
        form.pickFile(RequestFieldKey(FILE), stated)
        advanceUntilIdle()
        val tooLarge = assertIs<RequestFormFileState.Failed>(form.editing().field(FILE).file)
        assertFalse(tooLarge.retry)
        assertEquals(0, stated.reads)

        val unknown = FakePickedFile("big.pdf", ByteArray((RequestFileLimits.MAX_BYTES + 1).toInt()), size = null)
        form.pickFile(RequestFieldKey(FILE), unknown)
        advanceUntilIdle()
        assertFalse(assertIs<RequestFormFileState.Failed>(form.editing().field(FILE).file).retry)

        assertEquals(0, harness.uploads())
    }

    @Test
    fun anUnreadableFileFailsWithoutAnUpload() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }

        form.pickFile(RequestFieldKey(FILE), FakePickedFile("gone.pdf", ByteArray(4), fail = true))
        advanceUntilIdle()

        assertTrue(assertIs<RequestFormFileState.Failed>(form.editing().field(FILE).file).retry)
        assertEquals(0, harness.uploads())
    }

    @Test
    fun aRemovedFileEmptiesTheFieldAndALateAnswerOfItsUploadIsDropped() = runTest(main.dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val harness = harness().apply { uploadsAnswer(gate) }
        val form = harness.form().also { advanceUntilIdle() }

        form.pickFile(RequestFieldKey(FILE), FakePickedFile("scan.pdf", ByteArray(10)))
        advanceUntilIdle()
        form.removeFile(RequestFieldKey(FILE))
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(RequestFormFileState.Empty, form.editing().field(FILE).file)
    }

    @Test
    fun nextWaitsForAnUploadAndARequiredEmptyFileBlocksIt() = runTest(main.dispatcher) {
        val harness = harness().apply { uploadsAnswer() }
        val form = harness.form().also { advanceUntilIdle() }

        form.next()
        advanceUntilIdle()
        assertNotNull(form.editing().field(FILE).error)

        filled(form)
        val gate = CompletableDeferred<Unit>()
        harness.uploadsAnswer(gate)
        form.pickFile(RequestFieldKey(FILE), FakePickedFile("other.pdf", ByteArray(20)))
        form.next()
        advanceUntilIdle()
        assertIs<RequestFormContent.Editing>(form.uiState.value.content)
        gate.complete(Unit)
        advanceUntilIdle()

        assertIs<RequestFormContent.Confirming>(form.uiState.value.content)
    }

    @Test
    fun blocksAddUpToMyItmosMostAndRemoveWhileMoreThanOneIsLeft() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }

        form.addBlock(BLOCKS)
        form.addBlock(BLOCKS)
        advanceUntilIdle()

        val blocks = form.editing().field(BLOCKS).blocks!!
        assertEquals(listOf("Дисциплина 1", "Дисциплина 2"), blocks.blocks.map { it.title })
        assertNull(blocks.add)
        assertEquals(UiText.Res(RequestsStrings.requests_form_block_remove, listOf("Дисциплина 2")), blocks.blocks[1].remove)

        form.setText(RequestFieldKey(BLOCKS, blocks.blocks[1].id, 0), "Вторая")
        form.removeBlock(BLOCKS, blocks.blocks[0].id)
        advanceUntilIdle()

        val left = form.editing().field(BLOCKS).blocks!!
        assertEquals(listOf("Дисциплина 1"), left.blocks.map { it.title })
        assertEquals("Вторая", left.blocks[0].fields[0].text)
        form.removeBlock(BLOCKS, left.blocks[0].id)
        assertEquals(1, form.editing().field(BLOCKS).blocks!!.blocks.size)
    }

    @Test
    fun theSendEncodesBlocksFilesAndSeveralOptionsAsTheSiteDoes() = runTest(main.dispatcher) {
        val harness = harness().apply {
            uploadsAnswer()
            send = { respondJson(fixture("form/send.json")) }
        }
        val form = harness.form().also { advanceUntilIdle() }
        filled(form)
        form.addBlock(BLOCKS)
        advanceUntilIdle()
        val second = block(form, 1).id
        form.setText(RequestFieldKey(BLOCKS, second, 0), "Вторая дисциплина")
        form.select(RequestFieldKey(BLOCKS, second, 3), "4")
        form.pickFile(RequestFieldKey(BLOCKS, second, 4), FakePickedFile("proof.pdf", ByteArray(5)))
        advanceUntilIdle()

        form.next()
        advanceUntilIdle()
        val confirming = assertIs<RequestFormContent.Confirming>(form.uiState.value.content)
        assertEquals(
            listOf("Основания", "Скан заявления", "Дисциплина 1", "Дисциплина 2", "Консультант"),
            confirming.rows.map { it.label },
        )
        form.send()
        advanceUntilIdle()

        val sent = harness.lastSend().associate { it["field_id"]!!.jsonPrimitive.content to it["value"]!!.jsonPrimitive.content }
        assertEquals("1,3", sent["31"])
        assertEquals("synthetic-upload-0001.pdf", sent["32"])
        assertEquals(
            """[["Синтетическая дисциплина","3.5","20.06.2026","5",""],["Вторая дисциплина","","","4","synthetic-upload-0001.pdf"]]""",
            sent["33"],
        )
        assertEquals(2, harness.uploads())
    }

    @Test
    fun myItmosBlockErrorsLandOnTheirSubFieldAndTheRestOnTheField() = runTest(main.dispatcher) {
        val harness = harness().apply {
            uploadsAnswer()
            send = { respondJson(fixture("form/send-invalid-blocks.json"), HttpStatusCode.BadRequest) }
        }
        val form = harness.form().also { advanceUntilIdle() }
        filled(form)
        form.addBlock(BLOCKS)
        advanceUntilIdle()
        form.setText(RequestFieldKey(BLOCKS, block(form, 1).id, 0), "Вторая")
        form.select(RequestFieldKey(BLOCKS, block(form, 1).id, 3), "4")
        form.next()
        advanceUntilIdle()

        form.send()
        advanceUntilIdle()

        val editing = form.editing()
        assertEquals(UiText.Dynamic("Синтетическая ошибка файла"), editing.field(FILE).error)
        assertEquals(UiText.Dynamic("Синтетическая ошибка названия"), block(form, 1).fields[0].error)
        assertNull(block(form, 0).fields[0].error)
        // Part 9 names no block: its text joins the field's own.
        assertEquals(UiText.Dynamic("Синтетическая ошибка блока\nСинтетическая ошибка вне блоков"), editing.field(BLOCKS).error)
    }

    @Test
    fun aSearchAsksMyItmoOnceAfterThePauseWithTheLastQuery() = runTest(main.dispatcher) {
        val harness = harness().apply { searches[404L to "Си"] = fixture("form/dict-people-search.json") }
        val form = harness.form().also { advanceUntilIdle() }
        val key = RequestFieldKey(34)
        val asked = { harness.requests.count { it.url.parameters["q"] != null } }

        form.search(key, "")
        runCurrent()
        assertEquals(20, (form.editing().search!!.results as RequestFormOptions.Ready).options.size)
        form.search(key, "С")
        advanceTimeBy(200)
        form.search(key, "Си")
        advanceTimeBy(399)
        runCurrent()
        assertEquals(0, asked())
        assertEquals(RequestFormOptions.Loading, form.editing().search!!.results)
        advanceUntilIdle()

        assertEquals(1, asked())
        val results = form.editing().search!!.results as RequestFormOptions.Ready
        assertEquals(listOf("Синтетическая Вера Олеговна"), results.options.map { it.text })

        form.setChoices(key, listOf("777"))
        form.endSearch()
        advanceUntilIdle()
        assertNull(form.editing().search)
        assertEquals("Синтетическая Вера Олеговна", form.editing().field(34).shown)
    }

    @Test
    fun aFailedSearchIsAskedAgainForTheSameQuery() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }
        val key = RequestFieldKey(34)

        form.search(key, "Си")
        advanceUntilIdle()
        assertEquals(RequestFormOptions.Failed, form.editing().search!!.results)

        harness.searches[404L to "Си"] = harness.fixture("form/dict-people-search.json")
        form.search(key, "Си")
        advanceUntilIdle()
        assertIs<RequestFormOptions.Ready>(form.editing().search!!.results)
    }

    @Test
    fun anAttachmentDownloadsAndOpens() = runTest(main.dispatcher) {
        val harness = harness().apply { templateFiles["601"] = "%PDF-synthetic".encodeToByteArray() }
        val form = harness.form().also { advanceUntilIdle() }
        val key = form.editing().attachments.single().key
        val events = mutableListOf<RequestFormEvent>()
        val collecting = launch { form.events.collect { events += it } }

        form.openAttachment(key)
        advanceUntilIdle()
        collecting.cancel()

        assertTrue(RequestsHarness.TEMPLATE_FILE + "601" in harness.paths(), "${harness.paths()}")
        val open = assertIs<RequestFormEvent.OpenFile>(events.single())
        assertEquals("application/pdf", open.mimeType)
        assertEquals("%PDF-synthetic".encodeToByteArray().toList(), harness.saved.file!!.third.toList())
    }

    @Test
    fun aMissingAttachmentSaysSoOnItsRow() = runTest(main.dispatcher) {
        val harness = harness()
        val form = harness.form().also { advanceUntilIdle() }

        form.openAttachment(form.editing().attachments.single().key)
        advanceUntilIdle()

        val row = form.editing().attachments.single()
        assertEquals(RequestFileStatus.FAILED, row.status)
        assertNotNull(row.note)
    }

    private companion object {
        const val TEMPLATE = 9003L
        const val FILE = 32L
        const val BLOCKS = 33L
    }
}
