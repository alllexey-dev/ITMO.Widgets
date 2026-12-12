package dev.alllexey.itmowidgets.core.ui

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.alllexey.itmowidgets.core.text.AppLanguage
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "ru")
class LocalizedActivityTest {
    private val language = AppLanguage.current

    @After
    fun restoreLanguage() = AppLanguage.select(language.tag)

    @Test
    fun `a recreation in the same language keeps the ViewModels`() {
        val controller = Robolectric.buildActivity(TestActivity::class.java).setup()
        val before = controller.get().model()

        controller.recreate()

        assertSame(before, controller.get().model())
    }

    @Test
    fun `a language change starts the ViewModels afresh`() {
        val controller = Robolectric.buildActivity(TestActivity::class.java).setup()
        val before = controller.get().model()

        // Saved in English; the recreated activity applies the device's Russian in attachBaseContext.
        AppLanguage.select(AppLanguage.ENGLISH.tag)
        controller.recreate()

        assertNotSame(before, controller.get().model())
    }

    class Model : ViewModel()

    class TestActivity : LocalizedActivity() {
        fun model(): Model = ViewModelProvider(this)[Model::class.java]

        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat)
            super.onCreate(savedInstanceState)
        }
    }
}
