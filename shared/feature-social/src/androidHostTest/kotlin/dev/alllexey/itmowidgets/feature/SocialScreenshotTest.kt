package dev.alllexey.itmowidgets.feature

import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshotTest
import dev.alllexey.itmowidgets.testkit.screenshot.PreviewScreenshots

// One package up from `feature.social`: the scan covers every preview of the module.
// The person cards that show contact lines: each line (and `Ещё 3 контакта` among them) is a button as dense as a
// plain fact, below ATF's 48 dp targets on purpose (docs/design.md, the person card's exceptions). The other cards
// keep the check. A prefix covers every preview that starts with it (`friend` and `friend-contacts`).
@PreviewScreenshots(
    denseTouchTargetExemptions = [
        "UserProfileScreen_student",
        "UserProfileScreen_friend",
        "UserProfileScreen_teacher",
        "UserProfileScreen_teaches-you",
        "UserProfileScreen_outgoing",
        "UserProfileScreen_long-name",
    ],
)
class SocialScreenshotTest : PreviewScreenshotTest()
