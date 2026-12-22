package dev.alllexey.itmowidgets.app.shell

import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import dev.alllexey.itmowidgets.BuildConfig
import dev.alllexey.itmowidgets.R
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.RouteKind
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.components.navigation.ItmoNavigationBar
import dev.alllexey.itmowidgets.designsystem.components.navigation.ItmoNavigationBarItem
import dev.alllexey.itmowidgets.designsystem.components.navigation.ItmoNavigationRail
import dev.alllexey.itmowidgets.designsystem.components.navigation.ItmoNavigationRailItem
import dev.alllexey.itmowidgets.designsystem.host.TabNavigation
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import org.jetbrains.compose.resources.painterResource

/** Test tags of the shell's chrome, for the shell's tests and probes. */
object ShellTags {
    /** The demo banner and the bar under the display; beside the rail, the demo banner alone. */
    const val CHROME = "shell:chrome"

    /** The shown tab root's area above the chrome. */
    const val TAB_CONTENT = "shell:tab_content"
    const val BAR = "shell:bar"

    /** The tabs at the start side of a wide window, in place of the bar. */
    const val RAIL = "shell:rail"
    const val DEMO_BANNER = "shell:demo_banner"
    const val PROGRESS = "shell:progress"

    /** The two panes of a wide window (ADR 0045) and the placeholder of a list's empty second pane. */
    const val FIRST_PANE = "shell:pane:first"
    const val SECOND_PANE = "shell:pane:second"
    const val PLACEHOLDER = "shell:pane:placeholder"

    fun tab(tab: AppTab): String = "shell:tab:${tab.name}"

    /** A pushed screen's surface. */
    fun overlay(contentKey: Any): String = "shell:overlay:$contentKey"
}

/**
 * Debug-only hook for the store screenshots (`StoreScreenshotCapture`): hides the demo banner, so the frames show the
 * tabs as a signed-in session sees them. Read when the tabs compose; the surface still says `demoBanner`, and release
 * builds always show the banner.
 */
object StoreLook {
    @VisibleForTesting
    @Volatile
    var hideDemoBanner = false
}

/** The height of the chrome under the tab roots; the shell's layout provides it above the `NavDisplay`. */
internal val LocalTabChromeHeight = staticCompositionLocalOf { 0.dp }

/** The width of the rail at the start of the tab roots on a wide window, else 0; provided as [LocalTabChromeHeight] is. */
internal val LocalTabChromeWidth = staticCompositionLocalOf { 0.dp }

/**
 * The entry in its layer of the shell: a tab root ends above the chrome and after the rail, and the chrome pads the
 * navigation bar itself; a pushed screen sits on an opaque full-window surface that takes every touch, so the chrome
 * under it is never reached. Sheets, dialogs and gates are their own windows or surfaces.
 */
internal fun NavEntry<AppRoute>.inShellLayer(route: AppRoute): NavEntry<AppRoute> {
    val entry = this
    return when (route.kind) {
        RouteKind.TAB_ROOT -> NavEntry<AppRoute>(navEntry = entry) { TabRootLayer { entry.Content() } }
        RouteKind.SCREEN -> NavEntry<AppRoute>(navEntry = entry) {
            ScreenLayer(entry.contentKey, route.underStatusBar) { entry.Content() }
        }
        RouteKind.GATE, RouteKind.SHEET, RouteKind.DIALOG -> entry
    }
}

@Composable
private fun TabRootLayer(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = LocalTabChromeWidth.current, bottom = LocalTabChromeHeight.current)
            .consumeWindowInsets(WindowInsets.navigationBars)
            .testTag(ShellTags.TAB_CONTENT),
    ) { content() }
}

/** A pushed screen: an opaque full-window surface that previews the Back under the finger ([backPreview]). */
@Composable
private fun ScreenLayer(contentKey: Any, underStatusBar: Boolean, content: @Composable () -> Unit) {
    val layer = if (underStatusBar) Modifier.underStatusBar(shellInsets.asPaddingValues().calculateTopPadding()) else Modifier
    Surface(
        layer.fillMaxSize().backPreview().testTag(ShellTags.overlay(contentKey)),
        color = ItmoTheme.colorScheme.surface,
    ) { content() }
}

/** Out of the shell's padding at the top ([shellInsets]) and up to the window's edge. */
private fun Modifier.underStatusBar(height: Dp): Modifier = layout { measurable, constraints ->
    val top = height.roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = constraints.minHeight + top, maxHeight = constraints.maxHeight + top))
    layout(placeable.width, placeable.height - top) { placeable.place(0, -top) }
}

/**
 * The chrome under the tab roots: the demo banner above the bar, or on a wide window ([TabNavigation.RAIL]) the demo
 * banner alone, which then pads the navigation bar (an empty strip of its height without the banner), beside the
 * [TabRail]. While a pushed screen [covered] it, it keeps its place for the predictive Back to uncover and is hidden
 * from TalkBack. On a window of a compact height ([compact], ADR 0045) the bar shows its icons without labels and the
 * banner keeps to one line.
 */
