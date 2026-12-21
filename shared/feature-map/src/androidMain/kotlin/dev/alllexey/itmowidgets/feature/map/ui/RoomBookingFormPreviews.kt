package dev.alllexey.itmowidgets.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormSamples
import dev.alllexey.itmowidgets.feature.map.presentation.RoomBookingFormUiState

// The booking form; the harness names a baseline `<function>_<@Preview name>`, so each state is a function called
// `RoomBookingForm` in a holder class of its own. The sheet sits on `surfaceContainerLow`, as the shell's sheet opens it.

private const val SHEET_HEIGHT = 900

@Composable
private fun FormPreview(state: RoomBookingFormUiState) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) {
        RoomBookingFormSheet(state, RoomBookingFormActions())
    }
}

internal class RoomBookingFormEditPreview {
    @Preview(name = "edit", heightDp = SHEET_HEIGHT)
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Edit)
}

internal class RoomBookingFormCoBookersPreview {
    @Preview(name = "co-bookers", heightDp = SHEET_HEIGHT)
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.CoBookers)
}

internal class RoomBookingFormConfirmCoBookersPreview {
    @Preview(name = "confirm-co-bookers")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.ConfirmCoBookers)
}

internal class RoomBookingFormErrorsPreview {
    @Preview(name = "errors", heightDp = SHEET_HEIGHT)
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Errors)
}

internal class RoomBookingFormConfirmPreview {
    @Preview(name = "confirm")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Confirm)
}

internal class RoomBookingFormSendingPreview {
    @Preview(name = "sending")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Sending)
}

internal class RoomBookingFormBookedPreview {
    @Preview(name = "booked")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Booked)
}

internal class RoomBookingFormSentPreview {
    @Preview(name = "sent")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Sent)
}

internal class RoomBookingFormRefusedPreview {
    @Preview(name = "refused")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Refused)
}

internal class RoomBookingFormUnconfirmedPreview {
    @Preview(name = "unconfirmed")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Unconfirmed)
}

internal class RoomBookingFormUnavailablePreview {
    @Preview(name = "unavailable")
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Unavailable)
}

internal class RoomBookingFormClassroomPreview {
    @Preview(name = "classroom", heightDp = SHEET_HEIGHT)
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Classroom)
}

internal class RoomBookingFormHallPreview {
    @Preview(name = "hall", heightDp = SHEET_HEIGHT)
    @Composable
    fun RoomBookingForm() = FormPreview(RoomBookingFormSamples.Hall)
}
