package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme

/*
 * The harness names a baseline `<function>_<@Preview name>`, and the baseline is named
 * `ItmoWebScreen_error`. Each state therefore is a function called `ItmoWebScreen` in a holder class of its own.
 */

@Composable
private fun ItmoWebPreview(state: ItmoWebState) = ItmoPreview {
    ItmoWebScreen(
        state = state,
        title = "My ITMO",
        host = "my.itmo.ru",
        canGoForward = false,
        actions = ItmoWebActions(),
        browser = { modifier -> BrowserPlaceholder(modifier) },
    )
}

/** Stands in for the platform browser, which does not render under Robolectric: a tinted area. */
@Composable
private fun BrowserPlaceholder(modifier: Modifier) {
    Box(modifier.background(ItmoTheme.colorScheme.surfaceContainerLow))
}

internal class ItmoWebScreenLoadingPreview {
    @Preview(name = "loading")
    @Composable
    fun ItmoWebScreen() = ItmoWebPreview(ItmoWebState.Loading)
}

internal class ItmoWebScreenShownPreview {
    @Preview(name = "shown")
    @Composable
    fun ItmoWebScreen() = ItmoWebPreview(ItmoWebState.Shown)
}

internal class ItmoWebScreenErrorPreview {
    @Preview(name = "error")
    @Composable
    fun ItmoWebScreen() = ItmoWebPreview(ItmoWebState.Failed)
}
