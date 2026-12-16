package dev.alllexey.itmowidgets.core.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The entry intents and App Links of `MainActivity`, case for case, on the common parser. */
class EntryRouteParserTest {

    @Test
    fun routesScheduleSportAndAPositiveProfileIsuToTheirTabs() {
        assertEquals(EntryRoute(AppTab.SCHEDULE), parse(AppEntryIntents.ACTION_OPEN_SCHEDULE))
        assertEquals(EntryRoute(AppTab.SPORT), parse(AppEntryIntents.ACTION_OPEN_SPORT))
        assertEquals(
            EntryRoute(AppTab.ME, overlay = AppRoutes.UserProfile(123456)),
            parse(AppEntryIntents.ACTION_OPEN_USER_PROFILE, isu = 123456)
        )
    }

    @Test
    fun scheduleChangesOpenTheBellOverTodayAndTabRoutesOpenNoScreen() {
        assertEquals(
            EntryRoute(AppTab.HOME, overlay = AppRoutes.Bell),
            parse(AppEntryIntents.ACTION_OPEN_SCHEDULE_CHANGES)
        )
        listOf(AppEntryIntents.ACTION_OPEN_SCHEDULE, AppEntryIntents.ACTION_OPEN_SPORT).forEach { action ->
            assertNull(parse(action)!!.overlay, action)
        }
    }

    @Test
    fun earlierRoutesCarryNoSubjectPageAndNoBarsSignIn() {
        listOf(
            parse(AppEntryIntents.ACTION_OPEN_SCHEDULE),
            parse(AppEntryIntents.ACTION_OPEN_SPORT),
            parse(AppEntryIntents.ACTION_OPEN_SCHEDULE_CHANGES),
            parse(AppEntryIntents.ACTION_OPEN_USER_PROFILE, isu = 123456)
        ).forEach { route ->
            assertNull(route!!.activity)
            assertNull(route.overlay as? AppRoutes.RecordbookSubject)
        }
    }

    @Test
    fun marksNotificationsOpenTheRecordbookASubjectPageOrTheBarsSignIn() {
        assertEquals(EntryRoute(AppTab.RECORDBOOK), parse(AppEntryIntents.ACTION_OPEN_RECORDBOOK))
        assertEquals(
            EntryRoute(AppTab.RECORDBOOK, overlay = AppRoutes.RecordbookSubject(SUBJECT)),
            parse(AppEntryIntents.ACTION_OPEN_RECORDBOOK_SUBJECT, subject = SUBJECT)
        )
        assertEquals(
            EntryRoute(AppTab.RECORDBOOK, activity = ActivityRoute.BARS_LOGIN),
            parse(AppEntryIntents.ACTION_OPEN_BARS_LOGIN)
        )
    }

    @Test
    fun aNewConnectionNotificationOpensTheDevicesOverTheMeTab() {
        assertEquals(EntryRoute(AppTab.ME, overlay = AppRoutes.Devices), parse(AppEntryIntents.ACTION_OPEN_DEVICES))
    }

    @Test
    fun aConnectionNotificationOpensTheClientAndWithoutAnIdTheDevices() {
        assertEquals(
            EntryRoute(AppTab.ME, overlay = AppRoutes.Connection("conn-1")),
            parse(AppEntryIntents.ACTION_OPEN_CONNECTION, connection = "conn-1")
        )
        listOf(null, "", " ").forEach { connection ->
            assertEquals(
                EntryRoute(AppTab.ME, overlay = AppRoutes.Devices),
                parse(AppEntryIntents.ACTION_OPEN_CONNECTION, connection = connection),
                "$connection"
            )
        }
    }

