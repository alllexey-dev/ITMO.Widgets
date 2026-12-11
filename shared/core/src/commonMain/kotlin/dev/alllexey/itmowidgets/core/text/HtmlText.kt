package dev.alllexey.itmowidgets.core.text

/**
 * The text of an HTML element that holds no tags, as the pages the app reads on the device give a value (a login, a
 * password): character references decoded, outer spaces trimmed. An unknown reference stays as it is written.
 */
fun htmlText(raw: String): String = ENTITY.replace(raw) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(16)?.let(::codePoint)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
        else -> NAMED[name]
    } ?: match.value
}.trim()

private fun codePoint(code: Int): String? = code.takeIf { it in 1..0xFFFF }?.toChar()?.toString()

private val ENTITY = Regex("""&(#x?[0-9a-fA-F]+|[a-z]+);""")
private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")
