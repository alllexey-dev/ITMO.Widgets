package dev.alllexey.itmowidgets.feature.web.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.bars.AppTopBar
import dev.alllexey.itmowidgets.designsystem.components.bars.AppTopBarAction
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenu
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuGroup
import dev.alllexey.itmowidgets.designsystem.components.menus.ItmoMenuItem
import dev.alllexey.itmowidgets.designsystem.components.state.ContentState
import dev.alllexey.itmowidgets.designsystem.components.state.ContentStateAction
import dev.alllexey.itmowidgets.designsystem.kit.ItmoSnackbarHost
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.web.domain.ItmoSites
import dev.alllexey.itmowidgets.shared.compose.strings.Res
import dev.alllexey.itmowidgets.shared.compose.strings.common_close
import dev.alllexey.itmowidgets.shared.compose.strings.common_retry
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_error_description
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_error_title
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_copy_link
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_desktop
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_external
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_forward
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_more
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_reload
import dev.alllexey.itmowidgets.shared.compose.strings.itmo_web_share
import dev.alllexey.itmowidgets.shared.designsystem.Res as KitRes
import dev.alllexey.itmowidgets.shared.designsystem.ic_arrow_forward
import dev.alllexey.itmowidgets.shared.designsystem.ic_close
import dev.alllexey.itmowidgets.shared.designsystem.ic_computer
import dev.alllexey.itmowidgets.shared.designsystem.ic_content_copy
import dev.alllexey.itmowidgets.shared.designsystem.ic_error
import dev.alllexey.itmowidgets.shared.designsystem.ic_more_vert
import dev.alllexey.itmowidgets.shared.designsystem.ic_open_in_new
import dev.alllexey.itmowidgets.shared.designsystem.ic_refresh
import dev.alllexey.itmowidgets.shared.designsystem.ic_share
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What a website's page shows around its browser. The host derives it from the browser's callbacks. */
enum class ItmoWebState {
    /** A page loads: the progress line runs over the visible browser. */
    Loading,

    /** The page is loaded: the browser alone. */
    Shown,

    /** A main frame failed or left the official origins: the error page covers the browser. */
    Failed,
}

/** What the browser page asks its host; the bar's buttons and the overflow name no browser themselves. */
data class ItmoWebActions(
    val onClose: () -> Unit = {},
    /** The last official page again: the bar's reload and the error page's «Повторить». */
    val onReload: () -> Unit = {},
    /** One step forward in the browser's history. */
    val onForward: () -> Unit = {},
    /** The current page in another app. */
    val onOpenExternal: () -> Unit = {},
    val onCopyLink: () -> Unit = {},
    val onShare: () -> Unit = {},
    /** «Версия для ПК»: the site in its desktop layout, or back; null on a page of no listed site. */
    val onToggleDesktop: (() -> Unit)? = null,
)

/**
 * The name over a page: its own [pageTitle], else the name of the site [host] belongs to (`ItmoSites`), else the host.
 */
@Composable
fun itmoWebTitle(pageTitle: String?, host: String?): String {
    val site = ItmoSites.of(host)?.let { UiText.Res(it.titleKey).asString() }
    return pageTitle?.trim()?.takeIf { it.isNotEmpty() } ?: site ?: host.orEmpty()
}

/**
 * A university website: the top bar (close, the page's [title] over its [host], reload, and the overflow with
 * «Вперёд», «Открыть в браузере», «Скопировать ссылку» and «Поделиться»), a 4 dp progress line that keeps
 * its height while hidden so the page never jumps, and the platform [browser] below. [browser] is composed in every
 * state, so the host's platform view lives as long as the screen; on [ItmoWebState.Failed] the error page covers it
 * and the host hides the view itself, since a platform view's touches and accessibility bypass Compose's drawing order.
 */
