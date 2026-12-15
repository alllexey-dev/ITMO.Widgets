package dev.alllexey.itmowidgets.core.navigation

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The navigation scenarios on the model (tabs, overlays, Back), then the sheet, request and entry rules. */
class ShellBackStackTest {
    private val json = Json { serializersModule = appRouteSerializersModule() }

    @Test
    fun nestedSettingsNeverReplaceTheTabAndBackUncoversTheSameProfile() {
        val profile = ShellBackStack().select(AppTab.ME)
        val nested = profile.open(AppRoutes.Settings()).open(AppRoutes.Settings("PRIVACY"))

        assertEquals(AppTab.ME, nested.tab)
        assertEquals(
            listOf(
                AppRoutes.TabRoot(AppTab.HOME),
                AppRoutes.TabRoot(AppTab.ME),
                AppRoutes.Settings(),
                AppRoutes.Settings("PRIVACY"),
            ),
            nested.entries
        )
        assertTrue(nested.coversBar)
        val oneBack = nested.back()!!
        assertEquals(listOf(AppRoutes.Settings()), oneBack.overlays)
        assertEquals(profile, oneBack.back())
    }

    @Test
    fun everyTabChangeAndReselectionDiscardsTheWholeContextualHistory() {
        AppTab.entries.forEach { tab ->
            listOf(tab, AppTab.HOME, AppTab.ME).forEach { from ->
                val deep = ShellBackStack().select(from)
                    .open(AppRoutes.Friends)
                    .open(AppRoutes.UserProfile(100001))
                    .open(AppRoutes.ReportReview(RouteSamples.teacher, "review-1"))

                val selected = deep.select(tab)

                assertEquals(ShellBackStack(tab = tab), selected, "$from -> $tab")
            }
        }
    }

    @Test
    fun recreationRestoresTheOverlayDepthButTheNextTabSelectionDoesNot() {
        val deep = ShellBackStack().select(AppTab.ME).open(AppRoutes.Settings()).open(AppRoutes.Diagnostics)

        val restored = json.roundTrip(deep)

        assertEquals(listOf(AppRoutes.Settings(), AppRoutes.Diagnostics), restored.overlays)
        assertTrue(restored.select(AppTab.ME).overlays.isEmpty())
    }

    @Test
    fun theDebugSectionUsesTheSameOverlayAndAGateKeyClosesNothing() {
        val debug = ShellBackStack().select(AppTab.ME).open(AppRoutes.DebugTools)

        assertEquals(listOf(AppRoutes.DebugTools), debug.overlays)
        assertSame(debug, debug.open(AppRoutes.Auth))
        assertSame(debug, debug.open(AppRoutes.Onboarding))
    }

    @Test
    fun aTabChangeRightAfterAnOpenLeavesNothingAboveTheBar() {
        val opened = ShellBackStack().select(AppTab.ME).open(AppRoutes.Settings())

        assertFalse(opened.select(AppTab.SCHEDULE).coversBar)
        assertFalse(opened.open(AppRoutes.TabRoot(AppTab.SPORT)).coversBar)
    }

    @Test
    fun everyTabKeepsItsOwnStackAndRequestAcrossSwitchesAndRecreation() {
        var stack = ShellBackStack().request(TabRequest.SportLesson(42))
        AppTab.entries.forEach { tab -> stack = stack.select(tab) }
        val restored = json.roundTrip(stack)

        AppTab.entries.forEach { tab -> assertEquals(listOf(AppRoutes.TabRoot(tab)), restored.tabStack(tab)) }
        assertEquals(AppTab.ME, restored.tab)
        assertEquals(TabRequest.SportLesson(42), restored.pendingRequest(AppTab.SPORT))
    }

    @Test
    fun reselectingTheTabClosesItsSheetAndKeepsTheTab() {
        val picker = ShellBackStack().select(AppTab.SCHEDULE).open(AppRoutes.FriendSelector())

        assertEquals(listOf(AppRoutes.FriendSelector()), picker.floating)
        assertEquals(ShellBackStack(tab = AppTab.SCHEDULE), picker.select(AppTab.SCHEDULE))
    }

