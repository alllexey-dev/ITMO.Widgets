package dev.alllexey.itmowidgets.designsystem.components.controls

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ColorSource
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ItmoSwitchTest {
    @Test
    fun aSwitchTogglesAsASwitch() = runComposeUiTest {
        var checked by mutableStateOf(true)
        setContent {
            ItmoTheme {
                ItmoSwitch(checked, onCheckedChange = { checked = it }, Modifier.testTag(TAG))
            }
        }

        onNodeWithTag(TAG)
            .assert(isToggleable())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOn()
            .performClick()
            .assertIsOff()
        assertTouchTargets()
    }

    @Test
    fun aSwitchWithoutACallbackLeavesTheToggleToItsRow() = runComposeUiTest {
        setContent {
            ItmoTheme { ItmoSwitch(checked = true, onCheckedChange = null, Modifier.testTag(TAG)) }
        }

        onNodeWithTag(TAG).assert(isToggleable().not())
    }

    @Test
    fun theEnabledCheckIsVisibleInsideTheThumbInBothThemes() = runComposeUiTest {
        val sources = listOf(ColorSource.Static, ColorSource.Seed(0xff228844.toInt()))
        setContent {
            Column {
                for (dark in listOf(false, true)) {
                    sources.forEachIndexed { index, source ->
                        ItmoTheme(dark = dark, colorSource = source) {
                            ItmoSwitch(checked = true, onCheckedChange = null, Modifier.testTag("$TAG-$dark-$index"))
                        }
                    }
                }
            }
        }
        for (dark in listOf(false, true)) {
            for (index in sources.indices) {
                val pixels = onNodeWithTag("$TAG-$dark-$index").captureToImage().toPixelMap()
                // Sample only the interior: the track must not be mistaken for a check.
                val x = pixels.width * 36 / 52
                val y = pixels.height / 2
                val radius = pixels.width / 10
                var low = 1f
                var high = 0f
                for (i in x - radius..x + radius) for (j in y - radius..y + radius) {
                    val luminance = pixels[i, j].luminance()
                    low = minOf(low, luminance)
                    high = maxOf(high, luminance)
                }
                val contrast = (high + 0.05f) / (low + 0.05f)
                assertTrue(contrast >= 3f, "thumb contrast $contrast, dark=$dark, source=$index")
            }
        }
    }

    private companion object {
        const val TAG = "switch"
    }
}
