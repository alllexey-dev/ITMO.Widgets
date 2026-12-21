package dev.alllexey.itmowidgets.feature.requests.domain

/**
 * Changes to enrollment are filed on My ITMO itself. A template can have a neutral name
 * (a questionnaire under transfers), so its live catalog category matters even on a restored route.
 * The detailed form can have a more specific name than the catalog. Check both.
 */
internal object EnrollmentChanges {
    private val separators = Regex("[^а-яa-z0-9]+")

    fun matches(name: String, category: String = ""): Boolean =
        status(name.words()) || status(category.words())

    private fun String.words() = lowercase().replace('ё', 'е').replace(separators, " ").trim()

    private fun status(text: String): Boolean {
        val words = text.split(' ')
        if (words.any { it.startsWith("отчисл") || it == "expulsion" }) return true
        if (words.any { it.startsWith("академическ") } && words.any { it.startsWith("отпуск") }) return true
        if ("academic leave" in text || "leave of absence" in text || "по уходу за ребенком" in text) return true
        if (text in statusCategories) return true
        val transfer = words.any { it.startsWith("перевод") || it == "transfer" || it == "transfers" }
        val reinstatement = words.any { it.startsWith("восстановл") || it == "reinstatement" }
        if (transfer && reinstatement) return true
        return (transfer || reinstatement) &&
            words.any { word -> studyTerms.any { word.startsWith(it) } }
    }

    private val statusCategories = setOf("перевод", "переводы", "восстановление", "восстановления", "transfers", "reinstatement")
    private val studyTerms = listOf(
        "обучен", "образоват", "программ", "факультет", "университет", "вуз", "курс",
        "бюджет", "платн", "направлен", "студент", "итмо", "reinstatement", "study", "university", "program", "student",
    )
}
