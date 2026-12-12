package dev.alllexey.itmowidgets.core.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.feature.settings.ui.SettingsPreviewActivity
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The test runner selects Russian. A system app-language change reaches activities and background resources. */
@RunWith(AndroidJUnit4::class)
class AppLocaleTest {
    private val application = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun activityUsesRussianPluralsAndLibraryStrings() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        ActivityScenario.launch(SettingsPreviewActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertRussianPlurals(activity)
                assertEquals(UP_DESCRIPTION, activity.getString(androidx.appcompat.R.string.abc_action_bar_up_description))
            }
        }
    }

    @Test
    fun applicationContextWithAppLocaleUsesRussianPlurals() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        assertRussianPlurals(application.withAppLocale())
        assertEquals(UP_DESCRIPTION, application.withAppLocale().getString(androidx.appcompat.R.string.abc_action_bar_up_description))
    }

    @Test
    fun applicationContextWithAppLocaleStaysRussianAfterTheLastActivityCloses() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        // On API 33+ the process configuration drops the per-app locale when its last activity is destroyed.
        ActivityScenario.launch(SettingsPreviewActivity::class.java).close()
        assertRussianPlurals(application.withAppLocale())
    }

    @Test
    fun englishPluralRulesReachActivityAndBackgroundResources() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        val manager = application.getSystemService(LocaleManager::class.java)
        val original = manager.applicationLocales
        try {
            manager.applicationLocales = LocaleList.forLanguageTags("en-GB")
            ActivityScenario.launch(SettingsPreviewActivity::class.java).use { scenario ->
                scenario.onActivity { assertEnglishPlurals(it) }
            }
            assertEnglishPlurals(application.withAppLocale())
        } finally {
            manager.applicationLocales = original
        }
    }

    private fun assertEnglishPlurals(context: Context) {
        for ((count, expected) in listOf(1 to "1 class", 2 to "2 classes", 21 to "21 classes")) {
            assertEquals(expected, context.resources.getQuantityString(R.plurals.schedule_lesson_count, count, count))
        }
        assertEquals("Sports booking confirmed", context.getString(R.string.notification_sport_success))
    }

    private fun assertRussianPlurals(context: Context) {
        val resources = context.resources
        for ((count, expected) in listOf(1 to "1 пара", 2 to "2 пары", 5 to "5 пар", 21 to "21 пара")) {
            assertEquals(expected, resources.getQuantityString(R.plurals.schedule_lesson_count, count, count))
            assertEquals(
                "Расписание изменилось: $expected",
                resources.getQuantityString(R.plurals.schedule_changes_notification_title, count, count)
            )
        }
        for ((count, expected) in listOf(1 to "Ещё 1 балл", 2 to "Ещё 2 балла", 5 to "Ещё 5 баллов", 21 to "Ещё 21 балл")) {
            assertEquals(expected, resources.getQuantityString(R.plurals.sport_score_remaining_status, count, count))
        }
    }

    private companion object {
        const val UP_DESCRIPTION = "Перейти вверх"
    }
}
