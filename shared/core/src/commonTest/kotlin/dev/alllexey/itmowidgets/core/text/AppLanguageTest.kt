package dev.alllexey.itmowidgets.core.text

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.format
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    private val selected = AppLanguage.current

    @AfterTest
    fun restore() = AppLanguage.select(selected.tag)

    @Test
    fun tagsAndAppleLocalizationsSelectTheirLanguage() {
        assertEquals(AppLanguage.RUSSIAN, AppLanguage.matching("ru-RU"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.matching("en_GB"))
        assertEquals(AppLanguage.PRE_REFORM_RUSSIAN, AppLanguage.matching("ru-Cyrs"))
        assertEquals(AppLanguage.PRE_REFORM_RUSSIAN, AppLanguage.matching("ru-Cyrs-RU"))
        assertEquals(AppLanguage.PRE_REFORM_RUSSIAN, AppLanguage.matching("ru_Cyrs"))
        assertEquals(null, AppLanguage.matching("de"))
    }

    @Test
    fun preReformRussianTellsBackendPlainRussian() {
        assertEquals("ru", AppLanguage.PRE_REFORM_RUSSIAN.backendTag)
        assertEquals("en", AppLanguage.ENGLISH.backendTag)
    }

    @Test
    fun preReformDatesUseTheOldOrthography() {
        AppLanguage.select("ru-Cyrs")
        assertEquals("понедѣльникъ, 1 сентября", LocalDate(2025, 9, 1).format(DateTexts.WEEKDAY_DAY_MONTH))
        assertEquals("1 іюня 2026 г.", LocalDate(2026, 6, 1).format(DateTexts.LOCALIZED_LONG_DATE))
        assertEquals("апрѣль", DateTexts.standaloneMonth(Month.APRIL))
    }
}
