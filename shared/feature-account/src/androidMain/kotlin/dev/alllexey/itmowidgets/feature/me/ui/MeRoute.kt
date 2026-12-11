package dev.alllexey.itmowidgets.feature.me.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.host.copyToClipboard
import dev.alllexey.itmowidgets.feature.me.presentation.MeViewModel
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.link_open_failed
import dev.alllexey.itmowidgets.shared.feature.account.AccountStrings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Me tab with its Koin ViewModel, which refreshes the social summary on its first show (a return from a pushed
 * screen does not: the screens there fold their changes into the repository); sign-out goes to the ViewModel; a
 * project link no app could open shows `link_open_failed`. The ISU number is copied here and confirmed with a
 * message where the system shows none. A return from `Мои контакты`, which edits the contacts, reads them again.
 * [actions] carries the host's navigation, sharing and links. Android hosts it in the Compose shell's Me tab.
 */
@Composable
fun MeRoute(actions: MeActions, showDebugTools: Boolean, viewModel: MeViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isuLabel = UiText.Res(AccountStrings.me_isu_hub).asString()
    val isuCopied = UiText.Res(AccountStrings.me_isu_copied).asString()

    // The route leaves the composition under a pushed screen, so this runs on every return to the tab.
    LaunchedEffect(viewModel) { viewModel.shown() }

    val wired = remember(actions, viewModel, context, isuLabel, isuCopied) {
        actions.copy(
            onSignOut = viewModel::signOut,
            onEditContacts = { route ->
                viewModel.contactsEditorOpened()
                actions.onOpenRoute(route)
            },
            onCopyIsu = { isu ->
                if (context.copyToClipboard(isuLabel, isu.toString(), secret = false)) {
                    scope.launch { snackbars.showSnackbar(isuCopied) }
                }
            },
            onOpenProjectLink = { link ->
                actions.onOpenProjectLink(link).also { opened ->
                    if (!opened) {
                        scope.launch {
                            snackbars.showSnackbar(getString(Res.string.link_open_failed), duration = SnackbarDuration.Long)
                        }
                    }
                }
            },
        )
    }
    MeScreen(state, showDebugTools, wired, snackbarHostState = snackbars)
}
