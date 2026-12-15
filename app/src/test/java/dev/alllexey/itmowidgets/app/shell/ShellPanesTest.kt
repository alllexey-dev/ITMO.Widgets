package dev.alllexey.itmowidgets.app.shell

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import dev.alllexey.itmowidgets.core.navigation.AppRoute
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.ShellSurface
import dev.alllexey.itmowidgets.designsystem.components.bars.AppTopBar
import dev.alllexey.itmowidgets.designsystem.components.bars.AppTopBarBack
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Two panes on a wide window (ADR 0045): a list beside its placeholder, the pair, the deep stack, Back and the
 * predictive Back, a sheet and a full-window screen over a pair, fold and unfold. The entries are synthetic: each
 * screen has a top bar with a back arrow named after it and buttons that open through the navigator it was given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class, qualifiers = ShellPanesTest.EXPANDED)
class ShellPanesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navigator: Nav3AppNavigator

    private fun show() {
        compose.runOnUiThread {
            compose.activity.setContent {
                navigator = rememberNav3AppNavigator()
                ItmoTheme { ShellContent(navigator, registry, ShellSurface.Tabs(demoBanner = false), onDemoSignIn = {}) }
            }
        }
        compose.waitForIdle()
    }

    private fun act(block: Nav3AppNavigator.() -> Unit) {
        compose.runOnIdle { navigator.block() }
        compose.waitForIdle()
    }

    private fun click(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun pressBack() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun recreateAt(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        compose.activityRule.scenario.recreate()
        show()
    }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag).getBoundsInRoot().toRect()

    private fun window(): Rect = compose.onRoot().getBoundsInRoot().toRect()

    private fun DpRect.toRect() = Rect(left.value, top.value, right.value, bottom.value)

    private fun overlays(): List<AppRoute> = compose.runOnIdle { navigator.state.overlays }

    private fun assertPair(first: String, second: String) {
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertIsDisplayed()
        compose.onNodeWithTag(first).assertIsDisplayed()
        compose.onNodeWithTag(second).assertIsDisplayed()
        assertTrue("$first is in the first pane", bounds(first).right <= bounds(ShellTags.FIRST_PANE).right + 0.5f)
        assertTrue("$second is in the second pane", bounds(second).left >= bounds(ShellTags.SECOND_PANE).left - 0.5f)
    }

    @Test
    fun aListSitsBesideItsPlaceholderAfterTheRail() {
        show()
        click(ShellTags.tab(AppTab.RECORDBOOK))

        val rail = bounds(ShellTags.RAIL)
        val first = bounds(ShellTags.FIRST_PANE)
        val second = bounds(ShellTags.SECOND_PANE)
        val window = window()
        assertEquals("the list starts after the rail", rail.right, first.left, 0.5f)
        assertEquals("half of the width beside the rail", (window.width - rail.width - 1f) / 2, first.width, 1f)
        assertEquals("the placeholder reaches the window's end", window.right, second.right, 0.5f)
        compose.onNodeWithTag("list:RECORDBOOK").assertIsDisplayed()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
        val text = compose.onNode(hasParent(hasTestTag(ShellTags.PLACEHOLDER)))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .fetchSemanticsNode().config[SemanticsProperties.Text]
        assertEquals("the placeholder reads as one text: $text", 1, text.size)
        compose.onNodeWithTag(ShellTags.RAIL, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.HideFromAccessibility))
        assertEquals(emptyList<AppRoute>(), overlays())
    }

    @Test
    fun todayAndSportStayAloneBesideTheRail() {
        show()
        compose.onNodeWithTag("list:HOME").assertIsDisplayed()
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
        click(ShellTags.tab(AppTab.SPORT))
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertDoesNotExist()
    }

    @Test
    fun aScreenOpenedFromTheListTakesThePlaceholdersPlaceAndBackBringsItBack() {
        show()
        click(ShellTags.tab(AppTab.RECORDBOOK))
        val list = bounds(ShellTags.FIRST_PANE)

        click("open:RECORDBOOK:A")

        assertPair("list:RECORDBOOK", "screen:settings:A")
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertDoesNotExist()
        assertEquals("the list stays where it was", list, bounds(ShellTags.FIRST_PANE))
        compose.onNodeWithTag("back:A").assertIsDisplayed()
        compose.onNodeWithTag(ShellTags.RAIL, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.HideFromAccessibility))

        click("open:RECORDBOOK:B")
        assertEquals("another one from the list replaces it", listOf<AppRoute>(AppRoutes.Settings("B")), overlays())
        assertPair("list:RECORDBOOK", "screen:settings:B")

        click("back:B")
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
        click("open:RECORDBOOK:A")
        pressBack()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
        assertEquals(emptyList<AppRoute>(), overlays())
        pressBack()
        compose.runOnIdle { assertEquals(AppTab.START, navigator.tab) }
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
    }

    /**
     * Профиль -> Настройки -> a page -> a sub-page: the first pane is the nearest list under the top screen, so the
     * sub-page takes the page's place beside Настройки, and Back walks the stack back one screen at a time.
     */
    @Test
    fun theDeepStackKeepsTheNearestListAndBackWalksItBack() {
        show()
        click(ShellTags.tab(AppTab.ME))
        click("open:ME:ROOT")
        assertPair("list:ME", "screen:settings:ROOT")
        compose.onNodeWithTag("back:ROOT").assertIsDisplayed()

        click("open:ROOT:A")
        assertPair("screen:settings:ROOT", "screen:settings:A")
        compose.onNodeWithTag("back:ROOT").assertDoesNotExist()
        compose.onNodeWithTag("back:A").assertIsDisplayed()

        click("open:A:B")
        assertPair("screen:settings:ROOT", "screen:settings:B")
        assertEquals(
            listOf<AppRoute>(AppRoutes.Settings(), AppRoutes.Settings("A"), AppRoutes.Settings("B")),
            overlays(),
        )

        pressBack()
        assertPair("screen:settings:ROOT", "screen:settings:A")
        pressBack()
        assertPair("list:ME", "screen:settings:ROOT")
        pressBack()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
        compose.onNodeWithTag("list:ME").assertIsDisplayed()
    }

    @Test
    fun aSheetLiesOverThePairAndBackClosesItFirst() {
        show()
        click(ShellTags.tab(AppTab.RECORDBOOK))
        click("open:RECORDBOOK:A")

        act { open(AppRoutes.IcsExport) }

        compose.onNodeWithTag(BottomSheetSceneStrategy.tag(AppRoutes.IcsExport.toString())).assertExists()
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertExists()
        compose.onNodeWithTag("screen:settings:A").assertExists()
        compose.runOnIdle {
            val sheet = ShadowDialog.getShownDialogs().last { it.isShowing } as ComponentDialog
            sheet.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
        compose.onNodeWithTag(BottomSheetSceneStrategy.tag(AppRoutes.IcsExport.toString())).assertDoesNotExist()
        assertEquals(listOf<AppRoute>(AppRoutes.Settings("A")), overlays())
        assertPair("list:RECORDBOOK", "screen:settings:A")
    }

    @Test
    fun aFullWindowScreenFromAPairCoversTheWindowAndBackRestoresThePair() {
        show()
        click(ShellTags.tab(AppTab.RECORDBOOK))
        click("open:RECORDBOOK:A")

        click("map:A")

        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
        val map = AppRoutes.CampusMap()
        assertEquals(window(), bounds(ShellTags.overlay(map.toString())))
        compose.onNodeWithTag(ShellTags.RAIL, useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
        pressBack()
        assertPair("list:RECORDBOOK", "screen:settings:A")
    }

    @Test
    fun foldingTurnsThePairIntoAPushAndUnfoldingPairsItAgain() {
        show()
        click(ShellTags.tab(AppTab.ME))
        click("open:ME:ROOT")
        click("open:ROOT:A")
        val stack = overlays()

        recreateAt(COMPACT)
        assertEquals("the stack keeps its shape", stack, overlays())
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
        compose.onNodeWithTag("screen:settings:A").assertIsDisplayed()
        compose.onNodeWithTag("screen:settings:ROOT").assertDoesNotExist()
        compose.onNodeWithTag("back:A").assertIsDisplayed()
        assertEquals(window(), bounds(ShellTags.overlay(AppRoutes.Settings("A").toString())))

        recreateAt(EXPANDED)
        assertEquals(stack, overlays())
        assertPair("screen:settings:ROOT", "screen:settings:A")

        recreateAt(COMPACT)
        pressBack()
        compose.onNodeWithTag("screen:settings:ROOT").assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(ShellTags.BAR).assertIsDisplayed()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertDoesNotExist()
        compose.onNodeWithTag("list:ME").assertIsDisplayed()

        recreateAt(EXPANDED)
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun aPredictiveBackShrinksOnlyTheSecondPaneAndKeepsTheList() {
        show()
        click(ShellTags.tab(AppTab.RECORDBOOK))
        click("open:RECORDBOOK:A")
        val first = bounds(ShellTags.FIRST_PANE)
        val second = bounds(ShellTags.SECOND_PANE)
        val screen = { compose.onNodeWithTag(ShellTags.overlay(AppRoutes.Settings("A").toString())).fetchSemanticsNode() }

        dragBack(HALF)

        val shrunk = screen().boundsInRoot
        assertTrue("the second pane shrinks: $shrunk", shrunk.width < second.width && shrunk.width > second.width * 0.85f)
        assertTrue("within its pane: $shrunk", shrunk.left >= second.left)
        assertEquals("the list stands still", first, bounds(ShellTags.FIRST_PANE))

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(second.width, screen().boundsInRoot.width, 0.5f)
        assertEquals(listOf<AppRoute>(AppRoutes.Settings("A")), overlays())

        dragBack(HALF)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<AppRoute>(), overlays())
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
        compose.onNodeWithTag("screen:settings:A").assertDoesNotExist()
        assertEquals(first, bounds(ShellTags.FIRST_PANE))

        // A later Back by the button closes the next second pane without the old gesture's frame.
        click("open:RECORDBOOK:B")
        pressBack()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun aPhoneShowsOneScreenAtATime() {
        recreateAt(COMPACT)
        click(ShellTags.tab(AppTab.RECORDBOOK))
        compose.onNodeWithTag(ShellTags.FIRST_PANE).assertDoesNotExist()
        compose.onNodeWithTag(ShellTags.PLACEHOLDER).assertDoesNotExist()

        click("open:RECORDBOOK:A")
        compose.onNodeWithTag("list:RECORDBOOK").assertDoesNotExist()
        assertEquals(window(), bounds(ShellTags.overlay(AppRoutes.Settings("A").toString())))
    }

    private fun dragBack(progress: Float) {
        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnIdle {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
    }

    companion object {
        /** An unfolded book-style inner screen and the phone it folds back into (the screenshot captures' sizes). */
        const val EXPANDED = "+w840dp-h700dp-land"
        const val COMPACT = "+w411dp-h891dp-port"
        private const val HALF = 0.5f

        /**
         * Tab roots with a list and two buttons that open settings pages A and B; settings pages with a back arrow
         * named after the page, a button that opens the next page and one that opens the campus map.
         */
        private val registry = entryRegistry {
            entry<AppRoutes.TabRoot> { key, navigator ->
                Column(Modifier.fillMaxSize().testTag("list:${key.tab}")) {
                    Text(key.tab.name)
                    Button({ navigator.open(AppRoutes.Settings("A")) }, Modifier.testTag("open:${key.tab}:A")) { Text("A") }
                    Button({ navigator.open(AppRoutes.Settings("B")) }, Modifier.testTag("open:${key.tab}:B")) { Text("B") }
                    Button({ navigator.open(AppRoutes.Settings()) }, Modifier.testTag("open:${key.tab}:ROOT")) { Text("S") }
                }
            }
            entry<AppRoutes.Settings> { key, navigator -> SettingsPage(key, navigator) }
            entry<AppRoutes.CampusMap> { _, _ -> Text("map", Modifier.fillMaxSize()) }
            entry<AppRoutes.IcsExport> { _, _ -> Text("ics") }
        }

        @Composable
        private fun SettingsPage(key: AppRoutes.Settings, navigator: Nav3AppNavigator) {
            val next = when (key.page) {
                AppRoutes.Settings.ROOT_PAGE -> "A"
                "A" -> "B"
                else -> "C"
            }
            Column(Modifier.fillMaxSize().testTag("screen:settings:${key.page}")) {
                AppTopBar(
                    key.page,
                    navigation = {
                        AppTopBarBack("back ${key.page}", { navigator.close(key) }, Modifier.testTag("back:${key.page}"))
                    },
                )
                Button({ navigator.open(AppRoutes.Settings(next)) }, Modifier.testTag("open:${key.page}:$next")) {
                    Text(next)
                }
                Button({ navigator.open(AppRoutes.CampusMap()) }, Modifier.testTag("map:${key.page}")) { Text("map") }
            }
        }
    }
}
