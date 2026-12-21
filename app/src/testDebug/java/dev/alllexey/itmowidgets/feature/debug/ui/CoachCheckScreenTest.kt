package dev.alllexey.itmowidgets.feature.debug.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.text.AppLanguage
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.feature.debug.domain.BookingVerdict
import dev.alllexey.itmowidgets.feature.debug.domain.CoachBookingCheck
import dev.alllexey.itmowidgets.feature.debug.presentation.CoachCheckViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = PreviewHostApplication::class, qualifiers = "ru-rRU-w412dp-h812dp-xhdpi")
class CoachCheckScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val language = AppLanguage.current

    @After
    fun restore() = AppLanguage.select(language.tag)

    @Test
    fun signedBooking() = checkResult(BookingVerdict.Confirmed, R.string.coach_check_confirmed_note)

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h720dp-night-xhdpi")
    fun unconfirmed() = checkResult(BookingVerdict.Unconfirmed, R.string.coach_check_no_match_note)

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h640dp-xhdpi")
    fun failed() = checkResult(BookingVerdict.Failed, R.string.coach_check_failed_note)

    @Test
    fun timedOut() = checkResult(BookingVerdict.TimedOut, R.string.coach_check_timeout_note)

    @Test
    fun cancelAndLeave() {
        var calls = 0
        val answer = CompletableDeferred<BookingVerdict>()
        val vm = CoachCheckViewModel(LocalDate(2026, 10, 5), CoachBookingCheck { _, _ ->
            calls++
            answer.await()
        })
        compose.setContent { ItmoPreview { CoachCheckScreen(vm) {} } }
        fun text(id: Int) = compose.onNodeWithText(compose.activity.getString(id))
        text(R.string.coach_check_day).performClick()
        text(android.R.string.cancel).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("200002")
        text(R.string.coach_check_submit).performClick()
        text(R.string.coach_check_running).assertIsDisplayed()
        text(android.R.string.cancel).performClick()
        text(R.string.coach_check_submit).assertIsDisplayed().performClick()
        text(R.string.coach_check_running).assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        answer.complete(BookingVerdict.Confirmed)
        compose.waitForIdle()
        assertEquals(2, calls)
        assertFalse(vm.uiState.value.checking)
        assertNull(vm.uiState.value.verdict)
    }

    private fun checkResult(verdict: BookingVerdict, note: Int) {
        AppLanguage.select(compose.activity.resources.configuration.locales[0].toLanguageTag())
        var calls = 0
        val timer = TestTimeSource()
        val answer = CompletableDeferred<BookingVerdict>()
        val vm = CoachCheckViewModel(LocalDate(2026, 10, 5), CoachBookingCheck { day, coach ->
            assertEquals(200002L, coach)
            assertEquals(LocalDate(2026, 10, 4), day)
            calls++
            answer.await()
        }, timer)
        compose.setContent { ItmoPreview { CoachCheckScreen(vm) {} } }
        val submit = compose.onNodeWithText(compose.activity.getString(R.string.coach_check_submit))
        submit.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("200002")
        submit.performScrollTo()
        assertEquals(0, calls)
        compose.onNodeWithText(compose.activity.getString(R.string.coach_check_disclosure)).assertIsDisplayed()
        submit.performClick()
        compose.waitForIdle()
        assertEquals(1, calls)
        timer += 1161.milliseconds
        answer.complete(verdict)
        compose.waitForIdle()
        assertEquals(verdict, vm.uiState.value.verdict)
        compose.onNodeWithText(compose.activity.getString(note)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.coach_check_elapsed, 1161L)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.coach_check_reset)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, calls)
    }
}
