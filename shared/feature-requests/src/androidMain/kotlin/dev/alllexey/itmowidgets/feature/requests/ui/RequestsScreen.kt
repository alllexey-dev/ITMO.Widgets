package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.state.AppRefreshBox
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.Skeleton
import dev.alllexey.itmowidgets.designsystem.components.state.SkeletonStyle
import dev.alllexey.itmowidgets.designsystem.kit.HeaderAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.StaleContent
import dev.alllexey.itmowidgets.designsystem.kit.StatusPill
import dev.alllexey.itmowidgets.designsystem.kit.Tone
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestStatusTone
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestsUiState
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_add
import dev.alllexey.itmowidgets.shared.designsystem.ic_assignment
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import org.jetbrains.compose.resources.painterResource

/** What the requests screen asks of its route. */
data class RequestsActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** A request's sheet by its id. */
    val onOpen: (Long) -> Unit = {},
    /** `Новая заявка`: the catalog of the native templates. */
    val onNew: () -> Unit = {},
)

/** Tags for host tests. */
object RequestsTestTags {
    const val ROW = "requests_row"
    const val NEW = "requests_new"
}

/**
 * `Заявки и справки` (docs/features/requests.md): the student's own requests, newest filed first, each with its dates,
 * my.itmo's status in a pill and a preview of the office's comment; `2 в работе` under the title; the stored answer shown
 * under `Обновлено 2 ч назад` when my.itmo did not answer. A row opens the request's sheet; `Новая заявка` in the header (and on the empty screen) opens the catalog. Stateless; [RequestsRoute]
 * feeds it.
 */
@Composable
fun RequestsScreen(state: RequestsUiState, actions: RequestsActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(RequestsStrings.requests_title),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
        subtitle = state.open?.asString(),
        actions = {
            HeaderAction(
                painterResource(Res.drawable.ic_add),
                text(RequestsStrings.requests_new),
                actions.onNew,
                Modifier.testTag(RequestsTestTags.NEW),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AppRefreshBox(refreshing = state.refreshing, onRefresh = actions.onRefresh, modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                        start = ItmoTheme.spacing.screenMargin,
                        end = ItmoTheme.spacing.screenMargin,
                        top = ItmoTheme.spacing.related,
                        bottom = ItmoTheme.spacing.section,
                    ),
                ) {
                    when (val content = state.content) {
                        RequestsContent.Loading -> Skeleton(SkeletonStyle.Cards, padding = 0.dp)
                        is RequestsContent.Failed -> ContentState(
                            text(CoreStrings.common_load_error_title),
                            icon = painterResource(Res.drawable.ic_error),
                            description = content.text.asString(),
                            action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                        )
                        RequestsContent.Empty -> ContentState(
                            text(RequestsStrings.requests_empty_title),
                            icon = painterResource(Res.drawable.ic_assignment),
                            description = text(RequestsStrings.requests_empty_text),
                            action = ContentStateAction(text(RequestsStrings.requests_new), actions.onNew),
                        )
                        is RequestsContent.Shown -> {
                            val stale = state.stale
                            if (stale != null) {
                                StaleContent(stale.asString()) { Requests(content.rows, actions.onOpen) }
                            } else {
                                Requests(content.rows, actions.onOpen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Requests(rows: List<RequestRow>, onOpen: (Long) -> Unit) {
    ListGroup {
        rows.forEach { row -> item { Request(row) { onOpen(row.id) } } }
    }
}

/**
 * The name, the dates, the status pill and the office's comment, read as one item by a screen reader; a tap opens
 * the request's sheet.
 */
@Composable
private fun Request(row: RequestRow, onClick: () -> Unit) {
    ListRow(
        row.name,
        Modifier.semantics(mergeDescendants = true) {}.testTag(RequestsTestTags.ROW),
        titleEmphasized = true,
        below = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.related),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(row.status.asString(), tone = row.tone.pillTone())
                Text(row.dates.asString(), style = ItmoTheme.typography.bodySmall, color = ItmoTheme.colorScheme.onSurfaceVariant)
            }
            row.notice?.let { notice ->
                Text(
                    notice,
                    color = ItmoTheme.colorScheme.onSurfaceVariant,
                    style = ItmoTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        onClick = onClick,
    )
}

internal fun RequestStatusTone.pillTone(): Tone = when (this) {
    RequestStatusTone.PENDING -> Tone.Primary
    RequestStatusTone.PROCESSED -> Tone.Success
    RequestStatusTone.REJECTED -> Tone.Error
    RequestStatusTone.WITHDRAWN -> Tone.Neutral
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
