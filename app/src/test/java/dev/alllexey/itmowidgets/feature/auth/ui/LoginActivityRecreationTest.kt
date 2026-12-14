package dev.alllexey.itmowidgets.feature.auth.ui

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.os.Parcel
import dev.alllexey.itmowidgets.core.connections.SignInLabel
import dev.alllexey.itmowidgets.core.platform.AppBuild
import dev.alllexey.itmowidgets.core.session.SessionState
import dev.alllexey.itmowidgets.core.testing.FakeSessionRepository
import dev.alllexey.itmowidgets.di.bridge.StopKoinRule
import dev.alllexey.itmowidgets.feature.auth.domain.ItmoAuthUrlPolicy
import dev.alllexey.itmowidgets.feature.auth.presentation.InteractiveLoginViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * The ITMO.ID page across a recreation (a fold or unfold, a resize): the recreated activity reloads the page the user
 * was on instead of showing an empty browser, and a fresh start or a state from another process loads a clean
 * sign-in page. The WebView is Robolectric's shadow: it keeps the back-forward list, not a page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LoginActivityRecreationTest {

    @get:Rule
    val stopKoin = StopKoinRule()

    @Before
    fun startGraph() {
        startKoin {
            modules(
                module {
                    viewModel { InteractiveLoginViewModel(FakeSessionRepository(SessionState.SignedOut)) }
                    single<SignInLabel> { BrowserLike }
                    single { AppBuild("2.4.0", "1", "github") }
                },
            )
        }
    }

    @Test
    fun `a fresh start loads the sign-in page`() {
        val controller = start()

        assertEquals(ItmoAuthUrlPolicy.LOGIN_URL, browserUrl(controller))
    }

    @Test
    fun `a recreation reloads the page the user was on`() {
        val first = start()
        onPasswordPage(first)

        val controller = recreate(first)

        assertEquals(PASSWORD_PAGE, browserUrl(controller))
        // Restored, not a clean sign-in: that would wipe the history and the cookies of the half-finished one.
        assertFalse(shadowOf(controller.get().browser).wasClearHistoryCalled())
    }

    @Test
    fun `a state saved by another process starts a clean sign-in`() {
        val first = start()
        onPasswordPage(first)
        val saved = savedState(first)
        // As after process death: the session cookies of that sign-in are gone with the process.
        saved.getBundle(STATE_KEY)!!.putString(PROCESS_KEY, "an earlier process")

        val controller = Robolectric.buildActivity(LoginActivity::class.java).setup(saved)
        idle()

        assertEquals(ItmoAuthUrlPolicy.LOGIN_URL, browserUrl(controller))
    }

    /** The user went on to the password page; the shadow keeps no history of its own, so it is entered by hand. */
    private fun onPasswordPage(controller: ActivityController<LoginActivity>) {
        val browser = checkNotNull(controller.get().browser) { "no browser" }
        shadowOf(browser).pushEntryToHistory(PASSWORD_PAGE)
        browser.loadUrl(PASSWORD_PAGE)
        idle()
    }

    /**
     * The activity destroyed and created again from its saved state, as a fold does. Not `ActivityController.recreate`:
     * the shadow WebView saves its live history list, which the destroyed browser then clears, where a real WebView
     * writes a copy; the parcelled state is that copy.
     */
    private fun recreate(controller: ActivityController<LoginActivity>): ActivityController<LoginActivity> {
        val saved = savedState(controller)
        controller.pause().stop().destroy()
        return Robolectric.buildActivity(LoginActivity::class.java).setup(saved).also { idle() }
    }

    private fun savedState(controller: ActivityController<LoginActivity>): Bundle {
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

    private fun start(): ActivityController<LoginActivity> =
        Robolectric.buildActivity(LoginActivity::class.java).setup().also { idle() }

    private fun browserUrl(controller: ActivityController<LoginActivity>): String? {
        val browser = checkNotNull(controller.get().browser) { "no browser" }
        return browser.url ?: shadowOf(browser).lastLoadedUrl
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private object BrowserLike : SignInLabel {
        override fun observeBrowserLike(): Flow<Boolean> = flowOf(true)
        override suspend fun isBrowserLike(): Boolean = true
        override suspend fun setBrowserLike(browserLike: Boolean) = Unit
    }

    private companion object {
        /** A later page of the sign-in, as Keycloak names its steps; nothing here talks to id.itmo.ru. */
        const val STATE_KEY = "sign_in_web_view"
        const val PROCESS_KEY = "sign_in_web_view_process"
        const val PASSWORD_PAGE = "https://id.itmo.ru/auth/realms/itmo/login-actions/authenticate?execution=e1&tab_id=t1"
    }
}