    @Test
    fun aRequestNotificationOpensItsSheetOverTodayAndWithoutAnIdTheRequests() {
        assertEquals(
            EntryRoute(AppTab.HOME, overlay = AppRoutes.RequestDetails(5004)),
            EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_REQUEST, request = 5004),
        )
        listOf(null, 0L, -1L).forEach { request ->
            assertEquals(
                EntryRoute(AppTab.ME, overlay = AppRoutes.Requests),
                EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_REQUEST, request = request),
                "$request",
            )
        }
    }

    @Test
    fun aSubjectRouteWithoutValidArgumentsOpensOnlyTheRecordbook() {
        listOf(null, SUBJECT.copy(entryId = 0), SUBJECT.copy(studyYear = "2026")).forEach { subject ->
            assertEquals(
                EntryRoute(AppTab.RECORDBOOK),
                parse(AppEntryIntents.ACTION_OPEN_RECORDBOOK_SUBJECT, subject = subject),
                subject.toString()
            )
        }
    }

    @Test
    fun aRoomBookingRowOpensTheMapOnItsRoomAndWithoutAPlaceOnlyTheSchedule() {
        val place = LessonDetailsArgs(
            pairId = -9702, date = "2026-12-18", subjectName = "Переговорная", typeId = -2, format = "",
            start = "12:00", end = "14:00", teacherFio = null, teacherIsu = null, room = "1410",
            building = "Кронверкский пр., 49", buildingId = null, mainBuildingId = null, note = null, zoomUrl = null,
            zoomPassword = null, zoomInfo = null,
        )

        assertEquals(
            EntryRoute(AppTab.SCHEDULE, overlay = AppRoutes.CampusMap(CampusMapArgs(place))),
            EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_ROOM, lesson = EntryRouteParser.lessonJson(place))
        )
        listOf(null, "{broken").forEach { json ->
            assertEquals(EntryRoute(AppTab.SCHEDULE), EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_ROOM, lesson = json))
        }
    }

    @Test
    fun missingOrInvalidProfileArgumentsAndUnknownActionsAreIgnored() {
        listOf(null, 0, -1).forEach { isu -> assertNull(parse(AppEntryIntents.ACTION_OPEN_USER_PROFILE, isu = isu)) }
        assertNull(parse("unknown", isu = 123456))
        assertNull(parse(null))
    }

    @Test
    fun theQrPassAndTodayShortcutsOpenTheirTabsAndNameTheirShortcut() {
        assertEquals(
            EntryRoute(AppTab.HOME, overlay = AppRoutes.QrPass, shortcutId = "qr_pass"),
            parse(AppEntryIntents.ACTION_OPEN_QR_PASS)
        )
        assertEquals(
            EntryRoute(AppTab.SCHEDULE, request = TabRequest.ScheduleToday, shortcutId = "today"),
            parse(AppEntryIntents.ACTION_OPEN_TODAY)
        )
    }

    @Test
    fun anIntentReplayedFromRecentsOpensNoRoute() {
        ENTRY_ACTIONS.forEach { action ->
            assertNull(parse(action, isu = 123456, subject = SUBJECT, launchedFromHistory = true), action)
        }
    }

    @Test
    fun earlierRoutesKeepTheirReadingPlaceAndReportNoShortcut() {
        listOf(
            parse(AppEntryIntents.ACTION_OPEN_SCHEDULE),
            parse(AppEntryIntents.ACTION_OPEN_SPORT),
            parse(AppEntryIntents.ACTION_OPEN_SCHEDULE_CHANGES),
            parse(AppEntryIntents.ACTION_OPEN_USER_PROFILE, isu = 123456),
            parse(AppEntryIntents.ACTION_OPEN_RECORDBOOK),
            parse(AppEntryIntents.ACTION_OPEN_RECORDBOOK_SUBJECT, subject = SUBJECT),
            parse(AppEntryIntents.ACTION_OPEN_BARS_LOGIN)
        ).forEach { route ->
            assertNull(route!!.request)
            assertNull(route.shortcutId)
        }
    }

    @Test
    fun appLinksOpenTheProfileTheSportSignPageOrTheUnavailableDialogAtHome() {
        assertEquals(
            EntryRoute(AppTab.ME, overlay = AppRoutes.UserProfile(100001)),
            view("https://dev.widgets.alllexey.dev/u/100001")
        )
        assertEquals(
            EntryRoute(AppTab.SPORT, request = TabRequest.SportLesson(42)),
            view("https://widgets.alllexey.dev/sport/42")
        )
        assertEquals(
            EntryRoute(AppTab.SPORT, request = TabRequest.SportLesson(42, predicted = true)),
            view("https://widgets.alllexey.dev/sport/p/42")
        )
        assertEquals(
            EntryRoute(AppTab.HOME, alert = AppRoutes.LinkUnavailable),
            view("https://widgets.alllexey.dev/sport/abc")
        )
        assertNull(view("https://example.com/u/1"))
        assertNull(view(null))
    }

    @Test
    fun aPairingLinkOpensThePairingSheetWithTheLinkAndADamagedOneTheUnavailableDialog() {
        val link = "https://dev.widgets.alllexey.dev/pair#1.ABCD2345." +
            "QxDul9iMwfCIpVdsd6sM9cOseX89lROcbIS1QpxZZio.AAECAwQFBgcICQoLDA0ODw"

        assertEquals(EntryRoute(AppTab.ME, overlay = AppRoutes.Pairing(link = link, appLink = true)), view(link))
        // The alpha's `v1.` link opens the sheet with the canonical link.
        assertEquals(
            EntryRoute(AppTab.ME, overlay = AppRoutes.Pairing(link = link, appLink = true)),
            view(link.replace("#1.", "#v1.")),
        )
        assertEquals(
            EntryRoute(AppTab.HOME, alert = AppRoutes.LinkUnavailable),
            view("https://dev.widgets.alllexey.dev/pair#1.ABCD2345")
        )
        // The route may reach a crash report; the client's key must not.
        assertEquals("Pairing(link=redacted, appLink=false)", AppRoutes.Pairing(link = link).toString())
    }

    @Test
    fun anAppLinkReplayedFromRecentsOpensNoRoute() {
        listOf(
            "https://widgets.alllexey.dev/u/1",
            "https://widgets.alllexey.dev/sport/1",
            "https://widgets.alllexey.dev/u/x"
        ).forEach { link ->
                assertNull(parse(EntryRouteParser.ACTION_VIEW, launchedFromHistory = true, link = link), link)
            }
    }

    @Test
    fun earlierActionsIgnoreALink() {
        assertEquals(
            EntryRoute(AppTab.SPORT),
            parse(AppEntryIntents.ACTION_OPEN_SPORT, link = "https://widgets.alllexey.dev/u/1")
        )
    }

    private fun parse(
        action: String?,
        isu: Int? = null,
        subject: RecordbookSubjectArgs? = null,
        launchedFromHistory: Boolean = false,
        link: String? = null,
        connection: String? = null,
    ) = EntryRouteParser.parse(action, isu, subject, launchedFromHistory, link, connection = connection)

    private fun view(link: String?) = parse(EntryRouteParser.ACTION_VIEW, link = link)

    private companion object {
        val SUBJECT = RecordbookSubjectArgs(11, 1, 3, "2026/2027", 7, "flow", "7")
        val ENTRY_ACTIONS = listOf(
            AppEntryIntents.ACTION_OPEN_SCHEDULE,
            AppEntryIntents.ACTION_OPEN_SPORT,
            AppEntryIntents.ACTION_OPEN_SCHEDULE_CHANGES,
            AppEntryIntents.ACTION_OPEN_USER_PROFILE,
            AppEntryIntents.ACTION_OPEN_RECORDBOOK,
            AppEntryIntents.ACTION_OPEN_RECORDBOOK_SUBJECT,
            AppEntryIntents.ACTION_OPEN_BARS_LOGIN,
            AppEntryIntents.ACTION_OPEN_QR_PASS,
            AppEntryIntents.ACTION_OPEN_TODAY,
            AppEntryIntents.ACTION_OPEN_DEVICES,
            AppEntryIntents.ACTION_OPEN_CONNECTION
        )
    }

    @Test
    fun subjectLinksOpenOverTheRecordbookOnlyForASubjectPeriod() {
        val links = SubjectLinksArgs(501, "Synthetic subject", "2026-2")
        assertEquals(
            EntryRoute(AppTab.RECORDBOOK, overlay = AppRoutes.SubjectLinks(links)),
            EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_SUBJECT_LINKS, links = links),
        )
        for (broken in listOf(links.copy(subjectId = 0), links.copy(subjectName = " "), links.copy(periodKey = "2026/2027"), null)) {
            assertEquals(EntryRoute(AppTab.RECORDBOOK), EntryRouteParser.parse(AppEntryIntents.ACTION_OPEN_SUBJECT_LINKS, links = broken))
        }
    }
}
