package dev.alllexey.itmowidgets.feature.sport

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

// The week strip keeps its days under 48 dp wide at 320 dp, exempt from ATF 48 dp targets.
@PreviewScreenshots(narrowTouchTargetExemptions = ["SportScreen_sign"])
class SportScreenshotTest : PreviewScreenshotTest()
