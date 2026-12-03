package dev.alllexey.itmowidgets.designsystem.components.expressive

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/** The app mark in its tile, as the sign-in screen shows it. */
@Preview
@Composable
private fun ItmoMarkTilePreview() = ItmoPreview {
    ItmoMarkTile(132.dp, Modifier.padding(ItmoTheme.spacing.screenMargin)) { ItmoMark(Modifier.size(108.dp)) }
}
