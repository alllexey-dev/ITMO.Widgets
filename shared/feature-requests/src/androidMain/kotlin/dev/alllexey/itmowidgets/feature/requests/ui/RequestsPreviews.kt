package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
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
