package dev.alllexey.itmowidgets.feature.mycontacts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactKind
import dev.alllexey.itmowidgets.feature.mycontacts.domain.MyContactProblem
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactEditorUiState
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactRow
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsStatus
import dev.alllexey.itmowidgets.feature.mycontacts.presentation.MyContactsUiState

/** Invented contacts; nobody's real ones. */
private val Rows = listOf(
    MyContactRow("1001", MyContactKind.EMAIL, "ivanova.a@example.com"),
    MyContactRow("1002", MyContactKind.EMAIL, "anna.ivanova.work.address@example.org"),
    MyContactRow("1003", MyContactKind.PHONE, "+7(921)000-00-00"),
    MyContactRow("1004", MyContactKind.SITE, "example.com/anna"),
    MyContactRow("TELEGRAM", MyContactKind.TELEGRAM, "anna_example"),
    MyContactRow("VK", MyContactKind.VK, "https://vk.com/anna.example"),
    MyContactRow("LINKEDIN", MyContactKind.LINKEDIN, "https://linkedin.com/in/anna-example"),
)

private val AllKinds = listOf(MyContactKind.EMAIL, MyContactKind.PHONE, MyContactKind.SITE) + MyContactKind.SOCIAL

private fun screen(status: MyContactsStatus) = MyContactsUiState(status)

internal class MyContactsListPreview {
    @Preview(name = "list", heightDp = 720)
    @Composable
    fun MyContactsScreen() = ItmoPreview { MyContactsScreen(screen(MyContactsStatus.Ready(Rows, true)), MyContactsActions()) }
}

internal class MyContactsEmptyPreview {
    @Preview(name = "empty", heightDp = 640)
    @Composable
    fun MyContactsScreen() = ItmoPreview { MyContactsScreen(screen(MyContactsStatus.Ready(emptyList(), true)), MyContactsActions()) }
}

internal class MyContactsWithoutSocialPreview {
    @Preview(name = "no-social", heightDp = 640)
    @Composable
    fun MyContactsScreen() = ItmoPreview {
        MyContactsScreen(screen(MyContactsStatus.Ready(Rows.take(2), socialEditable = false)), MyContactsActions())
    }
}

internal class MyContactsSignInPreview {
    @Preview(name = "sign-in", heightDp = 640)
    @Composable
    fun MyContactsScreen() = ItmoPreview { MyContactsScreen(screen(MyContactsStatus.SignInRequired), MyContactsActions()) }
}

internal class MyContactsUnreadablePreview {
    @Preview(name = "unreadable", heightDp = 640)
    @Composable
    fun MyContactsScreen() = ItmoPreview { MyContactsScreen(screen(MyContactsStatus.Unreadable), MyContactsActions()) }
}

internal class MyContactsErrorPreview {
    @Preview(name = "error", heightDp = 640)
    @Composable
    fun MyContactsScreen() = ItmoPreview { MyContactsScreen(screen(MyContactsStatus.Failed(AppError.Network)), MyContactsActions()) }
}

internal class MyContactEditorNewPreview {
    @Preview(name = "new")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(MyContactEditorUiState(kinds = AllKinds), MyContactEditorActions())
    }
}

internal class MyContactEditorPhonePreview {
    @Preview(name = "new-phone-problem")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(kinds = AllKinds, kind = MyContactKind.PHONE, text = "8 921 000", problem = MyContactProblem.PHONE),
            MyContactEditorActions(),
        )
    }
}

internal class MyContactEditorMorePreview {
    @Preview(name = "new-more")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(kinds = AllKinds, moreKinds = true, kind = MyContactKind.SKYPE),
            MyContactEditorActions(),
        )
    }
}

internal class MyContactEditorEditPreview {
    @Preview(name = "edit")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(
                editedId = "1001",
                kind = MyContactKind.EMAIL,
                original = "ivanova.a@example.com",
                text = "anna@example.com",
                saving = true,
            ),
            MyContactEditorActions(),
        )
    }
}

internal class MyContactEditorRefusedPreview {
    @Preview(name = "refused")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(
                kinds = AllKinds,
                kind = MyContactKind.EMAIL,
                text = "ivanova.a@example.com",
                refusal = "Такой контакт уже есть",
            ),
            MyContactEditorActions(),
        )
    }
}

internal class MyContactEditorOtherPreview {
    @Preview(name = "other")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(editedId = "1009", kind = MyContactKind.OTHER, original = "anna_example", text = "anna_example"),
            MyContactEditorActions(),
        )
    }
}

internal class MyContactEditorOldKeptPreview {
    @Preview(name = "old-kept")
    @Composable
    fun MyContactEditorSheet() = SheetSurface {
        MyContactEditorSheetContent(
            MyContactEditorUiState(editedId = "1003", kind = MyContactKind.PHONE, original = "+7(921)000-00-00", oldKept = true),
            MyContactEditorActions(),
        )
    }
}

/** The sheet's colour under the body, as the shell's sheet draws it. */
@Composable
private fun SheetSurface(content: @Composable () -> Unit) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) { content() }
}
