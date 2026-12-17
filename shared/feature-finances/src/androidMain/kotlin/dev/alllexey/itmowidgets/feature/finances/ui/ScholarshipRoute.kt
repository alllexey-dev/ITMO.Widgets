package dev.alllexey.itmowidgets.feature.finances.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.presentation.RefreshMode
import dev.alllexey.itmowidgets.feature.finances.presentation.ScholarshipViewModel

/** The scholarship screen over its view model. */
@Composable
fun ScholarshipRoute(viewModel: ScholarshipViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScholarshipScreen(
        state = state,
        actions = ScholarshipActions(
            onBack = onBack,
            onRefresh = { viewModel.refresh() },
            onRetry = { viewModel.refresh(RefreshMode.Force) },
            onTogglePayout = viewModel::togglePayout,
            onTogglePastYears = viewModel::togglePastYears,
        ),
        modifier = modifier,
    )
}
