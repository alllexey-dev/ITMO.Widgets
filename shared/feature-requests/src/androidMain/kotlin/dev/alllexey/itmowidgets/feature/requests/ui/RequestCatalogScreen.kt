package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SectionHeader
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogUiState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_assignment
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import org.jetbrains.compose.resources.painterResource

/** What the catalog asks of its route. */
data class RequestCatalogActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** A row's route: the native form, or the template's page on my.itmo.ru. */
    val onOpen: (AppRoute) -> Unit = {},
)

/** Tags for host tests. */
object RequestCatalogTestTags {
    const val ROW = "request_catalog_row"
    const val WEBSITE_ROW = "request_catalog_website_row"
}

/** The catalog over its view model. */
@Composable
fun RequestCatalogRoute(
    viewModel: RequestCatalogViewModel,
    onBack: () -> Unit,
    onOpen: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RequestCatalogScreen(state, RequestCatalogActions(onBack, viewModel::retry, onOpen), modifier)
}

/**
 * `Новая заявка` (docs/features/requests.md#new-request): My ITMO's templates in its names and order under its
 * category names; a native one opens the form with a chevron, any other its page on my.itmo.ru, marked with the
 * open-in-new icon as other rows that leave for the browser. Stateless; [RequestCatalogRoute] feeds it.
 */
@Composable
fun RequestCatalogScreen(state: RequestCatalogUiState, actions: RequestCatalogActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(RequestsStrings.requests_new),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = ItmoTheme.spacing.screenMargin,
                    end = ItmoTheme.spacing.screenMargin,
                    top = ItmoTheme.spacing.related,
                    bottom = ItmoTheme.spacing.section,
                ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            ) {
                when (val content = state.content) {
                    RequestCatalogContent.Loading -> ContentStateLoading()
                    is RequestCatalogContent.Failed -> ContentState(
                        text(CoreStrings.common_load_error_title),
                        icon = painterResource(Res.drawable.ic_error),
                        description = content.text.asString(),
                        action = ContentStateAction(text(CoreStrings.common_retry), actions.onRetry),
                    )
                    RequestCatalogContent.Empty -> ContentState(
                        text(RequestsStrings.requests_catalog_empty_title),
                        icon = painterResource(Res.drawable.ic_assignment),
                        description = text(RequestsStrings.requests_catalog_empty_text),
                    )
                    is RequestCatalogContent.Shown -> content.sections.forEach { section ->
                        SectionHeader(section.title)
                        ListGroup {
                            section.rows.forEach { row ->
                                item {
                                    if (row.website) {
                                        val website = text(RequestsStrings.requests_catalog_on_website)
                                        ListRow(
                                            row.name,
                                            Modifier.testTag(RequestCatalogTestTags.WEBSITE_ROW),
                                            accessory = {
                                                Icon(
                                                    painterResource(Res.drawable.ic_open_in_new),
                                                    website,
                                                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                                                )
                                            },
                                            onClick = { actions.onOpen(row.route) },
                                        )
                                    } else {
                                        ListRow(
                                            row.name,
                                            Modifier.testTag(RequestCatalogTestTags.ROW),
                                            chevron = true,
                                            onClick = { actions.onOpen(row.route) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
