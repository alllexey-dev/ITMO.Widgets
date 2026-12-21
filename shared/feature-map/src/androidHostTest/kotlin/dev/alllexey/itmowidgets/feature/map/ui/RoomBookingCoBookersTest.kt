package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RoomBookingCoBookersTest {

    @Test
    fun noPickerWithoutTheFriendList() = runComposeUiTest {
        setContent { ItmoTheme { RoomBookingFormSheet(RoomBookingFormSamples.Edit, RoomBookingFormActions()) } }
        onNodeWithTag(RoomBookingFormTestTags.CO_BOOKERS).assertDoesNotExist()
    }

    @Test
    fun searchKeepsOtherSelectionsAndOnlyDoneAppliesTheDraft() = runComposeUiTest {
        val choices = mutableListOf<List<String>>()
        val actions = RoomBookingFormActions(onCoBookers = { choices += it })
        setContent { ItmoTheme { RoomBookingFormSheet(RoomBookingFormSamples.CoBookers, actions) } }

        val field = onNodeWithTag(RoomBookingFormTestTags.CO_BOOKERS)
        field.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Ильин Максим", substring = true).performClick()
        onNodeWithText("Отмена").performClick()
        assertTrue(choices.isEmpty())

        field.performClick()
        onNodeWithContentDescription("Имя, группа или ИСУ").performTextInput("Фед")
        onNodeWithText("Ильин Максим", substring = true).assertDoesNotExist()
        onNodeWithText("Фёдоров Олег", substring = true).performClick()
        onNodeWithText("Готово").performClick()
        assertEquals(setOf("100002", "100003", "100004"), choices.single().toSet())
    }

    @Test
    fun theConfirmationNamesTheChosenPeople() = runComposeUiTest {
        setContent { ItmoTheme { RoomBookingFormSheet(RoomBookingFormSamples.ConfirmCoBookers, RoomBookingFormActions()) } }
        onNodeWithText("Соорганизаторы").assertExists()
        onNodeWithText("Ильин Максим", substring = true).assertExists()
        onNodeWithText("Соколова Анна", substring = true).assertExists()
    }
}
