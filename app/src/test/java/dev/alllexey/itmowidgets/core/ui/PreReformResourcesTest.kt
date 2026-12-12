package dev.alllexey.itmowidgets.core.ui

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import dev.alllexey.itmowidgets.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** Widgets and notifications read Android resources: pre-reform Russian has its own, plain Russian never gets them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PreReformResourcesTest {
    private val application = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `each Russian resolves its own text and pre-reform falls back for a key it lacks`() {
        val russian = localized("ru")
        val preReform = localized("ru-Cyrs")

        assertEquals("Пропуск", russian.getString(R.string.title_qr))
        assertEquals("Подорожная", preReform.getString(R.string.title_qr))
        assertEquals("5 пар", russian.resources.getQuantityString(R.plurals.schedule_lesson_count, 5, 5))
        assertEquals("5 паръ", preReform.resources.getQuantityString(R.plurals.schedule_lesson_count, 5, 5))
        assertEquals("Время", preReform.getString(R.string.schedule_change_field_time))
    }

    private fun localized(tag: String): Context =
        application.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) })
}
