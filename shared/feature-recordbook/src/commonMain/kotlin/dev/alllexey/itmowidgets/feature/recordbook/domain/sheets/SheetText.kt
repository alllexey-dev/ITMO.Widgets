package dev.alllexey.itmowidgets.feature.recordbook.domain.sheets

/** One normalisation for every cell, name and header match in a sheet. */
object SheetText {
    // JVM \s alone misses narrow non-breaking and thin spaces. Match the
    // agent's Unicode whitespace before comparing or fingerprinting a header.
    private val SPACES = Regex("""[\s\p{Z}\u0085]+""")
    private val SEPARATORS = Regex("""[^\p{L}\p{N}Σ∑]+""")

    /** Case, `ё`, non-breaking and repeated spaces; «Тестов Т. Т.» and «Тестов Т.Т.» are the same text. */
    fun normalize(text: String): String = compact(text)
        .lowercase()
        .replace('ё', 'е')
        .replace(". ", ".")

    /** The words of [text] after [normalize]; `σ` and `∑` count as words. */
    fun tokens(text: String): List<String> = normalize(text).split(SEPARATORS).filter { it.isNotEmpty() }

    /** [text] on one line with single spaces, as a header or a value is shown. */
    fun compact(text: String): String = text.replace(SPACES, " ").trim()
}
