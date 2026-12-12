package dev.alllexey.itmowidgets.core.ui

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.LocaleManagerCompat
import dev.alllexey.itmowidgets.core.text.AppLanguage
import java.io.File
import java.util.Locale

object AppLocale {
    fun selected(context: Context): Locale {
        val app = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        } else {
            ""
        }
        val system = LocaleManagerCompat.getSystemLocales(context).toLanguageTags()
        return match(app, system)
    }

    internal fun match(appTags: String, systemTags: String): Locale =
        sequenceOf(appTags, systemTags).flatMap { it.splitToSequence(',') }
            .filter { AppLanguage.matching(it) != null }
            .firstOrNull()
            ?.let(Locale::forLanguageTag)
            ?: Locale.forLanguageTag(AppLanguage.RUSSIAN.tag)

    /**
     * Versions before English stored Russian as every install's app language on API 33+. It is cleared once, so an
     * upgraded install follows the device language until the user picks one. The marker keeps a later choice.
     */
    fun resetForcedRussian(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val marker = File(context.noBackupFilesDir, RESET_MARKER)
        if (marker.exists()) return
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.toLanguageTags() == AppLanguage.RUSSIAN.tag) {
            manager.applicationLocales = LocaleList.getEmptyLocaleList()
        }
        marker.createNewFile()
    }

    /** The language picked for the app on API 33+; null when it follows the system or the API is older. */
    fun picked(context: Context): AppLanguage? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val tags = context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        return tags.takeIf { it.isNotEmpty() }?.let { AppLanguage.matching(it.substringBefore(',')) }
    }

    /** Stores [language] as the per-app locale on API 33+, null to follow the system; the activities recreate. */
    fun pick(context: Context, language: AppLanguage?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            language?.let { LocaleList.forLanguageTags(it.tag) } ?: LocaleList.getEmptyLocaleList()
    }

    fun apply(context: Context) {
        val locale = selected(context)
        AppLanguage.select(locale.toLanguageTag())
        // Compose's resource environment reads the Java default locale, including in suspend calls.
        if (Locale.getDefault() != locale) LocaleList.setDefault(LocaleList(locale))
    }

    internal const val RESET_MARKER = "app-language-reset"
}

/** Widgets, notifications and tiles can resolve resources without an activity context. */
fun Context.withAppLocale(): Context {
    val locale = AppLocale.selected(this)
    val current = resources.configuration
    if (current.locales[0] == locale) return this
    return createConfigurationContext(Configuration().apply { setLocale(locale) })
}

/** Keep AppCompat's theme handling and use the same language as the app's non-activity surfaces. */
abstract class LocalizedActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        AppLocale.apply(newBase)
        super.attachBaseContext(newBase.withAppLocale())
    }

    /** ViewModels outlive the recreation a language change causes and hold text formatted in the old language. */
    override fun onCreate(savedInstanceState: Bundle?) {
        val language = savedInstanceState?.getString(LANGUAGE_STATE)
        if (language != null && language != AppLanguage.current.tag) viewModelStore.clear()
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(LANGUAGE_STATE, AppLanguage.current.tag)
    }

    private companion object {
        const val LANGUAGE_STATE = "app_language"
    }
}
