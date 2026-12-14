package dev.alllexey.itmowidgets.designsystem.components.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.core.preview.PreviewFixtures
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/** The details sheets' toolbar: close before the title in a 56 dp bar. */
@Preview
@Composable
private fun SheetScaffoldToolbarPreview() = ItmoPreview {
    SheetPreviewSurface {
        SheetScaffold(
            title = "Пара",
            close = SheetClose("Закрыть", onClick = {}),
            closePlacement = SheetClosePlacement.Start,
        ) {
            PreviewText(PreviewFixtures.LongSubjectName)
        }
    }
}

/** A sheet colour under the body, as the shell's sheet draws it. */
@Composable
private fun SheetPreviewSurface(content: @Composable () -> Unit) {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) { content() }
}

@Composable
private fun ColumnScope.PreviewText(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = ItmoTheme.spacing.screenMargin),
        color = ItmoTheme.colorScheme.onSurface,
        style = ItmoTheme.typography.bodyLarge,
    )
}
