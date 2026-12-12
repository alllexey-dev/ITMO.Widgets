package dev.alllexey.itmowidgets.buildlogic.strings

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * One `<string>` or `<plurals>` entry; [texts] holds the string value or every plural item, [forms] maps each plural
 * quantity to its item. [markup] is true when the value or an item has child elements (`<b>`, `<xliff:g>`).
 */
data class CatalogEntry(
    val key: String,
    val kind: String,
    val texts: List<String>,
    val quantities: Set<String>,
    val attributes: Set<String>,
    val forms: Map<String, String> = emptyMap(),
    val markup: Boolean = false,
) {
    val isPlural: Boolean get() = kind == PLURALS
}

/** A catalog file in Android resource syntax; [path] is the repository-relative path used in messages. */
class CatalogFile(val path: String, val entries: List<CatalogEntry>) {
    val fileName: String get() = path.substringAfterLast('/')
    private val directory get() = path.substringBeforeLast('/', "").substringAfterLast('/')
    val language: String get() = StringCatalogRules.languageOf(directory)
    val sourcePath: String
        get() = when {
            language == SOURCE_LANGUAGE -> path
            path.startsWith("iosApp/Strings/") -> "iosApp/Strings/$fileName"
            else -> path.replace("/$directory/", "/values/")
        }

    companion object {
        fun parse(path: String, file: File): CatalogFile {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            val entries = children(root).filter { it.tagName == STRING || it.tagName == PLURALS }.map { element ->
                val items = if (element.tagName == PLURALS) children(element).filter { it.tagName == "item" } else emptyList()
                CatalogEntry(
                    key = element.getAttribute("name"),
                    kind = element.tagName,
                    texts = if (element.tagName == PLURALS) items.map { it.textContent } else listOf(element.textContent),
                    quantities = items.map { it.getAttribute("quantity") }.toSet(),
                    attributes = (listOf(element) + items).flatMap { attributeNames(it) }.toSet(),
                    forms = items.associate { it.getAttribute("quantity") to it.textContent },
                    markup = (if (element.tagName == PLURALS) items else listOf(element))
                        .any { children(it).isNotEmpty() },
                )
            }
            return CatalogFile(path, entries)
        }

        /** Parses [files] in path order; paths in messages are relative to [root]. */
        fun parseAll(files: Iterable<File>, root: File): List<CatalogFile> =
            files.sortedBy { it.invariantSeparatorsPath }.map { parse(it.relativeTo(root).invariantSeparatorsPath, it) }

        private fun children(element: Element): List<Element> =
            (0 until element.childNodes.length).map { element.childNodes.item(it) }.filterIsInstance<Element>()

        private fun attributeNames(element: Element): List<String> =
            (0 until element.attributes.length).map { element.attributes.item(it).nodeName }
    }
}

/**
 * The `checkStringCatalog` rules (ADR 0028, report 95 "Tooling"). Each rule returns one message per violation;
 * an empty list means the catalog passes. [AppleExport.staleOutputs] adds the freshness of the committed Apple files.
 */
object StringCatalogRules {

    /** Placeholders are `%N$s`/`%N$d`: CMP, Android and the Apple export agree only on positional arguments. */
    fun positionalPlaceholders(files: List<CatalogFile>): List<String> = files.flatMap { file ->
        file.entries.flatMap { entry ->
            entry.texts.flatMap { text -> nonPositional(text) }.distinct()
                .map { "${file.path}: ${entry.key} has the placeholder '$it'; use %1\$s, %1\$d or %%" }
        }
    }

    /** A missing plural form silently falls back to `other`. */
    fun completePlurals(files: List<CatalogFile>): List<String> = files.flatMap { file ->
        val required = QUANTITIES[file.language] ?: return@flatMap listOf("Unsupported catalog language: ${file.path}")
        file.entries.filter { it.kind == PLURALS }.mapNotNull { entry ->
            val missing = required - entry.quantities
            if (missing.isEmpty()) null else "${file.path}: ${entry.key} lacks the plural forms ${missing.sorted()}"
        }
    }

