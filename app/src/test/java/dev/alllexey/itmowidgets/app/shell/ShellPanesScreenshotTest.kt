package dev.alllexey.itmowidgets.app.shell

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.alllexey.itmowidgets.core.navigation.AppRoutes
import dev.alllexey.itmowidgets.core.navigation.AppTab
import dev.alllexey.itmowidgets.core.navigation.RecordbookSubjectArgs
import dev.alllexey.itmowidgets.core.navigation.ShellBackStack
import dev.alllexey.itmowidgets.core.navigation.ShellSurface
import dev.alllexey.itmowidgets.designsystem.AppScreenshotRule
import dev.alllexey.itmowidgets.designsystem.preview.ItmoPreview
import dev.alllexey.itmowidgets.designsystem.preview.LocalPreviewAppearance
import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance
import dev.alllexey.itmowidgets.feature.debug.ui.PreviewHostApplication
import dev.alllexey.itmowidgets.feature.me.ui.MeActions
import dev.alllexey.itmowidgets.feature.me.ui.MeScreen
import dev.alllexey.itmowidgets.feature.me.ui.preview.MeSamples
import dev.alllexey.itmowidgets.feature.recordbook.presentation.RecordbookBody
import dev.alllexey.itmowidgets.feature.recordbook.presentation.SubjectTab
import dev.alllexey.itmowidgets.feature.recordbook.ui.RecordbookActions
import dev.alllexey.itmowidgets.feature.recordbook.ui.RecordbookScreen
import dev.alllexey.itmowidgets.feature.recordbook.ui.preview.RecordbookSamples
import dev.alllexey.itmowidgets.feature.recordbook.ui.subject.RecordbookSubjectActions
import dev.alllexey.itmowidgets.feature.recordbook.ui.subject.RecordbookSubjectScreen
import dev.alllexey.itmowidgets.feature.schedule.ui.feed.ScheduleFeedActions
import dev.alllexey.itmowidgets.feature.schedule.ui.feed.ScheduleFeedScreen
import dev.alllexey.itmowidgets.feature.schedule.ui.preview.ScheduleSamples
import dev.alllexey.itmowidgets.feature.settings.ui.SettingsActions
import dev.alllexey.itmowidgets.feature.settings.ui.SettingsScreen
import dev.alllexey.itmowidgets.feature.settings.ui.preview.SettingsPreviewData
import dev.alllexey.itmowidgets.feature.social.ui.friends.FriendsActions
import dev.alllexey.itmowidgets.feature.social.ui.friends.FriendsScreen
import dev.alllexey.itmowidgets.feature.social.ui.preview.SocialSamples
import dev.alllexey.itmowidgets.feature.social.ui.profile.UserProfileActions
import dev.alllexey.itmowidgets.feature.social.ui.profile.UserProfileScreen
import dev.alllexey.itmowidgets.testkit.assertTouchTargets
import dev.alllexey.itmowidgets.testkit.screenshot.CaptureSize
import dev.alllexey.itmowidgets.testkit.screenshot.ShotsCompare
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Two panes on an unfolded book (ADR 0045) in `app/screenshots/ShellPane*_unfolded.png`: the real screens over their
 * preview samples in the shell, beside the rail. A list beside its placeholder (Зачётка), and a list with what it
 * opens: Зачётка and a subject, Расписание and a teacher's card from a lesson, Настройки and a page, Профиль and
 * Друзья. The unfolded window only, light: a phone shows these stacks one screen at a time, as the other captures do.
 * No preview renders them, so `references.txt` lists them.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(application = PreviewHostApplication::class)
class ShellPanesScreenshotTest(private val case: Case) {

    enum class Case(val base: String, val stack: ShellBackStack) {
        Placeholder("ShellPaneList", ShellBackStack(AppTab.RECORDBOOK)),
        Recordbook("ShellPaneRecordbook", ShellBackStack(AppTab.RECORDBOOK).open(Subject)),
        Schedule("ShellPaneSchedule", ShellBackStack(AppTab.SCHEDULE).open(AppRoutes.UserProfile(TEACHER))),
        Settings(
            "ShellPaneSettings",
            ShellBackStack(AppTab.ME).open(AppRoutes.Settings()).open(AppRoutes.Settings(ABOUT)),
        ),
        Profile("ShellPaneProfile", ShellBackStack(AppTab.ME).open(AppRoutes.Friends)),
    }

    private val appearance = PreviewAppearance.Unfolded

    private val window = object : ExternalResource() {
        override fun before() {
            CaptureSize().configure(appearance)
        }
    }

    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(window).around(compose)

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun capture() {
        val navigator = Nav3AppNavigator(case.stack)
        compose.setContent {
            CompositionLocalProvider(LocalPreviewAppearance provides appearance) {
                ItmoPreview { ShellContent(navigator, entries, ShellSurface.Tabs(demoBanner = false), onDemoSignIn = {}) }
            }
        }
        compose.waitForIdle()

        captureScreenRoboImage(AppScreenshotRule.appBaselines.file(case.base, appearance), ShotsCompare.options)
        // The screens' own targets are their modules' checks (with their exemptions); here the rail beside the panes.
        compose.assertTouchTargets(except = !hasAnyAncestor(hasTestTag(ShellTags.RAIL)))
    }

    companion object {
        private const val TEACHER = 100002
        private const val ABOUT = "ABOUT"
        private val Subject = AppRoutes.RecordbookSubject(RecordbookSubjectArgs(11, 1, 3, "2026/2027"))

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = Case.entries.map { arrayOf(it) }

        /** The tab roots and the screens of the cases, stateless over their preview samples. */
        private val entries = entryRegistry {
            entry<AppRoutes.TabRoot> { key, _ ->
                when (key.tab) {
                    AppTab.RECORDBOOK -> {
                        val state = RecordbookSamples.list("mid", "on")
                        // The sources sheet is a window of its own, as in the screen's previews.
                        val shown = (state.body as? RecordbookBody.Content)
                            ?.let { state.copy(body = it.copy(sources = null)) } ?: state
                        RecordbookScreen(RecordbookSamples.TITLE, shown, RecordbookActions())
                    }
                    AppTab.SCHEDULE -> ScheduleFeedScreen(ScheduleSamples.Feed, ScheduleFeedActions())
                    AppTab.ME -> MeScreen(MeSamples.full, showDebugTools = false, actions = MeActions())
                    AppTab.HOME, AppTab.SPORT -> Unit
                }
            }
            entry<AppRoutes.RecordbookSubject> { _, _ ->
                RecordbookSubjectScreen(
                    RecordbookSamples.subject(SubjectTab.SCORES, scores = "bars"),
                    RecordbookSubjectActions(),
                )
            }
            entry<AppRoutes.UserProfile> { _, _ ->
                UserProfileScreen(SocialSamples.card("teacher", teaches = "yes"), UserProfileActions())
            }
            entry<AppRoutes.Settings> { key, _ ->
                val state = if (key.page == ABOUT) SettingsPreviewData.About else SettingsPreviewData.Root
                SettingsScreen(state, SettingsActions())
            }
            entry<AppRoutes.Friends> { _, _ -> FriendsScreen(SocialSamples.friends("list"), FriendsActions()) }
        }
    }
}
