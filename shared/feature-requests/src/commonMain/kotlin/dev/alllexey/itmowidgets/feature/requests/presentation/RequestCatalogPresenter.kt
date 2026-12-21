package dev.alllexey.itmowidgets.feature.requests.presentation

import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.feature.requests.domain.RequestCatalogEntry
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsPlurals

/** A category of the loaded catalog with its templates, before the screen's folding and search are applied. */
internal data class RequestCatalogCategory(val title: String, val rows: List<RequestCatalogRow>)

/**
 * The catalog of `Новая заявка` (docs/features/requests.md#new-request): My ITMO's categories with `Заказ документов`
 * moved to the front, which of them start unfolded, and what a query finds. Pure, so Compose and SwiftUI draw the same
 * state.
 */
internal object RequestCatalogPresenter {

    /** Up to this many templates in all, every category starts unfolded (the demo's catalog). */
    const val SMALL_CATALOG = 12

    /** The name of the category with the certificates, the fallback when none of [CERTIFICATES] is listed. */
    const val DOCUMENTS = "Заказ документов"

    /**
     * Templates seen in `Заказ документов` on 2026-12-15 (the native certificates): the category holding most of them is
     * that category whatever My ITMO calls it. My ITMO's catalog has a category id, but which id it is was never read.
     */
    private val CERTIFICATES: Set<Long> = setOf(2706L, 2846L, 3146L, 3706L, 2966L, 7826L)
    private val CERTIFICATE_KEYS: Set<String> = CERTIFICATES.mapTo(mutableSetOf()) { "v1:$it" }

    /**
     * Every template of [entries] under its category, in My ITMO's order except that the documents category
     * ([documents]) comes first. Enrollment changes and v2 forms go directly to my.itmo.ru.
     */
    fun categories(entries: List<RequestCatalogEntry>): List<RequestCatalogCategory> {
        val categories = entries
            .distinctBy { it.v2Alias?.let { alias -> "v2:$alias" } ?: "v1:${it.id}" }
            .groupBy { it.category }
            .map { (category, rows) -> RequestCatalogCategory(category, rows.map(::row)) }
        val documents = documents(categories) ?: return categories
        return listOf(documents) + (categories - documents)
    }

    /**
     * The category of the certificates, put first: the one holding most of [CERTIFICATES], else the one named
     * [DOCUMENTS] (letter case and `ё` aside), else none.
     */
    fun documents(categories: List<RequestCatalogCategory>): RequestCatalogCategory? {
        val byTemplates = categories
            .map { category -> category to category.rows.count { it.key in CERTIFICATE_KEYS } }
            .filter { (_, count) -> count > 0 }
            .maxByOrNull { (_, count) -> count }
            ?.first
        return byTemplates ?: categories.firstOrNull { RequestCatalogMatcher.same(it.title, DOCUMENTS) }
    }

    /**
     * The categories unfolded when the screen opens: every one in a catalog of at most [SMALL_CATALOG] templates, none
     * in a longer one, so its first screen shows every category (the documents one first) instead of one long group.
     */
    fun initiallyExpanded(categories: List<RequestCatalogCategory>): Set<String> =
        if (categories.sumOf { it.rows.size } <= SMALL_CATALOG) categories.mapTo(mutableSetOf()) { it.title } else emptySet()

    /** What the screen shows: `Справок пока нет` without a category, else the groups and what [query] finds. */
    fun content(categories: List<RequestCatalogCategory>, query: String, expanded: Set<String>): RequestCatalogContent {
        if (categories.isEmpty()) return RequestCatalogContent.Empty
        val groups = categories.map { category ->
            RequestCatalogGroup(
                key = category.title,
                title = category.title,
                rows = category.rows,
                expanded = category.title in expanded,
                count = UiText.Plural(RequestsPlurals.requests_catalog_count, category.rows.size, listOf(category.rows.size)),
            )
        }
        val words = RequestCatalogMatcher.words(query)
        val results = if (words.isEmpty()) {
            null
        } else {
            categories.flatMap { category -> category.rows.filter { RequestCatalogMatcher.matches(words, it.name, category.title) } }
        }
        return RequestCatalogContent.Shown(groups, results)
    }

    private fun row(entry: RequestCatalogEntry): RequestCatalogRow {
        val alias = entry.v2Alias
        val route = when {
            alias != null -> RequestFormPresenter.websiteV2(alias)
            entry.websiteOnly -> RequestFormPresenter.website(entry.id)
            else -> AppRoutes.RequestForm(entry.id)
        }
        val key = if (alias == null) "v1:${entry.id}" else "v2:$alias"
        return RequestCatalogRow(key, entry.name, entry.category, route, website = entry.websiteOnly)
    }
}

/**
 * The catalog's search: a query matches when each of its words starts a word of the template's name or of its
 * category, in any order (`спр мест` finds `Справка с места учебы`), letter case and `ё` aside. A word is a run of
 * letters and digits, so `ф.063` is `ф` and `063` and `Справка-вызов` is `справка` and `вызов`.
 */
internal object RequestCatalogMatcher {

    /** The words of [text], lowercased, `ё` as `е`. */
    fun words(text: String): List<String> {
        val words = mutableListOf<String>()
        val word = StringBuilder()
        for (char in text.lowercase()) {
            if (char.isLetterOrDigit()) {
                word.append(if (char == 'ё') 'е' else char)
            } else if (word.isNotEmpty()) {
                words += word.toString()
                word.clear()
            }
        }
        if (word.isNotEmpty()) words += word.toString()
        return words
    }

    /** True when every word of [query] (from [words]) starts some word of [texts]; true for a query of no words. */
    fun matches(query: List<String>, vararg texts: String): Boolean {
        val candidates = texts.flatMap(::words)
        return query.all { part -> candidates.any { it.startsWith(part) } }
    }

    /** [a] and [b] are the same words: `Заказ  документов` is `заказ документов`. */
    fun same(a: String, b: String): Boolean = words(a) == words(b)
}
