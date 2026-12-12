package dev.alllexey.itmowidgets.core.ui

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppLocaleResetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(LocaleManager::class.java)

    @Test
    fun `the Russian forced by earlier versions is cleared once`() {
        manager.applicationLocales = LocaleList.forLanguageTags("ru")
        AppLocale.resetForcedRussian(context)
        assertEquals("", manager.applicationLocales.toLanguageTags())

        manager.applicationLocales = LocaleList.forLanguageTags("ru")
        AppLocale.resetForcedRussian(context)
        assertEquals("ru", manager.applicationLocales.toLanguageTags())
    }

    @Test
    fun `another language stays selected`() {
        manager.applicationLocales = LocaleList.forLanguageTags("en")
        AppLocale.resetForcedRussian(context)
        assertEquals("en", manager.applicationLocales.toLanguageTags())
        assertEquals(true, File(context.noBackupFilesDir, AppLocale.RESET_MARKER).exists())
    }
}
