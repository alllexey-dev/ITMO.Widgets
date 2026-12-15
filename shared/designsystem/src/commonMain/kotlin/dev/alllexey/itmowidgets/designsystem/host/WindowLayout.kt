package dev.alllexey.itmowidgets.designsystem.host

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf

/** A window's width in Material's window size classes: below 600 dp, below 840 dp, from 840 dp (ADR 0045). */
enum class WindowWidthClass { COMPACT, MEDIUM, EXPANDED }

/** A window's height in Material's window size classes: below 480 dp, below 900 dp, from 900 dp (ADR 0045). */
enum class WindowHeightClass { COMPACT, MEDIUM, EXPANDED }

/** Where the shell puts the tabs: a bottom bar, or a rail at the start side (ADR 0045). */
enum class TabNavigation { BAR, RAIL }

/**
 * The window the screens are laid out in, as plain size classes: the Android shell derives it from the window size
 * class of `currentWindowAdaptiveInfo` and provides it as [LocalWindowLayout], so shared code never sees an
 * `androidx.window` type. The breakpoints and what changes at each are ADR 0045.
 */
@Immutable
data class WindowLayout(val width: WindowWidthClass, val height: WindowHeightClass) {

    /**
     * The tabs go to a rail at an expanded width that is not also of a compact height: an unfolded book-style
     * foldable or a tablet, never a phone in landscape (a large one is 850-930 dp wide, but under 480 dp tall).
     */
    val tabNavigation: TabNavigation
        get() = if (width == WindowWidthClass.EXPANDED && height != WindowHeightClass.COMPACT) {
            TabNavigation.RAIL
        } else {
            TabNavigation.BAR
        }

    companion object {
        const val MEDIUM_WIDTH_DP = 600
        const val EXPANDED_WIDTH_DP = 840
        const val MEDIUM_HEIGHT_DP = 480
        const val EXPANDED_HEIGHT_DP = 900

        /** A phone in portrait: what a composition outside the shell (a preview, a kit test) gets. */
        val Phone = WindowLayout(WindowWidthClass.COMPACT, WindowHeightClass.MEDIUM)

        /** The classes of a window [widthDp] wide and [heightDp] tall; a lower bound belongs to the larger class. */
        fun of(widthDp: Int, heightDp: Int): WindowLayout = WindowLayout(
            width = when {
                widthDp >= EXPANDED_WIDTH_DP -> WindowWidthClass.EXPANDED
                widthDp >= MEDIUM_WIDTH_DP -> WindowWidthClass.MEDIUM
                else -> WindowWidthClass.COMPACT
            },
            height = when {
                heightDp >= EXPANDED_HEIGHT_DP -> WindowHeightClass.EXPANDED
                heightDp >= MEDIUM_HEIGHT_DP -> WindowHeightClass.MEDIUM
                else -> WindowHeightClass.COMPACT
            },
        )
    }
}

/** The [WindowLayout] of the window the composition is in; the Android shell provides it, the default is a phone. */
val LocalWindowLayout = compositionLocalOf { WindowLayout.Phone }
