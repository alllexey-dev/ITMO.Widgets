package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFiledCheck
import dev.alllexey.itmowidgets.feature.requests.domain.RequestForm
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormRepository
import dev.alllexey.itmowidgets.feature.requests.domain.RequestDictionaryRef
import dev.alllexey.itmowidgets.feature.requests.domain.RequestFormValue
import dev.alllexey.itmowidgets.feature.requests.domain.RequestPickedFile
import dev.alllexey.itmowidgets.feature.requests.domain.RequestTemplateAttachment
import dev.alllexey.itmowidgets.feature.requests.domain.RequestSubmitOutcome
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsPlurals
import dev.alllexey.itmowidgets.testkit.TestMainDispatcher
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** The catalog's search, its folding and its view model (docs/features/requests.md#new-request). */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RequestCatalogTest {

    private val main = TestMainDispatcher()

    @BeforeTest
    fun setUp() = main.install()

    @AfterTest
    fun tearDown() = main.reset()

    private fun matches(query: String, name: String, category: String = "Заказ документов") =
        RequestCatalogMatcher.matches(RequestCatalogMatcher.words(query), name, category)

    @Test
    fun onlyEnrollmentChangesAndV2UseTheWebsite() {
        val entries = listOf(
            RequestCatalogEntry(1, "Отчисление по собственному желанию", "Учеба"),
            RequestCatalogEntry(2, "Предоставление академического отпуска", "Учеба"),
            RequestCatalogEntry(3, "По уходу за ребёнком", "АКАДЕМИЧЕСКИЙ  ОТПУСК"),
            RequestCatalogEntry(4, "Персональная анкета", "Переводы и восстановления"),
            RequestCatalogEntry(5, "Перевод на другую образовательную программу", "Учеба"),
            RequestCatalogEntry(6, "Восстановление в числе студентов", "Учеба"),
            RequestCatalogEntry(7, "Academic leave", "Education"),
            RequestCatalogEntry(8, "Академическая справка", "Заказ документов"),
            RequestCatalogEntry(9, "Восстановление пароля", "Учеба"),
            RequestCatalogEntry(10, "Перевод справки на английский", "Заказ документов"),
            RequestCatalogEntry(11, "Академическая мобильность", "Учеба"),
            RequestCatalogEntry(0, "Отчисление", "Отчисление", v2Alias = "p503"),
        )
        val rows = RequestCatalogPresenter.categories(entries).flatMap { it.rows }.associateBy { it.key }
        for (id in 1L..7L) {
            val row = rows.getValue("v1:$id")
            assertTrue(row.website)
            assertEquals(AppRoutes.ItmoWeb.myItmo("/requests/new/$id"), row.route)
        }
        for (id in 8L..11L) {
            val row = rows.getValue("v1:$id")
            assertFalse(row.website)
            assertEquals(AppRoutes.RequestForm(id), row.route)
        }
        assertEquals(AppRoutes.ItmoWeb.myItmo("/requests/new/p503"), rows.getValue("v2:p503").route)
    }

    @Test
    fun everyWordOfTheQueryStartsAWordOfTheNameInAnyOrder() {
        assertTrue(matches("спр мест", "Справка с места учебы"))
        assertTrue(matches("мест спр", "Справка с места учебы"))
        assertTrue(matches("СПРАВКА", "Справка с места учебы"))
        // A word inside a word is no match, and every word must match.
        assertFalse(matches("равка", "Справка с места учебы"))
        assertFalse(matches("спр работы", "Справка с места учебы"))
    }

    @Test
    fun yoIsYeAndPunctuationSplitsWords() {
        assertTrue(matches("зачет", "Выписка из зачётной книжки"))
        assertTrue(matches("зачёт", "Выписка из зачетной книжки"))
        assertTrue(matches("вызов", "Справка-вызов"))
        assertTrue(matches("063", "Внесение данных о прививках (выписка о прививках/ф.063)", "Здоровье"))
        assertTrue(matches("№4", "Предоставление данных (Приложение №4)"))
    }

    @Test
    fun theCategoryCountsAsWords() {
        assertTrue(matches("здоров", "Справка для бассейна", "Здоровье"))
        assertTrue(matches("бассейн здоров", "Справка для бассейна", "Здоровье"))
        assertFalse(matches("отпуск", "Справка для бассейна", "Здоровье"))
    }

    @Test
    fun aQueryWithoutWordsShowsTheGroups() {
        assertEquals(emptyList(), RequestCatalogMatcher.words(""))
        assertEquals(emptyList(), RequestCatalogMatcher.words("  - . "))
        val content = RequestCatalogPresenter.content(RequestCatalogFixture.categories, " ", emptySet())
        assertNull(assertIs<RequestCatalogContent.Shown>(content).results)
    }

    @Test
    fun resultsAreFlatInTheGroupsOrderWithTheirCategory() {
        val content = RequestCatalogPresenter.content(RequestCatalogFixture.categories, "справк", emptySet())
        val results = assertIs<RequestCatalogContent.Shown>(content).results!!
        val order = RequestCatalogFixture.categories.flatMap { category -> category.rows.map { it.key } }
        assertEquals(results.map { it.key }, order.filter { key -> key in results.map { it.key } })
        assertTrue(results.any { it.category == "Здоровье" } && results.any { it.category == "Заказ документов" })
        assertEquals(
            emptyList(),
            assertIs<RequestCatalogContent.Shown>(RequestCatalogPresenter.content(RequestCatalogFixture.categories, "ипотека", emptySet())).results,
        )
    }

    @Test
    fun theDocumentsCategoryComesFirstAndALongCatalogOpensFolded() {
        val titles = RequestCatalogFixture.categories.map { it.title }
        assertEquals("Заказ документов", titles.first())
        // The others keep My ITMO's order.
        assertEquals(listOf("Учеба", "Академический отпуск", "Безопасность"), titles.drop(1).take(3))
        assertEquals(emptySet(), RequestCatalogPresenter.initiallyExpanded(RequestCatalogFixture.categories))
        val group = (RequestCatalogPresenter.content(RequestCatalogFixture.categories, "", setOf("Заказ документов")) as RequestCatalogContent.Shown).groups.first()
        assertEquals(UiText.Plural(RequestsPlurals.requests_catalog_count, 17, listOf(17)), group.count)
    }

    @Test
    fun theDocumentsCategoryIsFoundByItsTemplatesThenByItsNameElseTheOrderStays() {
        val renamed = entries("Учеба" to 1L, "Справки" to 2706L, "Другое" to 3L) + filler()
        assertEquals("Справки", RequestCatalogPresenter.categories(renamed).first().title)

        val byName = entries("Учеба" to 1L, "заказ  ДОКУМЕНТОВ" to 4L, "Другое" to 3L) + filler()
        val categories = RequestCatalogPresenter.categories(byName)
        assertEquals("заказ  ДОКУМЕНТОВ", categories.first().title)

        val without = entries("Учеба" to 1L, "Другое" to 3L) + filler()
        val plain = RequestCatalogPresenter.categories(without)
        assertEquals(listOf("Учеба", "Другое", "Прочее"), plain.map { it.title })
    }

    @Test
    fun aSmallCatalogOpensWithEveryCategoryUnfolded() {
        val small = entries("Заказ документов" to 2706L, "Другое" to 3L)
        assertEquals(setOf("Заказ документов", "Другое"), RequestCatalogPresenter.initiallyExpanded(RequestCatalogPresenter.categories(small)))
    }

    @Test
    fun theViewModelFoldsSearchesAndRestoresTheGroups() = runTest(main.dispatcher) {
        val model = RequestCatalogViewModel(FakeForms(AppResult.Success(RequestCatalogFixture.entries))).also { advanceUntilIdle() }

        fun shown() = model.uiState.value.content as RequestCatalogContent.Shown
        assertEquals(emptyList(), shown().groups.filter { it.expanded }.map { it.title })

        model.onToggleGroup("Здоровье")
        model.onToggleGroup("Заказ документов")
        model.onToggleGroup("Заказ документов")
        assertEquals(listOf("Здоровье"), shown().groups.filter { it.expanded }.map { it.title })

        model.onQueryChange("спр мест")
        assertEquals("спр мест", model.uiState.value.query)
        assertEquals(listOf("Справка с места учебы"), shown().results!!.map { it.name })

        model.onQueryChange("")
        assertNull(shown().results)
        // The folding survives the search.
        assertEquals(listOf("Здоровье"), shown().groups.filter { it.expanded }.map { it.title })
    }

    @Test
    fun aFailedCatalogKeepsTheQueryAndTheRetryLoadsIt() = runTest(main.dispatcher) {
        val forms = FakeForms(AppResult.Failure(AppError.Network))
        val model = RequestCatalogViewModel(forms).also { advanceUntilIdle() }
        model.onQueryChange("спр")
        assertIs<RequestCatalogContent.Failed>(model.uiState.value.content)

        forms.answer = AppResult.Success(RequestCatalogFixture.entries)
        model.retry()
        advanceUntilIdle()
        val shown = assertIs<RequestCatalogContent.Shown>(model.uiState.value.content)
        assertTrue(shown.results!!.isNotEmpty())
        assertEquals(emptyList(), shown.groups.filter { it.expanded }.map { it.title })
    }

    private fun entries(vararg categories: Pair<String, Long>) =
        categories.map { (category, id) -> RequestCatalogEntry(id, "Заявка $id", category) }

    /** Enough templates for a long catalog. */
    private fun filler() = (100L..112L).map { RequestCatalogEntry(it, "Заявка $it", "Прочее") }

    private class FakeForms(var answer: AppResult<List<RequestCatalogEntry>>) : RequestFormRepository {
        override suspend fun catalog() = answer
        override suspend fun form(templateId: Long): AppResult<RequestForm> = error("not used")
        override suspend fun options(
            templateId: Long,
            ref: RequestDictionaryRef,
            values: Map<Long, RequestFormValue>,
            query: String?,
        ) = error("not used")
        override suspend fun visibility(
            templateId: Long,
            changed: Long,
            values: Map<Long, RequestFormValue>,
        ) = error("not used")
        override suspend fun upload(file: RequestPickedFile) = error("not used")
        override suspend fun attachment(attachment: RequestTemplateAttachment) = error("not used")
        override suspend fun submit(templateId: Long, values: Map<Long, RequestFormValue>, visible: Set<Long>): RequestSubmitOutcome = error("not used")
        override suspend fun check(templateId: Long): RequestFiledCheck = error("not used")
    }
}
