package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.feature.web.presentation.ItmoServicesUiState

/* Each state is a function called `ItmoServicesScreen` in a holder class of its own, as for `ItmoWebScreen`. */

internal class ItmoServicesScreenSitesPreview {
    @Preview(name = "sites")
    @Composable
    fun ItmoServicesScreen() = ItmoPreview { ItmoServicesScreen(ItmoServicesUiState(), ItmoServicesActions()) }
}

internal class ItmoServicesScreenSignInPreview {
    @Preview(name = "sign-in")
    @Composable
    fun ItmoServicesScreen() = ItmoPreview {
        ItmoServicesScreen(ItmoServicesUiState(signInNeeded = true), ItmoServicesActions())
    }
}

internal class ItmoServicesScreenVtPreview {
    @Preview(name = "vt")
    @Composable
    fun ItmoServicesScreen() = ItmoPreview {
        ItmoServicesScreen(ItmoServicesUiState(vtStudent = true), ItmoServicesActions())
    }
}
