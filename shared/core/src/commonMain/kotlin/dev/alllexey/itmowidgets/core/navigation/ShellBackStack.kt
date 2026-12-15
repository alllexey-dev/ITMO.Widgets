package dev.alllexey.itmowidgets.core.navigation

import kotlinx.serialization.Serializable

/**
 * The shell's navigation state and its reducer (`docs/architecture.md` section Navigation). Immutable:
 * every command returns the next state, which the host keeps in saved state, so the tab, the overlays, the sheets and
 * the tab requests survive recreation and process death.
 *
 * Layers, bottom to top: the start tab's stack under any other [tab]'s, the selected [tab]'s own stack ([tabStack],
 * only its root), the [overlays] (pushed screens, full window over the bar, which keeps its place and is hidden from
 * accessibility while [coversBar]) and the [floating] sheets and dialogs. [requests] wait for their tab's root.
 *
 * A wide window shows the top screen beside the one under it ([panes], ADR 0045), so a screen below the top can open
 * another: what it opens replaces the screens above it ([open] with `from`). The stack keeps one shape at every width;
 * on a phone only the top screen is shown, so only the top opens anything and nothing is replaced.
 */
@Serializable
data class ShellBackStack(
    val tab: AppTab = AppTab.START,
    val overlays: List<AppRoute> = emptyList(),
    val floating: List<AppRoute> = emptyList(),
    val requests: Map<AppTab, TabRequest> = emptyMap(),
    /**
     * The tab root or screen the [floating] layer was opened from while another screen stood above it: the first pane
     * of a pair. A screen the sheet opens (a person from the lesson sheet) goes beside it, as if that pane opened it.
     */
    val floatingOpener: AppRoute? = null,
) {
    /** What the display shows, bottom to top; Back pops it one entry at a time. */
    val entries: List<AppRoute> get() = shownTabs.flatMap(::tabStack) + overlays + floating

    /** The start tab, then the selected one if it is another. */
    val shownTabs: List<AppTab> get() = listOfNotNull(AppTab.START, tab.takeIf { it != AppTab.START })

    val coversBar: Boolean get() = overlays.isNotEmpty()

    /**
     * The two panes of a wide window, or null when it shows one screen (ADR 0045): the first pane is the nearest
     * [PaneRole.LIST] under the top screen in the tab's own stack (its root and the overlays), past
     * [PaneRole.DETAIL] screens; the second pane is the top screen, or the list's placeholder while the list itself is
     * on top. A [PaneRole.FULL_WINDOW] screen on top or in between shows alone. Sheets and dialogs lie over the pair.
     */
    val panes: Panes?
        get() {
            val stack = tabStack(tab) + overlays
            val top = stack.last()
            if (top.paneRole == PaneRole.FULL_WINDOW || top.paneRole == null) return null
            for (index in stack.lastIndex - 1 downTo 0) {
                when (stack[index].paneRole) {
                    PaneRole.LIST -> return Panes(stack[index], top)
                    PaneRole.DETAIL -> continue
                    PaneRole.FULL_WINDOW, null -> break
                }
            }
            return if (top.paneRole == PaneRole.LIST) Panes(top, second = null) else null
        }

    fun tabStack(tab: AppTab): List<AppRoute> = listOf(AppRoutes.TabRoot(tab))

    /** Selecting or reselecting a tab closes every overlay, sheet and dialog; the tab's own state stays. */
    fun select(tab: AppTab): ShellBackStack =
        copy(tab = tab, overlays = emptyList(), floating = emptyList(), floatingOpener = null)

    /**
     * A screen goes on the overlay stack and first closes the sheets and dialogs it was opened from. A sheet or a
     * dialog goes on top unless one of its class or of its [AppRoute.exclusiveGroup] is already shown. A tab root
     * selects its tab; a gate key is the [ShellGate]'s and opens nothing.
     *
     * [from] is the entry that opens [route], when known. A screen opened from below the top screen (the first pane
     * of a pair, or a sheet that pane opened) replaces the screens above that entry: another subject tapped in
     * Зачётка takes the second pane instead of stacking on the first subject.
     */
    fun open(route: AppRoute, from: AppRoute? = null): ShellBackStack = when (route.kind) {
        RouteKind.GATE -> this
        RouteKind.TAB_ROOT -> (route as? AppRoutes.TabRoot)?.let { select(it.tab) } ?: this
        RouteKind.SCREEN ->
            copy(overlays = overlaysUnder(from) + route, floating = emptyList(), floatingOpener = null)
        RouteKind.SHEET, RouteKind.DIALOG -> when {
            floating.any(route::excludes) -> this
            floating.isNotEmpty() -> copy(floating = floating + route)
            else -> copy(floating = listOf(route), floatingOpener = from?.takeIf(::isBelowTop))
        }
    }

    /** The overlays a screen opened [from] an entry goes on: those up to that entry when it is below the top screen. */
    private fun overlaysUnder(from: AppRoute?): List<AppRoute> {
        val opener = if (from?.kind == RouteKind.SHEET || from?.kind == RouteKind.DIALOG) floatingOpener else from
        return when {
            opener == null || !isBelowTop(opener) -> overlays
            opener == AppRoutes.TabRoot(tab) -> emptyList()
            else -> overlays.take(overlays.lastIndexOf(opener) + 1)
        }
    }

    /** [route] is the shown tab's root or a screen with another screen above it. */
    private fun isBelowTop(route: AppRoute): Boolean = when (route) {
        AppRoutes.TabRoot(tab) -> overlays.isNotEmpty()
        else -> overlays.lastIndexOf(route) in 0 until overlays.lastIndex
    }

    /** Back: the top sheet or dialog, then the top overlay, then another tab goes to the start; null leaves the app. */
    fun back(): ShellBackStack? = when {
        floating.isNotEmpty() -> copy(floating = floating.dropLast(1))
        overlays.isNotEmpty() -> copy(overlays = overlays.dropLast(1))
        tab != AppTab.START -> select(AppTab.START)
        else -> null
    }

    /** Closes [route] where it is, for a sheet, dialog or screen that closes itself; unknown keys change nothing. */
    fun close(route: AppRoute): ShellBackStack = when {
        route in floating -> copy(floating = floating.withoutLast(route))
        route in overlays -> copy(overlays = overlays.withoutLast(route), floating = emptyList())
        else -> this
    }

    /** Closes the whole contextual stack at once, for a screen that hands the window over. */
    fun dismissOverlays(): ShellBackStack = copy(overlays = emptyList(), floating = emptyList(), floatingOpener = null)

    /** Runs an entry route whose tab is selectable: tab, overlay, request, alert; the host starts its activity. */
    fun apply(route: EntryRoute): ShellBackStack {
        var next = select(route.tab)
        route.overlay?.let { next = next.open(it) }
        route.request?.let { next = next.request(it) }
        route.alert?.let { next = next.open(it) }
        return next
    }

    /** Keeps [request] for its tab's root; a newer request for the same tab replaces the older one. */
    fun request(request: TabRequest): ShellBackStack = copy(requests = requests + (request.tab to request))

    /** The request waiting for [tab]'s root, read before [consume]. */
    fun pendingRequest(tab: AppTab): TabRequest? = requests[tab]

    /** The root of [tab] handled its request; it is never handed out again. */
    fun consume(tab: AppTab): ShellBackStack = copy(requests = requests - tab)
}

/** The [first] pane and the [second] one beside it; a null [second] is the first one's placeholder. */
data class Panes(val first: AppRoute, val second: AppRoute?)

private fun AppRoute.excludes(shown: AppRoute): Boolean =
    shown::class == this::class || (exclusiveGroup != null && shown.exclusiveGroup == exclusiveGroup)

private fun List<AppRoute>.withoutLast(route: AppRoute): List<AppRoute> {
    val index = lastIndexOf(route)
    return filterIndexed { i, _ -> i != index }
}
