package dev.alllexey.itmowidgets.feature

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

/**
 * Every account feature (auth, onboarding, me, connections, web, update) keeps its previews under `feature`. Профиль
 * is a tab root: also captured in the foldable windows.
 */
@PreviewScreenshots(foldables = ["MeScreen_full"])
class AccountScreenshotTest : PreviewScreenshotTest()