    @Test
    fun everyFullScreenKeyCoversTheBarAndSheetsAndDialogsDoNot() {
        RouteSamples.ofKind(RouteKind.SCREEN).forEach { screen ->
            assertTrue(ShellBackStack().open(screen).coversBar, "$screen")
        }
        (RouteSamples.ofKind(RouteKind.SHEET) + RouteSamples.ofKind(RouteKind.DIALOG)).forEach { floating ->
            val opened = ShellBackStack().open(floating)
            assertFalse(opened.coversBar, "$floating")
            assertEquals(listOf(floating), opened.floating)
        }
    }

    @Test
    fun backFromAnotherTabReturnsHomeAndBackFromHomeLeaves() {
        val schedule = ShellBackStack().select(AppTab.SCHEDULE)

        val home = schedule.back()!!

        assertEquals(ShellBackStack(tab = AppTab.HOME), home)
        assertNull(home.back())
    }

    @Test
    fun backClosesTheTopSheetThenTheOverlayThenTheTab() {
        val stack = ShellBackStack().select(AppTab.RECORDBOOK)
            .open(AppRoutes.RecordbookSubject(RouteSamples.subject))
            .open(AppRoutes.SubjectLinks(RouteSamples.links))
            .open(AppRoutes.LinkEditor(RouteSamples.links))

        val steps = generateSequence(stack) { it.back() }.toList()

        assertEquals(
            listOf(
                AppRoutes.LinkEditor(RouteSamples.links),
                AppRoutes.SubjectLinks(RouteSamples.links),
                AppRoutes.RecordbookSubject(RouteSamples.subject),
                AppRoutes.TabRoot(AppTab.RECORDBOOK),
                AppRoutes.TabRoot(AppTab.HOME)
            ),
            steps.map { it.entries.last() }
        )
    }

    @Test
    fun aScreenOpenedFromASheetClosesTheSheetFirst() {
        val sheet = ShellBackStack().select(AppTab.SCHEDULE)
            .open(AppRoutes.LessonDetails(RouteSamples.lesson))

        val profile = sheet.open(AppRoutes.UserProfile(100002))

        assertEquals(emptyList(), profile.floating)
        assertEquals(listOf(AppRoutes.UserProfile(100002)), profile.overlays)
        assertEquals(ShellBackStack(tab = AppTab.SCHEDULE), profile.back())
    }

    @Test
    fun aSheetOpensOverASheetButNeverTwiceAndTheSportPairIsExclusive() {
        val links = ShellBackStack().open(AppRoutes.SubjectLinks(RouteSamples.links))
        val editor = links.open(AppRoutes.LinkEditor(RouteSamples.links))

        assertEquals(2, editor.floating.size)
        assertSame(editor, editor.open(AppRoutes.LinkEditor(RouteSamples.links, linkId = "link-2")))
        assertSame(editor, editor.open(AppRoutes.SubjectLinks(RouteSamples.links.copy(subjectId = 6))))

        val pending = ShellBackStack().open(AppRoutes.PendingSportDetails(RouteSamples.pendingSport))
        assertSame(pending, pending.open(SportPartner))
        val partner = ShellBackStack().open(SportPartner)
        assertSame(partner, partner.open(AppRoutes.PendingSportDetails(RouteSamples.pendingSport)))
        assertEquals(2, partner.open(AppRoutes.LessonDetails(RouteSamples.lesson)).floating.size)
    }

    @Test
    fun aKeyThatClosesItselfLeavesTheRestInPlace() {
        val stack = ShellBackStack().select(AppTab.ME)
            .open(AppRoutes.UserProfile(100001))
            .open(AppRoutes.SubjectLinks(RouteSamples.links))
            .open(AppRoutes.LinkActions(RouteSamples.links, "link-1"))

        val withoutLinks = stack.close(AppRoutes.SubjectLinks(RouteSamples.links))

        assertEquals(listOf(AppRoutes.LinkActions(RouteSamples.links, "link-1")), withoutLinks.floating)
        assertEquals(stack.overlays, withoutLinks.overlays)
        assertEquals(ShellBackStack(tab = AppTab.ME), stack.close(AppRoutes.UserProfile(100001)))
        assertSame(stack, stack.close(AppRoutes.QrPass))
        assertEquals(ShellBackStack(tab = AppTab.ME), stack.dismissOverlays())
    }

