package dev.alllexey.itmowidgets.feature.requests.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateLoading
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateSize
import dev.alllexey.itmowidgets.designsystem.kit.ItmoDetailScreen
import dev.alllexey.itmowidgets.designsystem.kit.ListGroup
import dev.alllexey.itmowidgets.designsystem.kit.ListGroupScope
import dev.alllexey.itmowidgets.designsystem.kit.ListRow
import dev.alllexey.itmowidgets.designsystem.kit.SearchField
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.designsystem.tokens.rememberReducedMotion
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogContent
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogGroup
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogRow
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogUiState
import dev.alllexey.itmowidgets.feature.requests.presentation.RequestCatalogViewModel
import dev.alllexey.itmowidgets.shared.core.CoreStrings
import dev.alllexey.itmowidgets.shared.designsystem.Res
import dev.alllexey.itmowidgets.shared.designsystem.ic_assignment
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_expand_more
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_search
import dev.alllexey.itmowidgets.shared.feature.requests.RequestsStrings
import org.jetbrains.compose.resources.painterResource

/** What the catalog asks of its route. */
data class RequestCatalogActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    /** A row's route: the native form, or the template's page on my.itmo.ru. */
    val onOpen: (AppRoute) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    /** A category's header: unfolds or folds the category of this key. */
    val onToggleGroup: (String) -> Unit = {},
)

/** Tags for host tests. */
object RequestCatalogTestTags {
    const val ROW = "request_catalog_row"
    const val WEBSITE_ROW = "request_catalog_website_row"
    const val GROUP = "request_catalog_group"
    const val SEARCH = "request_catalog_search"
}

/** A template's name takes at most this many lines, then ends in an ellipsis. */
private const val NAME_LINES = 3

/** The catalog over its view model. */
@Composable
fun RequestCatalogRoute(
    viewModel: RequestCatalogViewModel,
    onBack: () -> Unit,
    onOpen: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RequestCatalogScreen(
        state,
        RequestCatalogActions(onBack, viewModel::retry, onOpen, viewModel::onQueryChange, viewModel::onToggleGroup),
        modifier,
    )
}

/**
 * `Новая заявка` (docs/features/requests.md#new-request): the search field over the catalog, which stays while the list
 * scrolls; under it My ITMO's categories as groups that unfold in place, or, while the query has a word, the templates
 * it finds with their category. A native template opens the form with a chevron, any other its page on my.itmo.ru,
 * marked with the open-in-new icon as other rows that leave for the browser. Stateless; [RequestCatalogRoute] feeds
 * it.
 */
@Composable
fun RequestCatalogScreen(state: RequestCatalogUiState, actions: RequestCatalogActions, modifier: Modifier = Modifier) {
    ItmoDetailScreen(
        title = text(RequestsStrings.requests_new),
        onBack = actions.onBack,
        backLabel = text(CoreStrings.common_back),
        modifier = modifier,
    ) { padding ->
        val content = state.content
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Only a list can be searched: no field over the loading, failed and empty states.
            if (content is RequestCatalogContent.Shown) {
                SearchField(
                    query = state.query,
                    onQueryChange = actions.onQueryChange,
                    placeholder = text(RequestsStrings.requests_catalog_search_hint),
                    clearLabel = text(RequestsStrings.requests_catalog_search_clear),
                    modifier = Modifier
                        .padding(horizontal = ItmoTheme.spacing.screenMargin)
                        .padding(top = ItmoTheme.spacing.related, bottom = ItmoTheme.spacing.compact)
                        .testTag(RequestCatalogTestTags.SEARCH),
                )
            }
            val scroll = rememberScrollState()
            // A new query starts its results at the top; a rotation keeps the place.
            var scrolledFor by rememberSaveable { mutableStateOf(state.query) }
            LaunchedEffect(state.query) {
                if (state.query != scrolledFor) {
                    scrolledFor = state.query
                    scroll.scrollTo(0)
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(
                    start = ItmoTheme.spacing.screenMargin,
                    end = ItmoTheme.spacing.screenMargin,
                    top = ItmoTheme.spacing.related,
                    bottom = ItmoTheme.spacing.section,
                ),
                verticalArrangement = Arrangement.spacedBy(ItmoTheme.spacing.compact),
            ) {
                when (content) {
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
                    is RequestCatalogContent.Shown -> {
                        val results = content.results
                        when {
                            results == null -> content.groups.forEach { Group(it, actions) }
                            results.isEmpty() -> ContentState(
                                text(RequestsStrings.requests_catalog_search_empty_title),
                                size = ContentStateSize.Compact,
                                icon = painterResource(Res.drawable.ic_search),
                                description = text(RequestsStrings.requests_catalog_search_empty_text),
                            )
                            else -> ListGroup { results.forEach { template(it, actions, withCategory = true) } }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A category: its header (the name, the number of templates, an arrow that turns) and, while unfolded, its templates
 * in the same group, which grows and shrinks on the scheme's spatial spring. A screen reader hears a heading button
 * with the name, `17 заявок` and whether it is unfolded.
 */
@Composable
private fun Group(group: RequestCatalogGroup, actions: RequestCatalogActions) {
    val reduced = rememberReducedMotion()
    val spatial = ItmoTheme.motion.scheme
    val turn by animateFloatAsState(
        if (group.expanded) 180f else 0f,
        if (reduced) snap() else spatial.defaultSpatialSpec(),
        label = "arrow",
    )
    val count = group.count.asString()
    val state = text(if (group.expanded) RequestsStrings.requests_catalog_group_expanded else RequestsStrings.requests_catalog_group_collapsed)
    ListGroup(if (reduced) Modifier else Modifier.animateContentSize(spatial.defaultSpatialSpec())) {
        item {
            ListRow(
                group.title,
                Modifier
                    .semantics {
                        heading()
                        contentDescription = "${group.title}, $count"
                        stateDescription = state
                    }
                    .testTag(RequestCatalogTestTags.GROUP),
                trailing = group.rows.size.toString(),
                accessory = {
                    Icon(
                        painterResource(Res.drawable.ic_expand_more),
                        contentDescription = null,
                        modifier = Modifier.rotate(turn),
                        tint = ItmoTheme.colorScheme.onSurfaceVariant,
                    )
                },
                onClick = { actions.onToggleGroup(group.key) },
                titleMaxLines = NAME_LINES,
                titleEmphasized = true,
            )
        }
        if (group.expanded) group.rows.forEach { template(it, actions, withCategory = false) }
    }
}

/** A template's row; [withCategory] puts its category under the name (a search result). */
private fun ListGroupScope.template(row: RequestCatalogRow, actions: RequestCatalogActions, withCategory: Boolean) = item {
    val subtitle = row.category.takeIf { withCategory }
    if (row.website) {
        val website = text(RequestsStrings.requests_catalog_on_website)
        ListRow(
            row.name,
            Modifier.fillMaxWidth().testTag(RequestCatalogTestTags.WEBSITE_ROW),
            subtitle = subtitle,
            accessory = {
                Icon(
                    painterResource(Res.drawable.ic_open_in_new),
                    website,
                    tint = ItmoTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = { actions.onOpen(row.route) },
            titleMaxLines = NAME_LINES,
        )
    } else {
        ListRow(
            row.name,
            Modifier.fillMaxWidth().testTag(RequestCatalogTestTags.ROW),
            subtitle = subtitle,
            chevron = true,
            onClick = { actions.onOpen(row.route) },
            titleMaxLines = NAME_LINES,
        )
    }
}

@Composable
private fun text(key: String): String = UiText.Res(key).asString()
