package dev.alllexey.itmowidgets.designsystem.components.buttons

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

@Preview
@Composable
private fun ButtonRowInProgressPreview() = ItmoPreview {
    ButtonRow(Modifier.padding(ItmoTheme.spacing.cardPadding)) {
        ProgressButton("Принять заявку", onClick = {}, inProgress = true)
        ProgressButton("Отклонить", onClick = {}, style = ProgressButtonStyle.Tonal)
    }
}
