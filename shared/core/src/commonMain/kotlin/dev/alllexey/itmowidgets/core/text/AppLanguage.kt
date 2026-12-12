package dev.alllexey.itmowidgets.core.text

import kotlin.concurrent.Volatile

/**
 * The language of the app bundle, also used to format shared presentation values. [tag] is the catalog's language;
 * [backendTag] is what Backend gets as `Accept-Language`, where pre-reform Russian is plain Russian (ADR 0043).
 */
enum class AppLanguage(
    val tag: String,
    val decimalSeparator: String,
    val groupingSeparator: String,
    val backendTag: String = tag,
) {
    RUSSIAN("ru", ",", "\u00A0"),
    ENGLISH("en", ".", ","),
    PRE_REFORM_RUSSIAN("ru-Cyrs", ",", "\u00A0", backendTag = "ru");

    companion object {
        /** Read when text is formatted; Android recreates its screens on a change (`LocalizedActivity`). */
        @Volatile
        var current: AppLanguage = RUSSIAN
            private set

        fun select(tag: String) {
            current = matching(tag) ?: RUSSIAN
        }

        /** A BCP 47 tag or an Apple localization: `ru-Cyrs`, `ru-Cyrs-RU` and `ru_Cyrs` are pre-reform Russian. */
        fun matching(tag: String): AppLanguage? {
            val subtags = tag.split('-', '_')
            val language = subtags.first()
            if (language.equals("ru", ignoreCase = true) && subtags.drop(1).any { it.equals("Cyrs", ignoreCase = true) }) {
                return PRE_REFORM_RUSSIAN
            }
            return entries.firstOrNull { it.tag.equals(language, ignoreCase = true) }
        }
    }
}
