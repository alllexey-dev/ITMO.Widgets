package dev.alllexey.itmowidgets.app.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.PanePlaceholder
import dev.alllexey.itmowidgets.core.navigation.PaneRole
import dev.alllexey.itmowidgets.core.navigation.RouteKind
import dev.alllexey.itmowidgets.core.text.UiText
import dev.alllexey.itmowidgets.core.text.asString
import dev.alllexey.itmowidgets.designsystem.host.LocalFirstPane
import dev.alllexey.itmowidgets.designsystem.icons.drawable
import dev.alllexey.itmowidgets.designsystem.kit.EmptyPane
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import org.jetbrains.compose.resources.painterResource
import kotlin.math.min

/**
 * A tab root's or a screen's place on a wide window ([AppRoute.paneRole]) as entry metadata: [stackRoot] ends the
 * search for a list (a tab's root is the bottom of its stack), [placeholder] is what a list's empty second pane says.
 */
internal data class PaneInfo(val role: PaneRole, val stackRoot: Boolean, val placeholder: PanePlaceholder?)

internal object PaneKey : NavMetadataKey<PaneInfo>

/** [route]'s [PaneKey] metadata; none for sheets, dialogs and gates. */
internal fun paneMetadata(route: AppRoute): Map<String, Any> {
    val role = route.paneRole ?: return emptyMap()
    val placeholder = if (role == PaneRole.LIST) route.panePlaceholder ?: PanePlaceholder.Generic else null
    return metadata { put(PaneKey, PaneInfo(role, route.kind == RouteKind.TAB_ROOT, placeholder)) }
}

/** Which pane of a pair a composition is in; null outside a pair (a phone, a screen alone, the list's placeholder). */
internal enum class PaneSlot { FIRST, SECOND }

internal val LocalPaneSlot = compositionLocalOf<PaneSlot?> { null }

/**
 * The second pane's own enter and exit, while Back keeps the first pane: then Back closes the second pane in place
 * and its back preview follows this transition instead of `NavDisplay`'s ([backPreview]).
 */
internal val LocalPaneExit = compositionLocalOf<Transition<EnterExitState>?> { null }

/**
 * The two panes of a window wide enough for them (the rail's window, ADR 0045), the shell's own list-detail strategy:
 * the first pane is the nearest [PaneRole.LIST] under the top entry in its tab's stack, past [PaneRole.DETAIL]
 * screens; the second pane is the top entry, or the list's placeholder while the list itself is on top. Anything else
 * (a narrow window, a [PaneRole.FULL_WINDOW] screen, a detail without a list under it) is left to the default single
 * pane. It mirrors `ShellBackStack.panes` on the entries' [PaneKey] metadata.
 *
 * The scene is keyed by the first pane, so opening, replacing and closing the second pane keeps the scene: the list
 * stays put and only the second pane changes; a new first pane is a new scene with the shell's push and pop.
 */
internal class PaneSceneStrategy(private val wide: Boolean) : SceneStrategy<AppRoute> {
    override fun SceneStrategyScope<AppRoute>.calculateScene(entries: List<NavEntry<AppRoute>>): Scene<AppRoute>? {
        if (!wide) return null
        val (first, second) = panesOf(entries) ?: return null
        val previous = entries.dropLast(1)
        val keepsFirst = panesOf(previous)?.first?.contentKey == first.contentKey
        return PaneScene(first, second, previous, keepsFirst)
    }

    private fun panesOf(entries: List<NavEntry<AppRoute>>): Pair<NavEntry<AppRoute>, NavEntry<AppRoute>?>? {
        val top = entries.lastOrNull() ?: return null
        val info = top.metadata[PaneKey] ?: return null
        if (info.role == PaneRole.FULL_WINDOW) return null
        if (!info.stackRoot) {
            for (index in entries.lastIndex - 1 downTo 0) {
                val under = entries[index].metadata[PaneKey] ?: break
                if (under.role == PaneRole.LIST) return entries[index] to top
                if (under.role == PaneRole.FULL_WINDOW || under.stackRoot) break
            }
        }
        return if (info.role == PaneRole.LIST) top to null else null
    }
}

/**
 * The [first] pane and the [second] one, or the first one's placeholder. [backKeepsFirstPane]: Back closes the second
 * pane in place (the previous scene has the same first pane), so the shell previews it on the pane, not on the scene.
 */
