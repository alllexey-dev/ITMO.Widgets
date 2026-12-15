package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetSamples
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsSamples

// The requests screen in each state; the names are `<Screen>_<state>`.

internal class RequestsListPreview {
    @Preview(name = "list", heightDp = 900)
    @Composable
    fun Requests() = ItmoPreview { RequestsScreen(RequestsSamples.list, RequestsActions()) }
}

internal class RequestsOfflinePreview {
    @Preview(name = "offline", heightDp = 1000)
    @Composable
    fun Requests() = ItmoPreview { RequestsScreen(RequestsSamples.offline, RequestsActions()) }
}

internal class RequestsEmptyPreview {
    @Preview(name = "empty", heightDp = 800)
    @Composable
    fun Requests() = ItmoPreview { RequestsScreen(RequestsSamples.empty, RequestsActions()) }
}

internal class RequestsFailedPreview {
    @Preview(name = "failed", heightDp = 800)
    @Composable
    fun Requests() = ItmoPreview { RequestsScreen(RequestsSamples.failed, RequestsActions()) }
}

internal class RequestsLoadingPreview {
    @Preview(name = "loading", heightDp = 800)
    @Composable
    fun Requests() = ItmoPreview { RequestsScreen(RequestsSamples.loading, RequestsActions()) }
}

// The request sheet on the sheet's surface, as the shell draws it; the names are `RequestSheet_<state>`.

internal class RequestSheetShownPreview {
    @Preview(name = "shown", heightDp = 1500)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.shown, RequestSheetActions()) }
}

internal class RequestSheetDownloadingPreview {
    @Preview(name = "downloading", heightDp = 1500)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.downloading, RequestSheetActions()) }
}

internal class RequestSheetInWorkPreview {
    @Preview(name = "in-work", heightDp = 900)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.inWorkFailedFile, RequestSheetActions()) }
}

internal class RequestSheetLoadingPreview {
    @Preview(name = "loading", heightDp = 900)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.loading, RequestSheetActions()) }
}

internal class RequestSheetFailedPreview {
    @Preview(name = "failed", heightDp = 1000)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.failed, RequestSheetActions()) }
}

/** The sheet's colour under the body, as the shell's sheet draws it. */
@Composable
private fun SheetSurface(content: @Composable () -> Unit) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) { content() }
}
