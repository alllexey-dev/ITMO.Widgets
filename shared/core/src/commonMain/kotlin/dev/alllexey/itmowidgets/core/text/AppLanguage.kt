package dev.alllexey.itmowidgets.core.text

import kotlinx.coroutines.flow.MutableStateFlow

/** The language of the app bundle, also used to format shared presentation values. */
enum class AppLanguage(val tag: String, val decimalSeparator: String, val groupingSeparator: String) {
    RUSSIAN("ru", ",", "\u00A0"),
    ENGLISH("en", ".", ",");

    companion object {
        private val selected = MutableStateFlow(RUSSIAN)

        val current: AppLanguage
            get() = selected.value

        fun select(tag: String) {
            selected.value = matching(tag) ?: RUSSIAN
        }

        fun matching(tag: String): AppLanguage? =
            entries.firstOrNull { it.tag.equals(tag.substringBefore('-').substringBefore('_'), ignoreCase = true) }
    }
}
