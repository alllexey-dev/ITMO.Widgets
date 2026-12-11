package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactProblem
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorUiState
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class MyContactEditorSheetTest {

    @Test
    fun aNewContactPicksItsKindThenTakesOneLine() = runComposeUiTest {
        var state by mutableStateOf(MyContactEditorUiState(kinds = KINDS))
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                MyContactEditorSheetContent(
                    state,
                    MyContactEditorActions(
                        onSelectKind = { calls += "kind $it"; state = state.copy(kind = it) },
                        onMoreKinds = { calls += "more"; state = state.copy(moreKinds = true) },
                        onTextChanged = { calls += "text $it"; state = state.copy(text = it) },
                        onSave = { calls += "save" },
                    ),
                )
            }
        }

        onNodeWithText("Новый контакт").assertExists()
        onNodeWithTag(MyContactEditorTestTags.kind(MyContactKind.SKYPE)).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.FIELD).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.DELETE).assertDoesNotExist()
        assertTouchTargets()

        onNodeWithTag(MyContactEditorTestTags.MORE).performClick()
        onNodeWithTag(MyContactEditorTestTags.kind(MyContactKind.SKYPE)).assertExists()
        onNodeWithTag(MyContactEditorTestTags.kind(MyContactKind.SITE)).performClick()
        onNodeWithTag(MyContactEditorTestTags.kind(MyContactKind.SITE)).assertIsSelected()
        onNodeWithTag(MyContactEditorTestTags.SAVE).assertIsNotEnabled()

        onNodeWithTag(MyContactEditorTestTags.FIELD).performTextReplacement("example.com/a\nb")
        onNodeWithTag(MyContactEditorTestTags.SAVE).performClick()

        assertEquals(listOf("more", "kind SITE", "text example.com/a b", "save"), calls)
    }

    @Test
    fun theChecksAndIsusRefusalShowUnderTheField() = runComposeUiTest {
        var state by mutableStateOf(MyContactEditorUiState(kinds = KINDS, kind = MyContactKind.PHONE, text = "8 921", problem = MyContactProblem.PHONE))
        setContent { ItmoTheme { MyContactEditorSheetContent(state, MyContactEditorActions()) } }

        onNodeWithText("Нужен российский номер: +7 и 10 цифр").assertExists()

        state = state.copy(problem = null, refusal = "Такой телефон уже есть")
        waitForIdle()
        onNodeWithText("Такой телефон уже есть").assertExists()
    }

    @Test
    fun aContactOfTheListIsChangedOrDeletedAfterAQuestion() = runComposeUiTest {
        var state by mutableStateOf(MyContactEditorUiState(editedId = "1001", kind = MyContactKind.EMAIL, original = MAIL, text = MAIL))
        val calls = mutableListOf<String>()
        setContent {
            ItmoTheme {
                MyContactEditorSheetContent(
                    state,
                    MyContactEditorActions(
                        onDelete = { calls += "delete"; state = state.copy(confirmingDelete = true) },
                        onConfirmDelete = { calls += "confirm"; state = state.copy(confirmingDelete = false, deleting = true) },
                    ),
                )
            }
        }

        onNode(isHeading() and hasText("Почта")).assertExists()
        onNodeWithTag(MyContactEditorTestTags.kind(MyContactKind.EMAIL)).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.SAVE).assertIsNotEnabled()

        onNodeWithTag(MyContactEditorTestTags.DELETE).performClick()
        onNodeWithText("Удалить контакт?").assertExists()
        onNodeWithText("«$MAIL» пропадёт из ИСУ.").assertExists()
        onNode(hasText("Удалить") and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf("delete", "confirm"), calls)
    }

    @Test
    fun whatHappenedReplacesTheForm() = runComposeUiTest {
        var state by mutableStateOf(MyContactEditorUiState(editedId = "1001", kind = MyContactKind.EMAIL, original = MAIL, oldKept = true))
        val calls = mutableListOf<String>()
        val opened = mutableListOf<AppRoute>()
        setContent {
            ItmoTheme { MyContactEditorSheetContent(state, MyContactEditorActions(onClose = { calls += "close" }, onOpenRoute = { opened += it })) }
        }

        onNodeWithText("Новое значение сохранено, а старое удалить не удалось. Удалите его в списке.").assertExists()
        onNodeWithTag(MyContactEditorTestTags.FIELD).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.SAVE).performClick()

        state = state.copy(oldKept = false, unreadable = true)
        waitForIdle()
        onNodeWithTag(MyContactEditorTestTags.SAVE).performClick()

        assertEquals(listOf("close"), calls)
        assertEquals(listOf<AppRoute>(AppRoutes.ItmoWeb(AppRoutes.MyContacts.ISU_PAGE)), opened)
    }

    @Test
    fun aRowOfAnUnknownTypeShowsItsValueAndOnlyDelete() = runComposeUiTest {
        setContent {
            ItmoTheme {
                MyContactEditorSheetContent(
                    MyContactEditorUiState(editedId = "1005", kind = MyContactKind.OTHER, original = "старый контакт", text = "старый контакт"),
                    MyContactEditorActions(),
                )
            }
        }

        onNodeWithText("старый контакт").assertExists()
        onNodeWithTag(MyContactEditorTestTags.FIELD).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.SAVE).assertDoesNotExist()
        onNodeWithTag(MyContactEditorTestTags.DELETE).assertExists()
    }

    private companion object {
        const val MAIL = "anna@example.com"
        val KINDS = listOf(MyContactKind.EMAIL, MyContactKind.PHONE, MyContactKind.SITE) + MyContactKind.SOCIAL
    }
}