    @Test
    fun aTabRequestIsConsumedOnceAndANewerOneReplacesIt() {
        val requested = ShellBackStack()
            .request(TabRequest.SportLesson(41))
            .request(TabRequest.SportLesson(42, predicted = true))
            .request(TabRequest.ScheduleToday)

        assertEquals(TabRequest.SportLesson(42, predicted = true), requested.pendingRequest(AppTab.SPORT))
        assertEquals(TabRequest.ScheduleToday, requested.pendingRequest(AppTab.SCHEDULE))
        assertNull(requested.pendingRequest(AppTab.HOME))
        val consumed = requested.consume(AppTab.SPORT)
        assertNull(consumed.pendingRequest(AppTab.SPORT))
        assertEquals(TabRequest.ScheduleToday, consumed.pendingRequest(AppTab.SCHEDULE))
        assertEquals(consumed.requests, consumed.select(AppTab.HOME).open(AppRoutes.QrPass).back()!!.requests)
    }

    @Test
    fun entryRoutesOpenTheirLayersAboveAFreshTab() {
        val busy = ShellBackStack().select(AppTab.ME).open(AppRoutes.Settings()).open(AppRoutes.IcsExport)

        fun run(action: String, isu: Int? = null, link: String? = null) =
            busy.apply(EntryRouteParser.parse(action, isu = isu, link = link)!!)

        assertEquals(
            ShellBackStack(tab = AppTab.HOME, floating = listOf(AppRoutes.QrPass)),
            run(AppEntryIntents.ACTION_OPEN_QR_PASS)
        )
        assertEquals(
            ShellBackStack(tab = AppTab.SCHEDULE, requests = mapOf(AppTab.SCHEDULE to TabRequest.ScheduleToday)),
            run(AppEntryIntents.ACTION_OPEN_TODAY)
        )
        assertEquals(
            ShellBackStack(tab = AppTab.ME, overlays = listOf(AppRoutes.UserProfile(100001))),
            run(EntryRouteParser.ACTION_VIEW, link = "https://widgets.alllexey.dev/u/100001")
        )
        assertEquals(
            ShellBackStack(tab = AppTab.HOME, floating = listOf(AppRoutes.LinkUnavailable)),
            run(EntryRouteParser.ACTION_VIEW, link = "https://widgets.alllexey.dev/u/abc")
        )
        assertEquals(ShellBackStack(tab = AppTab.RECORDBOOK), run(AppEntryIntents.ACTION_OPEN_BARS_LOGIN))
    }

    @Test
    fun theFirstPaneIsTheNearestListUnderTheTopScreen() {
        val recordbook = ShellBackStack().select(AppTab.RECORDBOOK)
        val root = AppRoutes.TabRoot(AppTab.RECORDBOOK)
        val subject = AppRoutes.RecordbookSubject(RouteSamples.subject)
        val teacher = AppRoutes.UserProfile(100002)

        assertEquals(Panes(root, null), recordbook.panes, "a list beside its placeholder")
        assertEquals(Panes(root, subject), recordbook.open(subject).panes)
        assertEquals(Panes(root, teacher), recordbook.open(subject).open(teacher).panes, "the list stays")
        assertEquals(
            Panes(teacher, AppRoutes.UserSchedule(100002)),
            recordbook.open(subject).open(teacher).open(AppRoutes.UserSchedule(100002)).panes,
            "a card is a list of its own"
        )
        assertNull(recordbook.open(subject).open(AppRoutes.CampusMap()).panes, "a full-window screen stands alone")
        assertNull(recordbook.open(AppRoutes.CampusMap()).open(AppRoutes.SportPoints).panes, "and ends the search")
        val sheet = recordbook.open(subject).open(AppRoutes.SubjectLinks(RouteSamples.links))
        assertEquals(Panes(root, subject), sheet.panes, "a sheet lies over the pair")

        assertNull(ShellBackStack().panes, "Сегодня stays alone")
        assertNull(ShellBackStack().open(AppRoutes.Settings("PRIVACY")).panes, "a page without its list too")
        assertEquals(Panes(AppRoutes.Friends, null), ShellBackStack().open(AppRoutes.Friends).panes)
        val settings = ShellBackStack().select(AppTab.ME).open(AppRoutes.Settings())
        assertEquals(Panes(AppRoutes.TabRoot(AppTab.ME), AppRoutes.Settings()), settings.panes)
        assertEquals(
            Panes(AppRoutes.Settings(), AppRoutes.Settings("ABOUT")),
            settings.open(AppRoutes.Settings("PRIVACY")).open(AppRoutes.Settings("ABOUT")).panes,
        )
    }