@Composable
fun ItmoWebScreen(
    state: ItmoWebState,
    title: String,
    host: String?,
    canGoForward: Boolean,
    actions: ItmoWebActions,
    browser: @Composable (Modifier) -> Unit,
    /** The site shows its desktop version: «Версия для ПК» is checked. */
    desktop: Boolean = false,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(
        modifier
            .fillMaxSize()
            .background(ItmoTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar(
                title = title,
                subtitle = host,
                navigation = {
                    AppTopBarAction(
                        painterResource(KitRes.drawable.ic_close),
                        stringResource(Res.string.common_close),
                        actions.onClose,
                        Modifier.testTag(ItmoWebTestTags.CLOSE),
                    )
                },
                actions = {
                    AppTopBarAction(
                        painterResource(KitRes.drawable.ic_refresh),
                        stringResource(Res.string.itmo_web_reload),
                        actions.onReload,
                        Modifier.testTag(ItmoWebTestTags.RELOAD),
                    )
                    OverflowMenu(canGoForward, desktop, actions)
                },
            )
            LoadingLine(visible = state == ItmoWebState.Loading)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                browser(Modifier.fillMaxSize())
                if (state == ItmoWebState.Failed) {
                    ContentState(
                        title = stringResource(Res.string.itmo_web_error_title),
                        modifier = Modifier
                            .background(ItmoTheme.colorScheme.surface)
                            // Taps on the empty part of the error page stay here instead of reaching the browser.
                            .pointerInput(Unit) {}
                            .testTag(ItmoWebTestTags.STATE_CONTAINER),
                        icon = painterResource(KitRes.drawable.ic_error),
                        description = stringResource(Res.string.itmo_web_error_description),
                        action = ContentStateAction(
                            stringResource(Res.string.common_retry),
                            actions.onReload,
                            modifier = Modifier.testTag(ItmoWebTestTags.STATE_ACTION),
                        ),
                    )
                }
            }
        }
        ItmoSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * The 4 dp line under the top bar, empty while [visible] is false so the page never moves. material3 widens a progress
 * indicator's semantics bounds by 10 dp, which would cut the bottom off the top bar's 48 dp targets for
 * accessibility, so the line's own semantics are replaced by an indeterminate progress on its 4 dp box.
 */
@Composable
private fun LoadingLine(visible: Boolean) {
    val line = Modifier
        .fillMaxWidth()
        .height(LoadingLineHeight)
    if (visible) {
        Box(
            line
                .testTag(ItmoWebTestTags.LOADING)
                .clearAndSetSemantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
        ) {
            LinearProgressIndicator(Modifier.fillMaxSize())
        }
    } else {
        Spacer(line)
    }
}

/** The toolbar's overflow: the history's next page, then what leaves the app with the current page's address. */
@Composable
private fun OverflowMenu(canGoForward: Boolean, desktop: Boolean, actions: ItmoWebActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        AppTopBarAction(
            painterResource(KitRes.drawable.ic_more_vert),
            stringResource(Res.string.itmo_web_more),
            onClick = { expanded = true },
            modifier = Modifier.testTag(ItmoWebTestTags.MORE),
        )
        ItmoMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groups = listOf(
                ItmoMenuGroup(
                    listOf(
                        ItmoMenuItem(
                            stringResource(Res.string.itmo_web_forward),
                            actions.onForward,
                            icon = painterResource(KitRes.drawable.ic_arrow_forward),
                            enabled = canGoForward,
                        ),
                    ),
                ),
                ItmoMenuGroup(
                    listOf(
                        ItmoMenuItem(
                            stringResource(Res.string.itmo_web_external),
                            actions.onOpenExternal,
                            icon = painterResource(KitRes.drawable.ic_open_in_new),
                        ),
                        ItmoMenuItem(
                            stringResource(Res.string.itmo_web_copy_link),
                            actions.onCopyLink,
                            icon = painterResource(KitRes.drawable.ic_content_copy),
                        ),
                        ItmoMenuItem(
                            stringResource(Res.string.itmo_web_share),
                            actions.onShare,
                            icon = painterResource(KitRes.drawable.ic_share),
                        ),
                    ),
                ),
            ) + listOfNotNull(
                actions.onToggleDesktop?.let { toggle ->
                    ItmoMenuGroup(
                        listOf(
                            ItmoMenuItem(
                                stringResource(Res.string.itmo_web_desktop),
                                toggle,
                                icon = painterResource(KitRes.drawable.ic_computer),
                                selected = desktop,
                            ),
                        ),
                    )
                },
            ),
        )
    }
}

/** Tags for host and instrumented tests. */
object ItmoWebTestTags {
    const val CLOSE = "web_close"
    const val RELOAD = "web_reload"
    const val MORE = "web_more"
    const val LOADING = "loading"

    /** The error page; its only click target is «Повторить» (`state_action` of the XML screen). */
    const val STATE_CONTAINER = "state_container"

    /** «Повторить» on the error page. */
    const val STATE_ACTION = "state_action"
}

/** The XML `LinearProgressIndicator`'s `trackThickness`. */
private val LoadingLineHeight = 4.dp
