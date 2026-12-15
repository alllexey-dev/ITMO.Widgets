package dev.alllexey.itmowidgets.feature.requests.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetEvent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestSheetViewModel

/**
 * The sheet of the request [requestId] over its view model. A downloaded print file goes to any app that views its
 * type (`ACTION_VIEW` on the `FileProvider`'s `content://` address with a one-off read grant); without one the file
 * says so.
 */
@Composable
fun RequestSheetRoute(
    requestId: Long,
    viewModel: RequestSheetViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel, requestId) {
        viewModel.start(requestId)
        viewModel.events.collect { event ->
            when (event) {
                is RequestSheetEvent.OpenFile -> {
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(event.uri), event.mimeType)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        viewModel.onOpenFailed(event.key)
                    }
                }
            }
        }
    }
    RequestSheetContent(
        state = state,
        actions = RequestSheetActions(
            onClose = onClose,
            onRetry = viewModel::retry,
            onFile = viewModel::openFile,
            onCancel = viewModel::askCancel,
            onConfirmCancel = viewModel::confirmCancel,
            onDismissCancel = viewModel::dismissCancel,
            onCheckCancel = viewModel::checkCancelAgain,
        ),
        modifier = modifier,
    )
}