    /** CMP allows a key once per module only; Android `R` and the flat Apple tables need it once overall. */
    fun uniqueKeys(files: List<CatalogFile>): List<String> =
        files.groupBy { it.language }.values.flatMap { localized ->
            localized.flatMap { file -> file.entries.map { it.key to file.path } }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.size > 1 }
                .toSortedMap()
                .map { (key, paths) -> "$key is defined ${paths.size} times: ${paths.joinToString()}" }
        }

    /**
     * Each translation keeps the source's kinds and format arguments. A [requiredLanguages] language covers every
     * source file and key; an optional one ([OPTIONAL_LANGUAGES]) may leave keys out, and they show in Russian.
     */
    fun translations(files: List<CatalogFile>, requiredLanguages: Set<String>): List<String> {
        val source = files.filter { it.language == SOURCE_LANGUAGE }.associateBy { it.path }
        val translations = files.filter { it.language != SOURCE_LANGUAGE }
        val available = translations.groupBy({ it.sourcePath }, { it.language })
        val missing = source.keys.flatMap { path ->
            (requiredLanguages - available[path].orEmpty().toSet()).map { "$path is missing its $it translation" }
        }
        return missing + translations.flatMap { file ->
            val original = source[file.sourcePath] ?: return@flatMap listOf("${file.path} has no source ${file.sourcePath}")
            translationErrors(original, file, partial = file.language in OPTIONAL_LANGUAGES)
        }
    }

    private fun translationErrors(original: CatalogFile, translation: CatalogFile, partial: Boolean): List<String> = buildList {
        val source = original.entries.associateBy { it.key }
        val translated = translation.entries.associateBy { it.key }
        if (!partial) (source.keys - translated.keys).forEach { add("${translation.path}: missing $it") }
        (translated.keys - source.keys).forEach { add("${translation.path}: unexpected $it") }
        (source.keys intersect translated.keys).forEach { key ->
            val before = source.getValue(key)
            val after = translated.getValue(key)
            if (before.kind != after.kind || before.arguments() != after.arguments() ||
                before.namedArguments() != after.namedArguments()
            ) {
                add("${translation.path}: $key must keep the source kind and format arguments")
            }
        }
    }

    private fun CatalogEntry.arguments(): Set<Pair<String, String>> =
        texts.flatMap { text ->
            FORMAT_TOKEN.findAll(text).filter { it.value != "%%" }
                .map { it.groupValues[1] to it.groupValues[2] }.toList()
        }.toSet()

    private fun CatalogEntry.namedArguments(): Set<String> =
        texts.flatMap { text -> NAMED_ARGUMENT.findAll(text).map { it.value }.toList() }.toSet()

    /** Every catalog entry is a text resource; URLs and configuration stay in code. */
    fun noTranslatable(files: List<CatalogFile>): List<String> = files.flatMap { file ->
        file.entries.filter { TRANSLATABLE in it.attributes }.map { "${file.path}: ${it.key} has translatable" }
    }

    /**
     * Frozen keys reach system surfaces and APNs `loc-key`s of installed versions: the list is sorted, unique and
     * every key stays in a `strings_platform.xml`.
     */
    fun frozenKeys(files: List<CatalogFile>, frozen: List<String>): List<String> {
        val order = if (frozen != frozen.distinct().sorted()) listOf("$FROZEN_KEYS is not sorted and unique") else emptyList()
        val platformKeys = files.filter { it.fileName == PLATFORM_FILE && it.language == SOURCE_LANGUAGE }
            .flatMap { file -> file.entries.map { it.key } }.toSet()
        return order + frozen.distinct().filter { it !in platformKeys }
            .map { "frozen key $it is missing from every $PLATFORM_FILE" }
    }

    /** URLs are configuration, not copy; the bare `https://` of a hint carries no host and passes. */
    fun noUrls(files: List<CatalogFile>): List<String> = files.flatMap { file ->
        file.entries.filter { entry -> entry.texts.any { URL.containsMatchIn(it) } }
            .map { "${file.path}: ${it.key} holds a URL; move it to a constant" }
    }

    fun check(files: List<CatalogFile>, frozen: List<String>, requiredLanguages: Set<String> = emptySet()): List<String> =
        positionalPlaceholders(files) + completePlurals(files) + uniqueKeys(files) + noTranslatable(files) +
            frozenKeys(files, frozen) + noUrls(files) + translations(files, requiredLanguages)

    private fun nonPositional(text: String): List<String> {
        val found = mutableListOf<String>()
        var index = text.indexOf('%')
        while (index >= 0) {
            if (text.startsWith("%%", index)) {
                index = text.indexOf('%', index + 2)
                continue
            }
            val positional = POSITIONAL.matchAt(text, index)
            if (positional == null) found += text.substring(index, minOf(text.length, index + 3)).trimEnd()
            index = text.indexOf('%', positional?.range?.last?.plus(1) ?: (index + 1))
        }
        return found
    }

    const val PLATFORM_FILE = "strings_platform.xml"
    const val FROZEN_KEYS = "scripts/strings-frozen-keys.txt"
    private const val TRANSLATABLE = "translatable"
    private val RUSSIAN_QUANTITIES = setOf("one", "few", "many", "other")
    private val QUANTITIES = mapOf(
        SOURCE_LANGUAGE to RUSSIAN_QUANTITIES,
        "en" to setOf("one", "other"),
        PREREFORM_RUSSIAN to RUSSIAN_QUANTITIES,
    )
    /** Languages every source key needs. */
    val REQUIRED_LANGUAGES: Set<String> = setOf("en")
    /** Partial languages: a missing key falls back to the Russian source. */
    val OPTIONAL_LANGUAGES: Set<String> = setOf(PREREFORM_RUSSIAN)
    val TRANSLATION_LANGUAGES: Set<String> = QUANTITIES.keys - SOURCE_LANGUAGE

    /** `values` -> `ru`, `values-en` -> `en`, `values-b+ru+Cyrs` -> `ru-Cyrs`. */
    fun languageOf(directory: String): String {
        val qualifier = directory.removePrefix("values-").takeIf { it != directory } ?: return SOURCE_LANGUAGE
        return if (qualifier.startsWith("b+")) qualifier.removePrefix("b+").replace('+', '-') else qualifier
    }

    /** The resource directory of [language]: `en` -> `values-en`, `ru-Cyrs` -> `values-b+ru+Cyrs`. */
    fun directoryOf(language: String): String = when {
        language == SOURCE_LANGUAGE -> "values"
        '-' in language -> "values-b+" + language.replace('-', '+')
        else -> "values-$language"
    }
    private val POSITIONAL = Regex("""%[1-9]\d*\$[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")
    private val FORMAT_TOKEN = Regex("""%%|%([1-9]\d*)\$[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z])""")
    private val NAMED_ARGUMENT = Regex("""\$\{[A-Za-z][A-Za-z0-9]*}""")
    private val URL = Regex("""\b[A-Za-z][A-Za-z0-9+.-]*://[^\s/<"']""")
}

internal const val SOURCE_LANGUAGE = "ru"
/** Russian in the orthography before 1918 with archaic words, a playful optional language (ADR 0043). */
internal const val PREREFORM_RUSSIAN = "ru-Cyrs"
private const val STRING = "string"
private const val PLURALS = "plurals"
