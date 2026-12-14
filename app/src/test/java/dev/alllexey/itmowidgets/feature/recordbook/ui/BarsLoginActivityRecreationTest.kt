package dev.alllexey.itmowidgets.feature.recordbook.ui

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.os.Parcel
import android.webkit.WebView
import androidx.lifecycle.SavedStateHandle
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.result.AppResult
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.recordbook.domain.BarsSessionRepository
import dev.alllexey.itmowidgets.feature.recordbook.presentation.BarsLoginViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * The BARS sign-in across a recreation (a fold or unfold): it used to start over at the sign-in page; now the
 * recreated activity reloads the page the user was on. The WebView is Robolectric's shadow, as in
 * `LoginActivityRecreationTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BarsLoginActivityRecreationTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    @Before
    fun startGraph() {
        startKoin {
            modules(module { viewModel { BarsLoginViewModel(SyntheticBars, get<SavedStateHandle>()) } })
        }
    }

    @Test
    fun `a fresh start loads the sign-in page`() {
        val controller = start()

        assertTrue(url(controller).orEmpty().startsWith(SyntheticBars.LOGIN))
    }

    @Test
    fun `a recreation reloads the page the user was on`() {
        val first = start()
        val browser = browser(first)
        // The shadow keeps no history of its own: the page is entered as a real WebView lists it.
        shadowOf(browser).pushEntryToHistory(PASSWORD_PAGE)
        browser.loadUrl(PASSWORD_PAGE)
        idle()

        val saved = savedState(first)
        first.pause().stop().destroy()
        val controller = Robolectric.buildActivity(BarsLoginActivity::class.java).setup(saved).also { idle() }

        assertEquals(PASSWORD_PAGE, url(controller))
    }

    private fun start(): ActivityController<BarsLoginActivity> =
        Robolectric.buildActivity(BarsLoginActivity::class.java).setup().also { idle() }

    private fun browser(controller: ActivityController<BarsLoginActivity>): WebView =
        controller.get().findViewById(R.id.login_web_view)

    private fun url(controller: ActivityController<BarsLoginActivity>): String? {
        val browser = browser(controller)
        return browser.url ?: shadowOf(browser).lastLoadedUrl
    }

    /** Parcelled, as the system may: the shadow saves its live history list, which the destroyed browser clears. */
    private fun savedState(controller: ActivityController<BarsLoginActivity>): Bundle {
        val live = Bundle().also(controller::saveInstanceState)
        val parcel = Parcel.obtain()
        try {
            live.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            return Bundle.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private object SyntheticBars : BarsSessionRepository {
        const val LOGIN = "https://bars.example/login"

        override fun loginUrl(state: String): String = "$LOGIN?state=$state"

        override fun isCallback(url: String): Boolean = url.startsWith("https://bars.example/callback")

        override suspend fun completeLogin(callbackUrl: String, expectedState: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private companion object {
        /** A later page of the sign-in; nothing here talks to a real host. */
        const val PASSWORD_PAGE = "https://id.example/auth/realms/itmo/login-actions/authenticate?execution=e1"
    }
}
