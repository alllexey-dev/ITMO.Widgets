package dev.alllexey.itmowidgets.feature.recordbook.ui.subject

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.width
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.recordbook.presentation.SubjectTab
import dev.alllexey.itmowidgets.feature.recordbook.ui.preview.RecordbookSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+w320dp-h640dp")
class SubjectTabsTest {
    @Test
    fun theSubjectTabsFitEveryLabelEvenWhenSelected() = runComposeUiTest {
        var tab by mutableStateOf(SubjectTab.SCORES)
        var scale by mutableStateOf(1f)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = scale)) {
                ItmoTheme {
                    RecordbookSubjectScreen(RecordbookSamples.subject(tab), RecordbookSubjectActions(onSelectTab = { tab = it }))
                }
            }
        }

        val inTabs = hasAnyAncestor(hasTestTag(SubjectTestTags.TABS))
        val labels = listOf("Баллы", "Пары", "Материалы")
        for (size in listOf(1f, 1.3f)) {
            scale = size
            labels.forEachIndexed { index, label ->
                val option = onNode(inTabs and hasText(label))
                option.performClick()
                option.assertIsSelected()
                assertEquals(SubjectTab.entries[index], tab)
                for (title in labels) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    onNode(inTabs and hasText(title), useUnmergedTree = true)
                        .assertIsDisplayed().fetchSemanticsNode()
                        .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                    assertFalse(layouts.single().isLineEllipsized(0), "Truncated $title at $size with $label selected")
                }
            }
        }

        // The labels need more than the screen at 200%. The selected one must come into view on a page change.
        scale = 2f
        for (next in listOf(SubjectTab.MATERIALS, SubjectTab.SCORES, SubjectTab.MATERIALS)) {
            tab = next
            val option = onNode(inTabs and hasText(labels[next.ordinal]))
            option.assertIsSelected().assertIsDisplayed()
            assertTrue(option.getBoundsInRoot().width >= option.getUnclippedBoundsInRoot().width)
        }
    }
}
