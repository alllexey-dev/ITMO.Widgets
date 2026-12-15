package dev.alllexey.itmowidgets.designsystem.host

import kotlin.test.Test
import kotlin.test.assertEquals

class WindowLayoutTest {

    @Test
    fun widthClassesStartAtTheirBreakpoint() {
        assertEquals(WindowWidthClass.COMPACT, WindowLayout.of(599, 800).width)
        assertEquals(WindowWidthClass.MEDIUM, WindowLayout.of(600, 800).width)
        assertEquals(WindowWidthClass.MEDIUM, WindowLayout.of(839, 800).width)
        assertEquals(WindowWidthClass.EXPANDED, WindowLayout.of(840, 800).width)
    }

    @Test
    fun heightClassesStartAtTheirBreakpoint() {
        assertEquals(WindowHeightClass.COMPACT, WindowLayout.of(400, 479).height)
        assertEquals(WindowHeightClass.MEDIUM, WindowLayout.of(400, 480).height)
        assertEquals(WindowHeightClass.MEDIUM, WindowLayout.of(400, 899).height)
        assertEquals(WindowHeightClass.EXPANDED, WindowLayout.of(400, 900).height)
    }

    @Test
    fun theTabsGoToTheRailOnAnExpandedWidthThatIsNotAPhoneInLandscape() {
        val windows = mapOf(
            "phone" to WindowLayout.of(411, 891),
            "large phone in landscape" to WindowLayout.of(891, 411),
            "small phone in landscape" to WindowLayout.of(780, 360),
            "flip cover" to WindowLayout.of(360, 374),
            "flip inner" to WindowLayout.of(360, 880),
            "flip inner in landscape" to WindowLayout.of(880, 360),
            "unfolded book in portrait" to WindowLayout.of(700, 840),
            "unfolded book" to WindowLayout.of(840, 700),
            "tablet in landscape" to WindowLayout.of(1280, 800),
        )
        val rail = windows.filterValues { it.tabNavigation == TabNavigation.RAIL }.keys

        assertEquals(setOf("unfolded book", "tablet in landscape"), rail)
    }

    @Test
    fun theDefaultIsAPhoneWithTheBar() {
        assertEquals(WindowLayout.of(411, 891), WindowLayout.Phone)
        assertEquals(TabNavigation.BAR, WindowLayout.Phone.tabNavigation)
    }
}
