package dev.alllexey.itmowidgets.feature.messages.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.alllexey.itmowidgets.designsystem.theme.ItmoTheme
import dev.alllexey.itmowidgets.feature.messages.presentation.IsuMessagesSamples
import dev.alllexey.itmowidgets.testkit.RobolectricTestRunner
import dev.alllexey.itmowidgets.testkit.RunWith
import kotlin.test.Test
import kotlin.test.assertEquals
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class IsuMessagesScreenTest {

    @Test
    @Config(qualifiers = "+w320dp-h360dp")
    fun aLongSubjectScrollsWithTheMessageAndLeavesAttachmentsReachable() = runComposeUiTest {
        val sample = IsuMessagesSamples.Opened
        val subject = "Расписание консультаций перед рубежным контролем ".repeat(5).trim()
        val message = requireNotNull(sample.opened).copy(subject = subject)
        var downloaded: String? = null
        setContent {
            ItmoTheme {
                IsuMessagesScreen(sample.copy(opened = message), IsuMessagesActions(onAttachment = { downloaded = it }))
            }
        }

        val detail = hasTestTag(IsuMessagesTestTags.DETAIL)
        onNode(hasText(subject) and isHeading() and hasAnyAncestor(detail)).assertIsDisplayed()
        val file = message.attachments.first()
        onNodeWithTag(IsuMessagesTestTags.DETAIL).performScrollToNode(hasText(file.name))
        onNodeWithText(file.name).performClick()
        assertEquals(file.id, downloaded)
    }
}
