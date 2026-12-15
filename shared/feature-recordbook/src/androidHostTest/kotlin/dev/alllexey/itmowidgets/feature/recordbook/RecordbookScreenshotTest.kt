package dev.alllexey.itmowidgets.feature.recordbook

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

// Зачётка is a tab root: also captured in the foldable windows; a subject's pager in the wide one.
@PreviewScreenshots(foldables = ["RecordbookScreen_semester"], wide = ["RecordbookSubjectScreen_scores-bars"])
class RecordbookScreenshotTest : PreviewScreenshotTest()
