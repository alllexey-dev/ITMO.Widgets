package dev.alllexey.itmowidgets.designsystem.components.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.width
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ItmoNavigationRailTest {
    @Test
    fun tabsAreNamedSelectableTargetsAndEveryOneShowsItsLabel() = runComposeUiTest {
        var selected by mutableIntStateOf(0)
        setContent {
            ItmoTheme {
                ItmoNavigationRail(Modifier.testTag(RAIL)) {
                    LABELS.forEachIndexed { index, label ->
                        ItmoNavigationRailItem(
                            selected = index == selected,
                            onClick = { selected = index },
                            label = label,
                            icon = ColorPainter(Color.Gray),
                            selectedIcon = ColorPainter(Color.Black),
                        )
                    }
                }
            }
        }

        onNodeWithText(SPORT).performClick()

        onNodeWithText(SPORT).assertIsSelected()
        onNodeWithText(HOME).assertIsNotSelected()
        LABELS.forEach { onNodeWithText(it, useUnmergedTree = true).assertExists() }
        assertTouchTargets()
        assertEquals(NavigationRailTokens.Width, onNodeWithTag(RAIL).getBoundsInRoot().width)
    }

    private companion object {
        const val RAIL = "rail"
        const val HOME = "Сегодня"
        const val SPORT = "Спорт"
        val LABELS = listOf(HOME, "Расписание", "Зачётка", SPORT, "Профиль")
    }
}
