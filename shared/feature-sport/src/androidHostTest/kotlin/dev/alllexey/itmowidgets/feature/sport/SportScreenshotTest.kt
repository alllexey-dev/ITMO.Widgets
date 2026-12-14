package dev.alllexey.itmowidgets.feature.sport

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

// The week strip keeps its days under 48 dp wide at 320 dp, exempt from ATF 48 dp targets. Спорт is a tab root: also
// captured in the foldable windows.
@PreviewScreenshots(narrowTouchTargetExemptions = ["SportScreen_sign"], foldables = ["SportScreen_my-active"])
class SportScreenshotTest : PreviewScreenshotTest()
