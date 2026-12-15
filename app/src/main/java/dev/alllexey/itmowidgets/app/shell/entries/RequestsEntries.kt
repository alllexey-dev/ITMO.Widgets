package dev.alllexey.itmowidgets.app.shell.entries

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.alllexey.itmowidgets.app.shell.EntryRegistry
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.di.KoinStarter
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetViewModel
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsViewModel
import dev.alllexey.itmowidgets.feature.requests.ui.RequestCatalogRoute
import dev.alllexey.itmowidgets.feature.requests.ui.RequestFormRoute
import dev.alllexey.itmowidgets.feature.requests.ui.RequestSheetRoute
import dev.alllexey.itmowidgets.feature.requests.ui.RequestsRoute
import org.koin.core.parameter.parametersOf

/** `Заявки и справки`, pushed from Профиль, a request's sheet over it, the catalog and the native form. */
internal fun EntryRegistry.Builder.requestsEntries() {
    entry<AppRoutes.Requests> { key, navigator ->
        val viewModel: RequestsViewModel = entryViewModel()
        RequestsRoute(
            viewModel,
            onBack = { navigator.close(key) },
            onOpen = { navigator.open(AppRoutes.RequestDetails(it)) },
            onNew = { navigator.open(AppRoutes.RequestCatalog) },
        )
    }
    entry<AppRoutes.RequestDetails> { key, navigator ->
        val viewModel: RequestSheetViewModel = entryViewModel()
        RequestSheetRoute(key.requestId, viewModel, onClose = { navigator.close(key) })
    }
    entry<AppRoutes.RequestCatalog> { key, navigator ->
        val viewModel: RequestCatalogViewModel = entryViewModel()
        RequestCatalogRoute(viewModel, onBack = { navigator.close(key) }, onOpen = { navigator.open(it) })
    }
    entry<AppRoutes.RequestForm> { key, navigator ->
        val viewModel: RequestFormViewModel = entryViewModel()
        RequestFormRoute(
            key.templateId,
            viewModel,
            onBack = { navigator.close(key) },
            // `К заявкам`: back to the list, past the catalog the form was opened from.
            onDone = {
                navigator.close(key)
                navigator.close(AppRoutes.RequestCatalog)
            },
            onOpen = { navigator.open(it) },
        )
    }
}

/** Koin's definition of [VM] in this entry's own store. */
@Composable
private inline fun <reified VM : ViewModel> entryViewModel(): VM {
    val context = LocalContext.current
    return viewModel { KoinStarter.ensureStarted(context).get<VM> { parametersOf(createSavedStateHandle()) } }
}
