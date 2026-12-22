package dev.alllexey.itmowidgets.core.navigation

import dev.alllexey.itmowidgets.core.text.AppIcon
import dev.alllexey.itmowidgets.shared.core.CoreStrings

/**
 * A destination of the shell. Every key is `@Serializable` and joins one polymorphic module
 * ([appRouteSerializersModule]), so feature modules can add their own keys and the back stacks survive process death;
 * non-JVM targets have no reflection, which is why the registration is explicit.
 *
 * The key alone tells the shell how to show it: [kind] picks the layer, [sheetPolicy] the sheet's behaviour,
 * [paneRole] and [panePlaceholder] where it goes on a wide window, and [exclusiveGroup] names keys that are
 * never shown at the same time.
 */
interface AppRoute {
    val kind: RouteKind

    /** How a [RouteKind.SHEET] opens and closes; null for every other kind. */
    val sheetPolicy: SheetPolicy? get() = null

    /**
     * How a tab root or a screen uses a wide window (ADR 0045): a screen is a [PaneRole.DETAIL] unless the key says
     * otherwise, a tab root says it itself; null for sheets, dialogs and gates, which keep their own layers.
     */
    val paneRole: PaneRole?
        get() = when (kind) {
            RouteKind.SCREEN -> PaneRole.DETAIL
            RouteKind.TAB_ROOT -> PaneRole.FULL_WINDOW
            RouteKind.GATE, RouteKind.SHEET, RouteKind.DIALOG -> null
        }

    /** A screen that draws up to the window's top edge and pads the status bar itself, as the map does; Android only. */
    val underStatusBar: Boolean get() = false

    /**
     * What the empty second pane says beside a [PaneRole.LIST] until something opens from it; null for the generic
     * [PanePlaceholder.Generic]. Only a list declares one.
     */
    val panePlaceholder: PanePlaceholder? get() = null

    /** Sheets and dialogs of one group replace nothing and open only while none of the group is shown. */
    val exclusiveGroup: String? get() = null
}

/** The layer a key is shown in. */
enum class RouteKind {
    /** A full-window surface without the bar (sign-in, first-run flow), chosen by [ShellGate], never pushed. */
    GATE,

    /** The root of a bottom tab, under the bar. */
    TAB_ROOT,

    /** A contextual screen in the overlay stack: full window above the bar, which keeps its size. */
    SCREEN,

    /** A bottom sheet above everything; [AppRoute.sheetPolicy] says how. */
    SHEET,

    /** An alert dialog above everything. */
    DIALOG,
}

/**
 * Where a tab root or a screen goes on a window wide enough for two panes (the rail's window, ADR 0045,
 * [ShellBackStack.panes]): the first pane is the nearest list under the top screen, the second pane the top screen,
 * or a [PanePlaceholder] while the list itself is on top. iOS ignores it.
 */
enum class PaneRole {
    /**
     * A list of things that open as screens (Зачётка, Профиль, Настройки, Друзья): the first pane, with a placeholder
     * beside it until something opens; opened from another list, it is that list's second pane first.
     */
    LIST,

    /** A screen opened from a list: the second pane beside the nearest list under it, the whole window without one. */
    DETAIL,

    /**
     * Never in a pair: a screen that keeps the whole window (the campus map, the browser, the update offer), or a tab
     * root that stays alone beside the rail because it opens sheets rather than screens (Сегодня, Спорт).
     */
    FULL_WINDOW,
}

/**
 * The empty second pane beside a [PaneRole.LIST]: [text] is the catalog key of one or two short lines (`Выберите
 * предмет...`), [icon] the quiet icon over it. It is not a route: it never enters the back stack.
 */
data class PanePlaceholder(val text: String, val icon: AppIcon) {
    companion object {
        /** The placeholder of a list that declares none. */
        val Generic = PanePlaceholder(CoreStrings.pane_placeholder_generic, AppIcon.WIDGETS)
    }
}

/**
 * How a sheet opens and who may close it: the shell maps it to the sheet scene, iOS to detents and
 * `interactiveDismissDisabled`.
 */
data class SheetPolicy(
    val height: Height = Height.FIT_CONTENT,
    val dismissal: Dismissal = Dismissal.FREE,
    val textInput: Boolean = false,
) {
    /** The three sheet sizes (docs/design.md "Sheets"); no sheet ever goes under the status bar. */
    enum class Height {
        /** As tall as the content, up to the whole height below the status bar; longer content scrolls. */
        FIT_CONTENT,

        /** [TALL_FRACTION] of the window, iOS's `.fraction(0.82)` detent. */
        TALL,

        /** The whole height below the status bar, also with short content: the details sheets and the friend selector. */
        FULL,
    }

    enum class Dismissal {
        /** Drag, Back and a tap outside close it. */
        FREE,

        /** A form that must not lose input: no drag, no tap outside, Back goes to the sheet's own question. */
        FORM,
    }

    companion object {
        /** The share of the window a [Height.TALL] sheet takes. */
        const val TALL_FRACTION: Float = 0.82f
    }
}
