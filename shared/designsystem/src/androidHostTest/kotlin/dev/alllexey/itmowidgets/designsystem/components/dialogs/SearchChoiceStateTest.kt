package dev.alllexey.itmowidgets.designsystem.components.dialogs

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchChoiceStateTest {
    @get:Rule val compose = createComposeRule()

    @Test fun ordinaryFiltersKeepTheirDraft() = checkRestoration(saveSelection = true)

    @Test fun personalChoicesStayInMemoryOnly() = checkRestoration(saveSelection = false)

    private fun checkRestoration(saveSelection: Boolean) {
        val restore = StateRestorationTester(compose)
        var confirmed: List<String>? = null
        restore.setContent {
            ItmoTheme {
                SearchChoiceDialogSurface(
                    title = "Choose",
                    query = "",
                    onQueryChange = {},
                    searchPlaceholder = "Find",
                    clearLabel = "Clear",
                    content = SearchChoiceContent.Items(listOf(SearchChoiceItem("id", "Choice", false)), "None"),
                    multiple = true,
                    initialSelected = emptySet(),
                    confirmLabel = "Done",
                    dismissLabel = "Cancel",
                    onSelect = {},
                    onConfirm = { confirmed = it },
                    onDismiss = {},
                    saveSelection = saveSelection,
                )
            }
        }
        compose.onNodeWithText("Choice").performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertEquals(if (saveSelection) listOf("id") else emptyList<String>(), confirmed) }
    }
}
