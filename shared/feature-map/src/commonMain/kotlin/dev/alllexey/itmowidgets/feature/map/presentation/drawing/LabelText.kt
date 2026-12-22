package dev.alllexey.itmowidgets.feature.map.presentation.drawing

/** Texts on the plan. */
internal object LabelText {
    private val NUMBER = Regex("""\d\S{0,12}(\s*\(.*\))?""")
    private val CORRIDOR = Regex("""(коридор.*|-?\d+ этаж)""", RegexOption.IGNORE_CASE)
    private val MARK = Regex("""\s*\((присв|усл)\)\s*$""")

    fun isNumber(text: String): Boolean = NUMBER.matches(text.trim())

    /** `Коридор`, `1 этаж`: no place of its own. */
    fun isCorridor(text: String): Boolean = isNumber(text) || CORRIDOR.matches(text.trim())

    /** Without the service marks of ITMO's rooms and without letters the bundled glyphs have no picture of. */
    fun clean(text: String): String = text.replace(MARK, "").filter(::isDrawn).trim()

    /** `map_glyphs`: Latin, Cyrillic, the dashes and quotes, the number sign. */
    private fun isDrawn(char: Char): Boolean = char.code.let { it in 0x20..0xFF || it in 0x400..0x4FF || it in 0x2000..0x20FF || it in 0x2100..0x21FF }

    /** The size of a name at a scale (points per metre), as `CampusMapStyle` grows it. */
    fun size(pointsPerMetre: Double): Double = (11 + pointsPerMetre / 9).coerceIn(11.0, 15.0)

    /** Breaks [text] at spaces into lines of about [length] letters. */
    fun wrap(text: String, length: Int): String {
        if (text.length <= length) return text
        val lines = mutableListOf(StringBuilder())
        for (word in text.split(' ').filter(String::isNotEmpty)) {
            val line = lines.last()
            when {
                line.isEmpty() -> line.append(word)
                line.length + 1 + word.length <= length -> line.append(' ').append(word)
                else -> lines += StringBuilder(word)
            }
        }
        return lines.joinToString("\n")
    }
}