    @Test
    fun aScreenOpenedFromTheFirstPaneReplacesTheSecond() {
        val first = AppRoutes.RecordbookSubject(RouteSamples.subject)
        val second = AppRoutes.RecordbookSubject(RouteSamples.subject.copy(entryId = 12))
        val root = AppRoutes.TabRoot(AppTab.RECORDBOOK)
        val shown = ShellBackStack().select(AppTab.RECORDBOOK).open(first, from = root)

        val replaced = shown.open(second, from = root)

        assertEquals(listOf<AppRoute>(second), replaced.overlays)
        assertEquals(Panes(root, second), replaced.panes)
        assertEquals(listOf<AppRoute>(first, second), shown.open(second, from = first).overlays, "the top pushes")
        assertEquals(listOf<AppRoute>(first, second), shown.open(second).overlays, "an unknown opener pushes")

        val settings = ShellBackStack().select(AppTab.ME).open(AppRoutes.Settings()).open(AppRoutes.Settings("PRIVACY"))
        val page = settings.open(AppRoutes.Settings("ABOUT"), from = AppRoutes.Settings())
        assertEquals(listOf<AppRoute>(AppRoutes.Settings(), AppRoutes.Settings("ABOUT")), page.overlays)
        assertEquals(settings.back(), page.back(), "Back from the replaced pair uncovers the same list")
    }

    @Test
    fun aScreenFromASheetOfTheFirstPaneGoesBesideThatPane() {
        val schedule = AppRoutes.TabRoot(AppTab.SCHEDULE)
        val lesson = AppRoutes.LessonDetails(RouteSamples.lesson)
        val shown = ShellBackStack().select(AppTab.SCHEDULE).open(AppRoutes.UserProfile(1), from = schedule)

        val sheet = shown.open(lesson, from = schedule)
        assertEquals(schedule, sheet.floatingOpener)
        // The lesson sheet closes itself before it opens the person.
        val person = sheet.close(lesson).open(AppRoutes.UserProfile(2), from = lesson)

        assertEquals(listOf<AppRoute>(AppRoutes.UserProfile(2)), person.overlays)
        assertNull(person.floatingOpener)
        val fromTop = shown.open(lesson, from = AppRoutes.UserProfile(1))
        assertNull(fromTop.floatingOpener, "a sheet of the top screen has no other opener")
        assertEquals(
            listOf<AppRoute>(AppRoutes.UserProfile(1), AppRoutes.UserProfile(2)),
            fromTop.open(AppRoutes.UserProfile(2), from = lesson).overlays
        )
        assertEquals(sheet, json.roundTrip(sheet), "the opener survives the saved state")
        assertNull(sheet.select(AppTab.SCHEDULE).floatingOpener)
    }

    @Test
    fun aStackSavedWithoutTheOpenerStillRestores() {
        val saved = """{"tab":"ME","overlays":[{"type":"dev.alllexey.itmowidgets.core.navigation.AppRoutes.Friends"}]}"""

        val restored = json.decodeFromString(ShellBackStack.serializer(), saved)

        assertEquals(ShellBackStack(AppTab.ME, overlays = listOf(AppRoutes.Friends)), restored)
    }

    private fun Json.roundTrip(stack: ShellBackStack): ShellBackStack =
        decodeFromString(ShellBackStack.serializer(), encodeToString(ShellBackStack.serializer(), stack))

    /** Stands for the sport tab's details sheet, a feature-typed key of the same exclusive group. */
    private data object SportPartner : AppRoute {
        override val kind get() = RouteKind.SHEET
        override val exclusiveGroup get() = AppRoutes.SPORT_DETAILS_GROUP
    }
}
