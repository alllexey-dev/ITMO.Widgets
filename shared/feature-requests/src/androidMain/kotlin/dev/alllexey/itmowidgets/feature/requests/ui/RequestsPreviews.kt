package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestFormSamples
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

internal class RequestSheetCancelQuestionPreview {
    @Preview(name = "cancel-question", heightDp = 400)
    @Composable
    fun RequestSheet() = ItmoPreview { RequestCancelQuestionSurface(RequestSheetSamples.cancelQuestion.cancelQuestion!!) }
}

internal class RequestSheetCancelRefusedPreview {
    @Preview(name = "cancel-refused", heightDp = 1000)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.cancelRefused, RequestSheetActions()) }
}

internal class RequestSheetCancelledPreview {
    @Preview(name = "cancelled", heightDp = 900)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.cancelled, RequestSheetActions()) }
}

internal class RequestSheetCancelUnknownPreview {
    @Preview(name = "cancel-unknown", heightDp = 1000)
    @Composable
    fun RequestSheet() = SheetSurface { RequestSheetContent(RequestSheetSamples.cancelUnknown, RequestSheetActions()) }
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

// The catalog and the native form in each state; the names are `RequestCatalog_<state>` and `RequestForm_<state>`.

internal class RequestCatalogShownPreview {
    @Preview(name = "shown", heightDp = 1000)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalog, RequestCatalogActions()) }
}

internal class RequestCatalogLongPreview {
    @Preview(name = "long", heightDp = 1250)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogLong, RequestCatalogActions()) }
}

internal class RequestCatalogLongExpandedPreview {
    @Preview(name = "long-expanded", heightDp = 2000)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogLongExpanded, RequestCatalogActions()) }
}

internal class RequestCatalogSearchPreview {
    @Preview(name = "search", heightDp = 1300)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogSearch, RequestCatalogActions()) }
}

internal class RequestCatalogNothingFoundPreview {
    @Preview(name = "nothing-found", heightDp = 800)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogNothingFound, RequestCatalogActions()) }
}

internal class RequestCatalogEmptyPreview {
    @Preview(name = "empty", heightDp = 800)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogEmpty, RequestCatalogActions()) }
}

internal class RequestCatalogFailedPreview {
    @Preview(name = "failed", heightDp = 800)
    @Composable
    fun RequestCatalog() = ItmoPreview { RequestCatalogScreen(RequestFormSamples.catalogFailed, RequestCatalogActions()) }
}

internal class RequestFormEditingPreview {
    @Preview(name = "editing", heightDp = 1700)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.editing, RequestFormActions()) }
}

internal class RequestFormProblemsPreview {
    @Preview(name = "problems", heightDp = 1800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.editingProblems, RequestFormActions()) }
}

internal class RequestFormConfirmingPreview {
    @Preview(name = "confirming", heightDp = 1300)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.confirming, RequestFormActions()) }
}

internal class RequestFormSendingPreview {
    @Preview(name = "sending", heightDp = 1300)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.sending, RequestFormActions()) }
}

internal class RequestFormRefusedPreview {
    @Preview(name = "refused", heightDp = 1400)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.refused, RequestFormActions()) }
}

internal class RequestFormFiledPreview {
    @Preview(name = "filed", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.filed, RequestFormActions()) }
}

internal class RequestFormFiledLostPreview {
    @Preview(name = "filed-lost", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.filedAfterLostAnswer, RequestFormActions()) }
}

internal class RequestFormNotInListPreview {
    @Preview(name = "not-in-list", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.notInList, RequestFormActions()) }
}

internal class RequestFormUnknownPreview {
    @Preview(name = "unknown", heightDp = 900)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.unknown, RequestFormActions()) }
}

internal class RequestFormClosedPreview {
    @Preview(name = "closed", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.closed, RequestFormActions()) }
}

internal class RequestFormWebsitePreview {
    @Preview(name = "website", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.onWebsite, RequestFormActions()) }
}

internal class RequestFormLoadingPreview {
    @Preview(name = "loading", heightDp = 800)
    @Composable
    fun RequestForm() = ItmoPreview { RequestFormScreen(RequestFormSamples.loading, RequestFormActions()) }
}

/** The sheet's colour under the body, as the shell's sheet draws it. */
@Composable
private fun SheetSurface(content: @Composable () -> Unit) = ItmoPreview {
    Box(Modifier.background(ItmoTheme.colorScheme.surfaceContainerLow)) { content() }
}