@Composable
internal fun TabChrome(
    selected: AppTab,
    navigation: TabNavigation,
    covered: Boolean,
    compact: Boolean,
    demoBanner: Boolean,
    onSelect: (AppTab) -> Unit,
    onDemoSignIn: () -> Unit,
) {
    val banner = demoBanner && !(BuildConfig.DEBUG && StoreLook.hideDemoBanner)
    Column(Modifier.fillMaxWidth().testTag(ShellTags.CHROME).then(hiddenWhen(covered))) {
        when (navigation) {
            TabNavigation.BAR -> {
                if (banner) DemoBanner(onDemoSignIn, oneLine = compact)
                ShellNavigationBar(selected, onSelect, compact = compact)
            }
            TabNavigation.RAIL ->
                if (banner) {
                    DemoBanner(
                        onDemoSignIn,
                        windowInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                        oneLine = compact,
                    )
                } else {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
        }
    }
}

/** The rail of a wide window ([TabNavigation.RAIL]) at the start of the tab roots, covered as [TabChrome] is. */
@Composable
internal fun TabRail(selected: AppTab, covered: Boolean, onSelect: (AppTab) -> Unit) {
    ShellNavigationRail(selected, onSelect, Modifier.testTag(ShellTags.RAIL).then(hiddenWhen(covered)))
}

private fun hiddenWhen(covered: Boolean): Modifier =
    if (covered) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier

/**
 * The bar: the tabs in [AppTab]'s order with their labels and icons; select and reselect both reach [onSelect]. A
 * [compact] bar shows the icons alone, each still read with its label.
 */
@Composable
internal fun ShellNavigationBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    ItmoNavigationBar(modifier.testTag(ShellTags.BAR), compact = compact) {
        AppTab.entries.forEach { tab ->
            ItmoNavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                label = UiText.Res(tab.label).asString(),
                icon = painterResource(tab.icon.drawable),
                selectedIcon = painterResource(tab.selectedIcon.drawable),
                modifier = Modifier.testTag(ShellTags.tab(tab)),
                showLabel = !compact,
            )
        }
    }
}

/**
 * The rail: the same tabs, labels and icons as [ShellNavigationBar], centred along the window's height. The shell
 * already padded the status bar and the start side; the rail pads the navigation bar below it.
 */
@Composable
internal fun ShellNavigationRail(selected: AppTab, onSelect: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    ItmoNavigationRail(modifier.fillMaxHeight()) {
        AppTab.entries.forEach { tab ->
            ItmoNavigationRailItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                label = UiText.Res(tab.label).asString(),
                icon = painterResource(tab.icon.drawable),
                selectedIcon = painterResource(tab.selectedIcon.drawable),
                modifier = Modifier.testTag(ShellTags.tab(tab)),
            )
        }
    }
}

/**
 * The demo banner above the bar, or at the bottom beside the rail: the text and the sign-in action on
 * `secondaryContainer`, which reaches under [windowInsets] (none above the bar). [oneLine] (a window of a compact
 * height) ellipsizes the text instead of wrapping it, so the banner stays at its 48 dp.
 */
@Composable
internal fun DemoBanner(
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets(0),
    oneLine: Boolean = false,
) {
    val colors = ItmoTheme.colorScheme
    Surface(modifier.fillMaxWidth().testTag(ShellTags.DEMO_BANNER), color = colors.secondaryContainer) {
        Row(
            Modifier
                .windowInsetsPadding(windowInsets)
                .heightIn(min = TouchTarget)
                .padding(start = ItmoTheme.spacing.screenMargin, end = DemoBannerEndPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.demo_banner_text),
                Modifier
                    .weight(1f)
                    .padding(vertical = ItmoTheme.spacing.compact),
                color = colors.onSecondaryContainer,
                style = ItmoTheme.typography.bodyMedium,
                maxLines = if (oneLine) 1 else Int.MAX_VALUE,
                overflow = if (oneLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
            TextButton(onClick = onSignIn, Modifier.heightIn(min = TouchTarget)) {
                Text(stringResource(R.string.demo_banner_sign_in), color = colors.onSecondaryContainer)
            }
        }
    }
}

/** The session or the first-run flag is not known yet: a centred progress. */
@Composable
internal fun GateProgress() {
    val description = stringResource(R.string.auth_initializing)
    Surface(Modifier.fillMaxSize(), color = ItmoTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                Modifier
                    .testTag(ShellTags.PROGRESS)
                    .semantics { contentDescription = description },
            )
        }
    }
}

private val TouchTarget = 48.dp
private val DemoBannerEndPadding = 4.dp
