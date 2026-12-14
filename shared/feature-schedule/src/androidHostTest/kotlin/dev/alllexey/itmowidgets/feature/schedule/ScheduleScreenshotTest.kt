package dev.alllexey.itmowidgets.feature.schedule

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

// Light, dark and the narrow phone. At 320 dp the week strip and the month grid are seven days across, narrower than
// ATF 48 dp targets: exempt there, as the sport strip. The feed is a tab root: also captured in the foldable windows.
@PreviewScreenshots(
    allAppearances = true,
    narrowTouchTargetExemptions = ["ScheduleFeed_", "ScheduleMonth_"],
    foldables = ["ScheduleFeed_today"],
)
class ScheduleScreenshotTest : PreviewScreenshotTest()
