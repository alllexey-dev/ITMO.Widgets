package dev.alllexey.itmowidgets.core.text

import kotlin.concurrent.Volatile

/** The language of the app bundle, also used to format shared presentation values. */
enum class AppLanguage(val tag: String, val decimalSeparator: String, val groupingSeparator: String) {
    RUSSIAN("ru", ",", "\u00A0"),
    ENGLISH("en", ".", ",");

    companion object {
        /** Read when text is formatted; Android recreates its screens on a change (`LocalizedActivity`). */
        @Volatile
        var current: AppLanguage = RUSSIAN
            private set

        fun select(tag: String) {
            current = matching(tag) ?: RUSSIAN
        }

        fun matching(tag: String): AppLanguage? =
            entries.firstOrNull { it.tag.equals(tag.substringBefore('-').substringBefore('_'), ignoreCase = true) }
    }
}
