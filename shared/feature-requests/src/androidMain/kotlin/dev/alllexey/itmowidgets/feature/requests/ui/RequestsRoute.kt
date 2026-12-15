package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsViewModel

/** The requests screen over its view model; [onOpen] opens a request's sheet by its id, [onNew] the catalog. */
@Composable
fun RequestsRoute(
    viewModel: RequestsViewModel,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RequestsScreen(
        state = state,
        actions = RequestsActions(
            onBack = onBack,
            onRefresh = { viewModel.refresh() },
            onRetry = { viewModel.refresh(RefreshMode.Force) },
            onOpen = onOpen,
            onNew = onNew,
        ),
        modifier = modifier,
    )
}
