package dev.alllexey.itmowidgets.core.ui

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The settings language dialog stores any catalog language, pre-reform Russian included, as the per-app locale. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppLanguagePickTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(LocaleManager::class.java)

    @Test
    fun `each language is stored and read back`() {
        for (language in AppLanguage.entries) {
            AppLocale.pick(context, language)
            assertEquals(language.tag, manager.applicationLocales.toLanguageTags())
            assertEquals(language, AppLocale.picked(context))
        }
    }

    @Test
    fun `no pick follows the system`() {
        AppLocale.pick(context, AppLanguage.ENGLISH)
        AppLocale.pick(context, null)
        assertEquals("", manager.applicationLocales.toLanguageTags())
        assertEquals(null, AppLocale.picked(context))
    }

    @Test
    fun `a region from the system list still reads as its language`() {
        manager.applicationLocales = LocaleList.forLanguageTags("ru-RU")
        assertEquals(AppLanguage.RUSSIAN, AppLocale.picked(context))
    }
}
