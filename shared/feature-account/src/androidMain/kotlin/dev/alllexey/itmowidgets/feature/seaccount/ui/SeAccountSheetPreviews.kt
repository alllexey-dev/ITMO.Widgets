package dev.alllexey.itmowidgets.feature.seaccount.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.core.result.AppError
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.seaccount.domain.SeCredentials
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountStatus
import dev.alllexey.itmowidgets.feature.seaccount.presentation.SeAccountUiState

/** Synthetic credentials; no real account. */
private val Sample = SeCredentials(login = "s123456", password = "Abcd(1234")

internal class SeAccountSheetHiddenPreview {
    @Preview(name = "hidden")
    @Composable
    fun SeAccountSheet() = SheetSurface {
        SeAccountSheetContent(SeAccountUiState(status = SeAccountStatus.Ready(Sample)), SeAccountActions())
    }
}

internal class SeAccountSheetShownPreview {
    @Preview(name = "shown")
    @Composable
    fun SeAccountSheet() = SheetSurface {
        SeAccountSheetContent(SeAccountUiState(passwordShown = true, status = SeAccountStatus.Ready(Sample)), SeAccountActions())
    }
}

internal class SeAccountSheetNoAccountPreview {
    @Preview(name = "no-account")
    @Composable
    fun SeAccountSheet() = SheetSurface {
        SeAccountSheetContent(SeAccountUiState(status = SeAccountStatus.NoAccount), SeAccountActions())
    }
}

internal class SeAccountSheetSignInPreview {
    @Preview(name = "sign-in")
    @Composable
    fun SeAccountSheet() = SheetSurface {
        SeAccountSheetContent(SeAccountUiState(status = SeAccountStatus.SignInRequired), SeAccountActions())
    }
}

internal class SeAccountSheetErrorPreview {
    @Preview(name = "error")
    @Composable
    fun SeAccountSheet() = SheetSurface {
        SeAccountSheetContent(SeAccountUiState(status = SeAccountStatus.Failed(AppError.Network)), SeAccountActions())
    }
}

internal class SeAccountSheetLoadingPreview {
    @Preview(name = "loading")
    @Composable
    fun SeAccountSheet() = SheetSurface { SeAccountSheetContent(SeAccountUiState(), SeAccountActions()) }
}

/** The sheet's colour under the body, as the shell's sheet draws it. */
@Composable
private fun SheetSurface(content: @Composable () -> Unit) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) { content() }
}