internal class PaneScene(
    private val first: NavEntry<AppRoute>,
    private val second: NavEntry<AppRoute>?,
    override val previousEntries: List<NavEntry<AppRoute>>,
    val backKeepsFirstPane: Boolean,
) : Scene<AppRoute> {
    override val key: Any = first.contentKey
    override val entries: List<NavEntry<AppRoute>> = listOfNotNull(first, second)
    override val content: @Composable () -> Unit = { PanePair(first, second, backKeepsFirstPane) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PaneScene) return false
        return first == other.first && second == other.second && previousEntries == other.previousEntries
    }

    override fun hashCode(): Int = listOf(first, second, previousEntries).hashCode()

    override fun toString(): String = "PaneScene(first=${first.contentKey}, second=${second?.contentKey})"
}

/**
 * The pair after the rail and above the chrome, which stay uncovered: the first pane at half the width, up to
 * [FirstPaneMaxWidth], a divider and the second pane, each with its own header. The second pane crossfades when it
 * changes, never pushes; a predictive Back that keeps the first pane dissolves it in place.
 */
@Composable
private fun PanePair(first: NavEntry<AppRoute>, second: NavEntry<AppRoute>?, backKeepsFirstPane: Boolean) {
    val rail = LocalTabChromeWidth.current
    val chrome = LocalTabChromeHeight.current
    val back = LocalShellBack.current
    val secondPane = updateTransition(second, label = "secondPane")
    val settled = secondPane.currentState == secondPane.targetState
    LaunchedEffect(settled) { if (settled) back?.settleInPlace() }
    val placeholder = first.metadata[PaneKey]?.placeholder ?: PanePlaceholder.Generic
    Layout(
        content = {
            CompositionLocalProvider(
                LocalTabChromeWidth provides 0.dp,
                LocalTabChromeHeight provides 0.dp,
                LocalPaneSlot provides PaneSlot.FIRST.takeIf { second != null },
                LocalFirstPane provides (second != null),
            ) {
                Box(Modifier.testTag(ShellTags.FIRST_PANE).consumeWindowInsets(WindowInsets.navigationBars)) {
                    first.Content()
                }
            }
            VerticalDivider(color = ItmoTheme.colorScheme.outlineVariant)
            secondPane.AnimatedContent(
                Modifier.testTag(ShellTags.SECOND_PANE).consumeWindowInsets(WindowInsets.navigationBars),
                transitionSpec = {
                    if (back?.release?.inPlace == true) {
                        // The pane Back closed dissolves over what comes back under it (ShellBack).
                        (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished)
                            .apply { targetContentZIndex = -1f }
                    } else {
                        val enter = tween<Float>(FADE_IN_MILLIS, FADE_OUT_MILLIS, LinearOutSlowInEasing)
                        fadeIn(enter) togetherWith fadeOut(tween(FADE_OUT_MILLIS, easing = FastOutLinearInEasing))
                    }
                },
                contentKey = { it?.contentKey },
            ) { entry ->
                if (entry == null) {
                    EmptyPane(
                        painterResource(placeholder.icon.drawable),
                        UiText.Res(placeholder.text).asString(),
                        Modifier.testTag(ShellTags.PLACEHOLDER),
                    )
                } else {
                    CompositionLocalProvider(
                        LocalPaneSlot provides PaneSlot.SECOND,
                        LocalPaneExit provides transition.takeIf { backKeepsFirstPane },
                    ) {
                        Box(Modifier.fillMaxSize()) { entry.Content() }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val start = rail.roundToPx()
        val width = (constraints.maxWidth - start).coerceAtLeast(0)
        val height = (constraints.maxHeight - chrome.roundToPx()).coerceAtLeast(0)
        val line = DividerWidth.roundToPx()
        val firstWidth = min(FirstPaneMaxWidth.roundToPx(), (width - line) / 2).coerceAtLeast(0)
        val secondWidth = (width - line - firstWidth).coerceAtLeast(0)
        val (firstPane, divider, secondPaneArea) = measurables
        val placeables = listOf(
            firstPane.measure(Constraints.fixed(firstWidth, height)),
            divider.measure(Constraints.fixed(line, height)),
            secondPaneArea.measure(Constraints.fixed(secondWidth, height)),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            var x = start
            placeables.forEach {
                it.placeRelative(x, 0)
                x += it.width
            }
        }
    }
}

/**
 * The first pane's widest: half of an unfolded book beside the rail (about 370 dp) and of a small tablet, the widest
 * phone width (412 dp) on a larger one, where the second pane takes the rest and caps its content at 640 dp.
 */
internal val FirstPaneMaxWidth = 412.dp
private val DividerWidth = 1.dp
private const val FADE_OUT_MILLIS = 90
private const val FADE_IN_MILLIS = 210
