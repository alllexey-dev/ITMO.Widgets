package dev.alllexey.itmowidgets.app.shell.entries

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.alllexey.itmowidgets.app.shell.EntryRegistry
import dev.alllexey.itmowidgets.app.shell.Nav3AppNavigator
import dev.alllexey.itmowidgets.app.shell.shellInsets
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.recap.navigation.RecapRoutes
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapCardViewModel
import dev.alllexey.itmowidgets.feature.recap.presentation.RecapViewModel
import dev.alllexey.itmowidgets.feature.recap.ui.RecapAhead
import dev.alllexey.itmowidgets.feature.recap.ui.RecapCard
import dev.alllexey.itmowidgets.feature.recap.ui.RecapCardActions
import dev.alllexey.itmowidgets.feature.recap.ui.RecapRoute

/** The year recap (temporary, docs/features/recap.md) on the whole window, from Сегодня's card and Профиль. */
internal fun EntryRegistry.Builder.recapEntries() {
    entry<RecapRoutes.Recap> { key, navigator ->
        val context = LocalContext.current
        val viewModel: RecapViewModel = viewModel { KoinStarter.ensureStarted(context).get() }
        RecapRoute(
            viewModel,
            onClose = { navigator.close(key) },
            statusBar = shellInsets.asPaddingValues().calculateTopPadding(),
        )
    }
}

/** The recap's card for the top of Сегодня; null while it is not offered or was closed. */
@Composable
internal fun recapBanner(navigator: Nav3AppNavigator): (@Composable () -> Unit)? {
    val context = LocalContext.current
    val viewModel: RecapCardViewModel = viewModel { KoinStarter.ensureStarted(context).get() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (!state.shown) return null
    RecapAhead(state.ahead, onDone = viewModel::onAheadDone)
    val actions = remember(navigator, viewModel) {
        RecapCardActions(
            onOpen = { navigator.open(RecapRoutes.Recap) },
            onHide = viewModel::hide,
            onPlayed = viewModel::onPlayed,
        )
    }
    return {
        LaunchedEffect(viewModel) { viewModel.onShown() }
        RecapCard(state, actions)
    }
}
