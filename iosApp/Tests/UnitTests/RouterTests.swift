@testable import ITMOWidgets
import Shared
import XCTest

/// The shell's routing on the shared route model: the shared `RouteQueue` runs an entry route once over its
/// tab, `ShellGate` gates it, `RouteURL` turns `itmowidgets://route/<id>` and app links into entry routes, and
/// `Routes` maps every shared key to an iOS screen, a sheet, a tab, the gate or "not on iOS".
@MainActor
final class RouterTests: XCTestCase {
    // MARK: RouteQueue

    func testQueuedRouteIsTakenOnce() {
        let queue = RouteQueue()
        queue.offer(route: qrPassEntry)

        XCTAssertEqual(take(queue, ready: true), qrPassEntry)
        XCTAssertNil(take(queue, ready: true))
        XCTAssertNil(queue.pending)
    }

    func testNewerOfferReplacesWaitingRoute() {
        let queue = RouteQueue()
        queue.offer(route: qrPassEntry)
        XCTAssertNil(take(queue, ready: false))

        queue.offer(route: todayEntry)

        XCTAssertEqual(take(queue, ready: true), todayEntry)
        XCTAssertNil(take(queue, ready: true))
    }

    func testRouteWaitsWhileSessionIsNotReady() {
        let queue = RouteQueue()
        queue.offer(route: todayEntry)
        var selected: [AppTab] = []

        XCTAssertNil(take(queue, ready: false) { selected.append($0); return true })

        XCTAssertEqual(selected, [], "a tab is not selected before the session is ready")
        XCTAssertEqual(queue.pending, todayEntry)
    }

    func testRouteWaitsWhileTabCannotBeSelected() {
        let queue = RouteQueue()
        queue.offer(route: todayEntry)

        XCTAssertNil(take(queue, ready: true) { _ in false })
        XCTAssertEqual(queue.pending, todayEntry)

        var selected: [AppTab] = []
        XCTAssertEqual(take(queue, ready: true) { selected.append($0); return true }, todayEntry)
        XCTAssertEqual(selected, [.schedule])
    }

    // MARK: Entry routes

    func testQrPassOpensThePassSheetOverTodayOnce() {
        let router = readyRouter()
        router.selectedTab = .sport

        XCTAssertTrue(router.open(id: "qr_pass"))

        XCTAssertEqual(router.selectedTab, .today)
        XCTAssertEqual(router.sheet, .route(qrPass))
        XCTAssertEqual(router.path(of: .today), [])
        router.sheet = nil
        router.sessionChanged(signedIn, onboarding: .passed)
        router.shellMounted(true)
        XCTAssertNil(router.sheet, "a route that ran never runs again")
    }

    func testTodayOpensScheduleRootOnToday() {
        let router = readyRouter()
        router.setPath([qrPass], of: .schedule)

        router.open(id: "today")

        XCTAssertEqual(router.selectedTab, .schedule)
        XCTAssertEqual(router.path(of: .schedule), [])
        XCTAssertEqual(router.todayRequest, 1)
        XCTAssertNil(router.consumeRequest(of: .schedule), "today is the schedule root's own signal")
    }

    func testADayOfTheScheduleWaitsForItsRoot() {
        let router = readyRouter()
        let day = TabRequestScheduleDay(date: "2026-09-08")

        router.open(entry: EntryRoute(tab: .schedule, overlay: nil, request: day, activity: nil, alert: nil, shortcutId: nil))

        XCTAssertEqual(router.selectedTab, .schedule)
        XCTAssertEqual(router.todayRequest, 0)
        XCTAssertEqual(router.consumeRequest(of: .schedule) as? TabRequestScheduleDay, day)
        XCTAssertNil(router.consumeRequest(of: .schedule), "handed out once")
    }

    func testRootOpensAsItIs() {
        let router = readyRouter()
        router.selectedTab = .sport
        router.open(id: "qr_pass")

        router.open(id: "sport")
        router.open(id: "home")

        XCTAssertEqual(router.selectedTab, .today)
        XCTAssertEqual(router.sheet, .route(qrPass))
    }

    func testRouteWaitsForReadySessionThenRuns() {
        let router = AppRouter()
        router.shellMounted(true)
        router.open(id: "qr_pass")

        XCTAssertEqual(router.pendingRoute, qrPassEntry)
        XCTAssertNil(router.sheet)

        router.sessionChanged(signedIn, onboarding: .passed)

        XCTAssertNil(router.pendingRoute)
        XCTAssertEqual(router.sheet, .route(qrPass))
    }

    func testRouteWaitsForFirstRunFlow() {
        let router = AppRouter()
        router.shellMounted(true)
        router.sessionChanged(signedIn, onboarding: .unknown)
        router.open(id: "today")
        router.sessionChanged(signedIn, onboarding: .required)

        XCTAssertEqual(router.pendingRoute, todayEntry)

        router.sessionChanged(signedIn, onboarding: .passed)

        XCTAssertEqual(router.selectedTab, .schedule)
        XCTAssertNil(router.pendingRoute)
    }

    func testRouteRunsInDemo() {
        let router = AppRouter()
        router.shellMounted(true)
        router.sessionChanged(ShellSessionState.demo.sessionState, onboarding: .unknown)

        router.open(id: "today")

        XCTAssertEqual(router.selectedTab, .schedule, "the demo session skips the first-run flow")
    }

    func testRouteWaitsUntilTabBarIsMounted() {
        let router = AppRouter()
        router.sessionChanged(signedIn, onboarding: .passed)
        router.open(id: "today")

        XCTAssertEqual(router.pendingRoute, todayEntry)
        XCTAssertEqual(router.selectedTab, .today)

        router.shellMounted(true)

        XCTAssertEqual(router.selectedTab, .schedule)
        XCTAssertNil(router.pendingRoute)
    }

    func testNewerRouteReplacesWaitingOneInRouter() {
        let router = AppRouter()
        router.open(id: "qr_pass")
        router.open(id: "sport")

        router.shellMounted(true)
        router.sessionChanged(signedIn, onboarding: .passed)

        XCTAssertEqual(router.selectedTab, .sport)
        XCTAssertNil(router.sheet)
    }

    func testLeavingSessionResetsStacks() throws {
        let router = readyRouter()
        router.open(id: "qr_pass")
        router.open(id: "nowhere")
        router.open(url: try XCTUnwrap(URL(string: "https://widgets.alllexey.dev/sport/42")))

        router.sessionChanged(ShellSessionState.signedOut.sessionState, onboarding: .passed)

        XCTAssertEqual(router.path(of: .today), [])
        XCTAssertNil(router.sheet)
        XCTAssertNil(router.consumeRequest(of: .sport))
        XCTAssertEqual(router.selectedTab, .today)
    }

    func testUnknownLinkShowsSheetOverHome() throws {
        let router = readyRouter()
        router.selectedTab = .profile

        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: "itmowidgets://route/nowhere"))))

        XCTAssertEqual(router.selectedTab, .today)
        XCTAssertEqual(router.sheet, .linkUnavailable)
    }

    func testForeignUrlOpensNothing() throws {
        let router = readyRouter()

        for string in ["https://example.com/route/qr_pass", "https://widgets.alllexey.dev/about", "mailto:a@b.c"] {
            XCTAssertFalse(router.open(url: try XCTUnwrap(URL(string: string))), string)
        }
        XCTAssertNil(router.pendingRoute)
        XCTAssertNil(router.sheet)
    }

    func testAppLinksFeedEntryRoutes() throws {
        let router = readyRouter()

        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: "https://widgets.alllexey.dev/sport/42"))))
        XCTAssertEqual(router.selectedTab, .sport)
        XCTAssertEqual(
            router.consumeRequest(of: .sport) as? TabRequestSportLesson,
            TabRequestSportLesson(lessonId: 42, predicted: false)
        )
        XCTAssertNil(router.consumeRequest(of: .sport), "a request is handed out once")

        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: "https://dev.widgets.alllexey.dev/u/100001"))))
        XCTAssertEqual(router.selectedTab, .profile)
        XCTAssertEqual(router.path(of: .profile), [ShellDestination(AppRoutes.UserProfile(isu: 100_001))])

        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: "https://widgets.alllexey.dev/u/abc"))))
        XCTAssertEqual(router.selectedTab, .today)
        XCTAssertEqual(router.sheet, .linkUnavailable)
    }

    func testDevicesAndPairingEntriesOpenOnTheProfile() throws {
        let router = readyRouter()
        let devices = IosRoutes.shared.entryRoute(action: AppEntryIntents.shared.ACTION_OPEN_DEVICES)

        XCTAssertTrue(router.open(entry: try XCTUnwrap(devices)))
        XCTAssertEqual(router.selectedTab, .profile)
        XCTAssertEqual(router.path(of: .profile), [ShellDestination(AppRoutes.Devices.shared)])

        let link = "https://dev.widgets.alllexey.dev/pair#1.ABCD2345."
            + "QxDul9iMwfCIpVdsd6sM9cOseX89lROcbIS1QpxZZio.AAECAwQFBgcICQoLDA0ODw"
        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: link))))
        XCTAssertEqual(router.selectedTab, .profile)
        guard case let .route(sheet) = router.sheet else { return XCTFail("a pairing link opens the pairing sheet") }
        XCTAssertNotNil((sheet.route as? AppRoutes.Pairing)?.link, "the sheet reads the link as a scan")
    }

    func testRecordbookEntryRouteSelectsTheRecordbookTab() throws {
        let router = readyRouter()
        let recordbook = IosRoutes.shared.entryRoute(action: AppEntryIntents.shared.ACTION_OPEN_RECORDBOOK)

        XCTAssertTrue(router.open(entry: try XCTUnwrap(recordbook)))
        XCTAssertEqual(router.selectedTab, .recordbook)
        XCTAssertNil(router.pendingRoute)
    }

    func testSubjectPageIsPushedAndItsSheetsOpenAboveTheShell() {
        let router = readyRouter()
        router.selectedTab = .recordbook
        let subject = AppRoutes.RecordbookSubject(args: RecordbookSubjectArgs(
            entryId: 11, programId: 1, semester: 3, studyYear: "2026/2027", barsPlan: nil, barsType: nil,
            barsIdentifier: nil, disciplineId: nil, controlType: nil
        ), materials: false)
        let invalid = AppRoutes.RecordbookSubject(args: RecordbookSubjectArgs(
            entryId: 0, programId: 1, semester: 3, studyYear: "2026/2027", barsPlan: nil, barsType: nil,
            barsIdentifier: nil, disciplineId: nil, controlType: nil
        ), materials: false)
        let scores = AppRoutes.SheetScores(args: SheetScoresArgs(
            subjectId: 5, subjectName: "Subject", periodKey: "2026/2027:1", url: "https://example.com/s", step: .total,
            linkId: nil
        ))

        XCTAssertEqual(router.open(invalid), .notOnIOS, "a subject without valid arguments opens nothing")
        XCTAssertEqual(router.open(subject), .opened)
        XCTAssertEqual(router.open(scores), .opened)

        XCTAssertEqual(router.path(of: .recordbook), [ShellDestination(subject)])
        XCTAssertEqual(router.sheet, .route(ShellDestination(scores)))
    }

    // MARK: In-app routes

    func testScreenIsPushedOnSelectedTab() {
        let router = readyRouter()
        router.selectedTab = .sport
        router.sheet = .linkUnavailable

        let profile = ShellDestination(AppRoutes.UserProfile(isu: 100_001))

        XCTAssertEqual(router.open(profile.route), .opened)

        XCTAssertEqual(router.path(of: .sport), [profile])
        XCTAssertNil(router.sheet, "a screen closes the sheet it was opened from")
    }

    /// `К заявкам` after a filed request closes the form and the catalog under it, back to the list.
    func testCloseRemovesTheScreenAndEverythingPushedOverIt() {
        let router = readyRouter()
        router.selectedTab = .profile
        let list = ShellDestination(AppRoutes.Requests.shared)
        router.open(list.route)
        router.open(AppRoutes.RequestCatalog.shared)
        router.open(AppRoutes.RequestForm(templateId: 2706))

        XCTAssertTrue(router.close(AppRoutes.RequestCatalog.shared))

        XCTAssertEqual(router.path(of: .profile), [list])
        XCTAssertFalse(router.close(AppRoutes.RequestCatalog.shared), "a screen the tab does not show")
        XCTAssertEqual(router.path(of: .profile), [list])
    }

    /// The campus map takes the whole screen: the shell drops the pass accessory and the demo banner under it.
    func testTheCampusMapIsFullScreenWhileOnTop() {
        let router = readyRouter()
        router.selectedTab = .today
        let map = AppRoutes.CampusMap(args: CampusMapArgs(lesson: nil, route: false))

        XCTAssertEqual(router.open(map), .opened)

        XCTAssertTrue(router.path(of: .today).last?.isFullScreen == true)
        XCTAssertTrue(router.isFullScreen(.today))
        XCTAssertFalse(router.isFullScreen(.schedule))
        router.setPath([], of: .today)
        XCTAssertFalse(router.isFullScreen(.today))
    }

    func testTabRootSelectsItsTab() {
        let router = readyRouter()

        XCTAssertEqual(router.open(AppRoutes.TabRoot(tab: .sport)), .opened)
        XCTAssertEqual(router.selectedTab, .sport)

        XCTAssertEqual(router.open(AppRoutes.TabRoot(tab: .recordbook)), .opened)
        XCTAssertEqual(router.selectedTab, .recordbook)
    }

    func testOneSheetAtATime() {
        let router = readyRouter()

        XCTAssertEqual(router.open(AppRoutes.LinkUnavailable.shared), .opened)
        XCTAssertEqual(router.open(AppRoutes.LinkUnavailable.shared), .ignored)
        XCTAssertEqual(router.sheet, .linkUnavailable)
    }

    func testQuickLessonReopeningHasTheNewLessonsPresentationIdentity() throws {
        let router = readyRouter()
        let first = lessonRoute(pairId: 1)
        let second = lessonRoute(pairId: 2)
        XCTAssertEqual(router.open(first), .opened)
        let firstID = try XCTUnwrap(router.sheet?.id)

        // No intervening render of nil: this can happen while the previous dismissal is still animating.
        router.sheet = nil
        XCTAssertEqual(router.open(second), .opened)
        XCTAssertNotEqual(router.sheet?.id, firstID)
        XCTAssertEqual(router.sheet, .route(ShellDestination(second)))

        router.sheet = nil
        XCTAssertEqual(router.open(first), .opened)
        XCTAssertEqual(router.sheet?.id, firstID)
    }

    func testTheRecapOpensOnceOverTheShellAndAnOutsideRouteTakesItsPlace() {
        let router = readyRouter()
        XCTAssertEqual(router.open(RecapRoutes.Recap.shared), .opened)
        XCTAssertEqual(router.open(RecapRoutes.Recap.shared), .ignored)
        XCTAssertNotNil(router.cover)

        router.open(id: "qr_pass")

        XCTAssertNil(router.cover)
        XCTAssertEqual(router.sheet, .route(qrPass))
    }

    func testLessonSheetIdentityIncludesTheDateAndDisplayArguments() {
        let first = ShellSheet.route(ShellDestination(lessonRoute(pairId: 1)))
        let equal = ShellSheet.route(ShellDestination(lessonRoute(pairId: 1)))
        let anotherDate = ShellSheet.route(ShellDestination(lessonRoute(pairId: 1, date: "2026-10-13")))
        let updatedRoom = ShellSheet.route(ShellDestination(lessonRoute(pairId: 1, room: "3309")))

        XCTAssertEqual(first.id, equal.id, "equal Kotlin routes keep a stable identity")
        XCTAssertEqual(Set([first.id, equal.id, anotherDate.id, updatedRoom.id]).count, 3)
    }

    /// A links sheet that leads on opens the next one in its place, where a plain open is ignored.
    func testReplaceSheetOpensTheNextSheetInThePlaceOfTheShownOne() {
        let router = readyRouter()
        let links = SubjectLinksArgs(subjectId: 5, subjectName: "Subject", periodKey: "2026/2027:1")
        let actions = AppRoutes.LinkActions(args: links, linkId: "link-1")
        let editor = AppRoutes.LinkEditor(args: links, linkId: "link-1")

        XCTAssertEqual(router.open(actions), .opened)
        XCTAssertEqual(router.open(editor), .ignored, "one sheet at a time")
        XCTAssertEqual(router.replaceSheet(with: editor), .opened)
        XCTAssertEqual(router.sheet, .route(ShellDestination(editor)))
    }

    func testNotOnIosRouteOpensNothing() {
        let router = readyRouter()
        let routes: [any AppRoute] = [
            AppRoutes.DebugTools.shared, AppRoutes.IcsExport.shared, AppRoutes.CancelBookingConfirm(lessonId: 42),
        ]

        for route in routes {
            XCTAssertEqual(router.open(route), .notOnIOS, "\(route)")
        }
        let export = AppRoutes.IcsExport.shared
        XCTAssertEqual(router.open(export) { (_: Int) in XCTFail("no screen, no callback") }, .notOnIOS)
        router.deliver(1, from: export)
        XCTAssertEqual(router.path(of: .today), [])
        XCTAssertNil(router.sheet)
    }

    /// A route sheet key: one sheet above the shell, whose answer reaches its opener once, and which a
    /// screen it opens replaces.
    func testRouteSheetOpensAboveTheShellAndAnswersItsOpener() {
        let router = readyRouter()
        router.selectedTab = .schedule
        let picker = AppRoutes.FriendSelector(selectedIsu: 100_001)
        var answers: [Int32?] = []

        XCTAssertEqual(router.open(picker) { (pick: FriendPick) in answers.append(pick.user?.isu) }, .opened)

        XCTAssertEqual(router.sheet, .route(ShellDestination(picker)))
        XCTAssertEqual(router.path(of: .schedule), [], "a sheet is not pushed")
        XCTAssertEqual(router.open(AppRoutes.FriendSelector(selectedIsu: 0)), .ignored, "one sheet at a time")
        router.deliver(FriendPick(user: nil), from: picker)
        router.deliver(FriendPick(user: nil), from: picker)
        XCTAssertEqual(answers, [nil])

        XCTAssertEqual(router.open(AppRoutes.UserProfile(isu: 100_001)), .opened)
        XCTAssertNil(router.sheet, "a profile opens in the sheet's place")
        XCTAssertEqual(router.path(of: .schedule), [ShellDestination(AppRoutes.UserProfile(isu: 100_001))])
    }

    func testGateRoutesNeverOpen() {
        let router = readyRouter()

        XCTAssertEqual(router.open(AppRoutes.Auth.shared), .ignored)
        XCTAssertEqual(router.open(AppRoutes.Onboarding.shared), .ignored)
    }

    func testShellGateDecidesBeforeTheMap() {
        let router = AppRouter()
        router.shellMounted(true)
        XCTAssertEqual(router.open(AppRoutes.QrPass.shared), .ignored, "nothing opens before the session is ready")

        router.sessionChanged(ShellSessionState.demo.sessionState, onboarding: .passed)
        XCTAssertEqual(router.open(AppRoutes.ItmoWeb(url: "https://my.itmo.ru/")), .refusedInDemo)
        XCTAssertEqual(router.open(AppRoutes.ItmoServices.shared), .opened, "the demo lists the sites, opens none")
        XCTAssertEqual(router.open(AppRoutes.Pairing(link: nil, appLink: false)), .refusedInDemo)
        XCTAssertEqual(router.open(AppRoutes.Devices.shared), .refusedInDemo)
        XCTAssertEqual(router.open(AppRoutes.Connection(id: "0190f1a2-3b4c-7d5e-8f60-718293a4b5c6")), .refusedInDemo)

        router.sessionChanged(signedIn, onboarding: .passed)
        XCTAssertEqual(router.open(AppRoutes.ItmoWeb(url: "https://my.itmo.ru/")), .opened)
        XCTAssertEqual(router.open(AppRoutes.IcsExport.shared), .notOnIOS)
    }

    func testResultReturnsToItsOpenerOnce() {
        let router = readyRouter()
        let profile = AppRoutes.UserProfile(isu: 100_001)
        var answers: [Int] = []

        XCTAssertEqual(router.open(profile) { (isu: Int) in answers.append(isu) }, .opened)
        router.deliver("not an ISU", from: profile)
        router.open(profile) { (isu: Int) in answers.append(isu * 10) }
        router.deliver(7, from: profile)
        router.deliver(8, from: profile)

        XCTAssertEqual(answers, [70], "a newer open replaces the callback; an answer runs it once")
    }

    func testLeavingSessionDropsResultCallbacks() {
        let router = readyRouter()
        let profile = AppRoutes.UserProfile(isu: 100_001)
        var answered = false
        router.open(profile) { (_: Int) in answered = true }

        router.sessionChanged(ShellSessionState.loading.sessionState, onboarding: .passed)
        router.deliver(1, from: profile)

        XCTAssertFalse(answered)
    }

    // MARK: Route map

    func testEveryRegisteredRouteHasAFeature() {
        XCTAssertEqual(IosRoutes.shared.unmappedRoutes(), [])
    }

    func testEveryRouteKindHasItsTarget() {
        let names = IosRoutes.shared.registeredRouteNames()
        let sampled = Set(Self.expectedTargets.map { String(describing: type(of: $0.route as AnyObject)) })
        XCTAssertEqual(sampled.count, names.count, "one sample per registered key: \(names)")
        for (route, expected) in Self.expectedTargets {
            XCTAssertEqual(TargetKind(Routes.target(for: route)), expected, "\(route)")
        }
        for tab in ShellTab.allCases {
            let expected: TargetKind = tab.isAvailable ? .tab(tab) : .notOnIOS
            XCTAssertEqual(TargetKind(Routes.target(for: AppRoutes.TabRoot(tab: tab.appTab))), expected, "\(tab)")
        }
    }

    // MARK: URLs and tabs

    func testUrlsParse() throws {
        let cases: [(String, EntryRoute?)] = [
            ("itmowidgets://route/qr_pass", qrPassEntry),
            ("itmowidgets://route/today", todayEntry),
            ("itmowidgets://route/home", EntryRoute(tab: .home)),
            ("itmowidgets://route/schedule", EntryRoute(tab: .schedule)),
            ("itmowidgets://route/sport", EntryRoute(tab: .sport)),
            ("itmowidgets://route/me", EntryRoute(tab: .me)),
            ("ITMOWIDGETS://ROUTE/qr_pass", qrPassEntry),
            ("itmowidgets://route/recordbook", EntryRoute(tab: .recordbook)),
            ("itmowidgets://route/", linkUnavailableEntry),
            ("itmowidgets://route/qr_pass/extra", linkUnavailableEntry),
            ("itmowidgets://other/qr_pass", nil),
            ("https://route/qr_pass", nil),
            ("itmowidgets://route/lesson", EntryRoute(tab: .schedule)),
            ("itmowidgets://route/lesson?args=broken", EntryRoute(tab: .schedule)),
            ("itmowidgets://route/room", EntryRoute(tab: .schedule)),
            ("itmowidgets://route/room?args=broken", EntryRoute(tab: .schedule)),
            ("itmowidgets://route/sport?lesson=42", sportEntry(42, predicted: false)),
            ("itmowidgets://route/sport?lesson=42&predicted=1", sportEntry(42, predicted: true)),
            ("itmowidgets://route/sport?lesson=x", EntryRoute(tab: .sport)),
        ]
        for (string, expected) in cases {
            XCTAssertEqual(RouteURL.entryRoute(url: try XCTUnwrap(URL(string: string))), expected, string)
        }
    }

    /// Universal Links reach `onOpenURL` as the `https` URL itself: both hosts, the shared `AppLinks` rules.
    func testUniversalLinksParse() throws {
        let profile = EntryRoute(
            tab: .me, overlay: AppRoutes.UserProfile(isu: 100_002), request: nil, activity: nil, alert: nil,
            shortcutId: nil
        )
        // A device's pairing link: key and secret in the fragment, which a Universal Link keeps.
        let pairLink = "https://widgets.alllexey.dev/pair#1.K7MW3QXP.\(String(repeating: "A", count: 43))."
            + String(repeating: "A", count: 22)
        let cases: [(String, EntryRoute?)] = [
            ("https://widgets.alllexey.dev/u/100002", profile),
            ("https://dev.widgets.alllexey.dev/u/100002/", profile),
            ("HTTPS://WIDGETS.ALLLEXEY.DEV/u/100002?from=share#top", profile),
            ("https://widgets.alllexey.dev/sport/42", sportEntry(42, predicted: false)),
            ("https://dev.widgets.alllexey.dev/sport/p/42", sportEntry(42, predicted: true)),
            ("https://widgets.alllexey.dev/u/0", linkUnavailableEntry),
            ("https://widgets.alllexey.dev/u/abc", linkUnavailableEntry),
            ("https://widgets.alllexey.dev/sport/42/extra", linkUnavailableEntry),
            ("https://widgets.alllexey.dev/pair", linkUnavailableEntry),
            (pairLink, EntryRoute(
                tab: .me, overlay: AppRoutes.Pairing(link: pairLink, appLink: true), request: nil, activity: nil, alert: nil,
                shortcutId: nil
            )),
            ("https://widgets.alllexey.dev/", nil),
            ("https://widgets.alllexey.dev/app/u/100002", nil),
            ("https://example.com/u/100002", nil),
            ("http://widgets.alllexey.dev/u/100002", nil),
        ]
        for (string, expected) in cases {
            XCTAssertEqual(RouteURL.entryRoute(url: try XCTUnwrap(URL(string: string))), expected, string)
        }
    }

    func testAUniversalLinkOpensTheProfileOnTheMeTab() throws {
        let router = readyRouter()

        XCTAssertTrue(router.open(url: try XCTUnwrap(URL(string: "https://widgets.alllexey.dev/u/100002"))))

        XCTAssertEqual(router.selectedTab, .profile)
        XCTAssertEqual(router.path(of: .profile), [ShellDestination(AppRoutes.UserProfile(isu: 100_002))])
        XCTAssertFalse(router.open(url: try XCTUnwrap(URL(string: "https://widgets.alllexey.dev/privacy.html"))))
    }

    /// A widget's lesson row carries the lesson's `LessonDetailsArgs` JSON: the sheet opens over the schedule.
    func testAWidgetsLessonUrlOpensItsSheet() throws {
        let args = LessonDetailsArgs(
            pairId: 3, date: "2026-09-07", subjectName: "Физика", typeId: 3, format: "", start: "10:00", end: "11:30",
            teacherFio: nil, teacherIsu: nil, room: "2202", building: nil, buildingId: nil, mainBuildingId: nil, note: nil,
            zoomUrl: nil, zoomPassword: nil, zoomInfo: nil, flowName: nil, subjectId: nil
        )
        let json = EntryRouteParser.shared.lessonJson(args: args)
        let url = try XCTUnwrap(URL(string: "itmowidgets://route/lesson?args=\(WidgetRoute.base64URL(Data(json.utf8)))"))

        let route = try XCTUnwrap(RouteURL.entryRoute(url: url))

        XCTAssertEqual(route.tab, AppTab.schedule)
        XCTAssertEqual((route.overlay as? AppRoutes.LessonDetails)?.args, args)
    }

    /// A widget's room booking carries its place as `LessonDetailsArgs` JSON: the map opens on the room over the schedule.
    func testAWidgetsRoomBookingUrlOpensTheMapOnItsRoom() throws {
        let place = LessonDetailsArgs(
            pairId: -900_001, date: "2026-12-16", subjectName: "Переговорная", typeId: -2, format: "", start: "12:00",
            end: "14:00", teacherFio: nil, teacherIsu: nil, room: "1410", building: "Кронверкский пр., 49", buildingId: nil,
            mainBuildingId: nil, note: nil, zoomUrl: nil, zoomPassword: nil, zoomInfo: nil, flowName: nil, subjectId: nil
        )
        let json = EntryRouteParser.shared.lessonJson(args: place)
        let url = try XCTUnwrap(URL(string: "itmowidgets://route/room?args=\(WidgetRoute.base64URL(Data(json.utf8)))"))

        let route = try XCTUnwrap(RouteURL.entryRoute(url: url))

        XCTAssertEqual(route.tab, AppTab.schedule)
        XCTAssertEqual((route.overlay as? AppRoutes.CampusMap)?.args, CampusMapArgs(lesson: place, route: false))
    }

    private func sportEntry(_ lesson: Int64, predicted: Bool) -> EntryRoute? {
        IosRoutes.shared.sportRoute(lessonId: lesson, predicted: predicted)
    }

    func testRouteUrlsRoundTrip() throws {
        for id in RouteURL.ids {
            let url = try XCTUnwrap(RouteURL.url(id: id), id)
            let route = try XCTUnwrap(RouteURL.entryRoute(url: url), id)
            XCTAssertEqual(route, RouteURL.entryRoute(id: id), id)
            XCTAssertNotEqual(route, linkUnavailableEntry, id)
        }
    }

    func testTabsFollowTheBarOrder() {
        XCTAssertEqual(ShellTab.allCases, [.recordbook, .schedule, .today, .sport, .profile])
        XCTAssertEqual(ShellTab.visible, ShellTab.allCases, "every tab has its screen")
        XCTAssertEqual(ShellTab.launch, .today)
        XCTAssertEqual(ShellTab.allCases.map(\.appTab), [.recordbook, .schedule, .home, .sport, .me])
        XCTAssertEqual(ShellTab.allCases.map { ShellTab($0.appTab) }, ShellTab.allCases)
    }

    // MARK: Fixtures

    private let signedIn = ShellSessionState.signedIn.sessionState
    private let qrPass = ShellDestination(AppRoutes.QrPass.shared)

    private func lessonRoute(pairId: Int64, date: String = "2026-10-06", room: String = "2202") -> AppRoutes.LessonDetails {
        AppRoutes.LessonDetails(args: LessonDetailsArgs(
            pairId: pairId, date: date, subjectName: "Subject", typeId: 1, format: "", start: "10:00", end: "11:30",
            teacherFio: nil, teacherIsu: nil, room: room, building: nil, buildingId: nil, mainBuildingId: nil, note: nil,
            zoomUrl: nil, zoomPassword: nil, zoomInfo: nil, flowName: nil, subjectId: nil
        ))
    }

    private let qrPassEntry = EntryRoute(
        tab: .home, overlay: AppRoutes.QrPass.shared, request: nil, activity: nil, alert: nil, shortcutId: "qr_pass"
    )

    private let todayEntry = EntryRoute(
        tab: .schedule, overlay: nil, request: TabRequestScheduleToday.shared, activity: nil, alert: nil,
        shortcutId: "today"
    )

    private let linkUnavailableEntry = EntryRoute(tab: .home, alert: AppRoutes.LinkUnavailable.shared)

    private func readyRouter() -> AppRouter {
        let router = AppRouter()
        router.sessionChanged(signedIn, onboarding: .passed)
        router.shellMounted(true)
        return router
    }

    private func take(
        _ queue: RouteQueue, ready: Bool, select: @escaping (AppTab) -> Bool = { _ in true }
    ) -> EntryRoute? {
        queue.take(ready: ready) { KotlinBoolean(bool: select($0)) }
    }

    /// `RouteTarget` without its view factories.
    private enum TargetKind: Equatable {
        case tab(ShellTab), gate, swiftUI, fullScreen, cover, sheet(ShellSheet), swiftUISheet, notOnIOS

        init(_ target: RouteTarget) {
            switch target {
            case let .tab(tab): self = .tab(tab)
            case .gate: self = .gate
            case .swiftUI: self = .swiftUI
            case .fullScreen: self = .fullScreen
            case .cover: self = .cover
            case let .sheet(sheet): self = .sheet(sheet)
            case .swiftUISheet: self = .swiftUISheet
            case .notOnIOS: self = .notOnIOS
            }
        }
    }

    /// One synthetic key of every registered class, in the order of `AppRoutes.registration`, and how iOS shows it
    /// today. A feature that maps its keys changes its rows here.
    private static var expectedTargets: [(route: any AppRoute, target: TargetKind)] {
        let links = SubjectLinksArgs(subjectId: 5, subjectName: "Subject", periodKey: "2026/2027:1")
        let teacher = TeacherReviewArgs(teacherIsu: 100_002, teacherName: "Teacher")
        let subject = RecordbookSubjectArgs(
            entryId: 11, programId: 1, semester: 3, studyYear: "2026/2027", barsPlan: nil, barsType: nil,
            barsIdentifier: nil, disciplineId: nil, controlType: nil
        )
        let lesson = LessonDetailsArgs(
            pairId: 9, date: "2026-10-06", subjectName: "Subject", typeId: 1, format: "Format", start: "10:00",
            end: "11:30", teacherFio: nil, teacherIsu: nil, room: nil, building: nil, buildingId: nil,
            mainBuildingId: nil, note: nil, zoomUrl: nil, zoomPassword: nil, zoomInfo: nil, flowName: nil,
            subjectId: nil
        )
        let pendingSport = PendingSportDetailsArgs(
            lessonId: 42, sectionName: "Section", autoSign: true, isPrediction: false,
            start: "2026-10-06T10:00+03:00", end: "2026-10-06T11:30+03:00", teacherFio: "Teacher", roomName: "Room",
            teacherIsu: nil
        )
        let scores = SheetScoresArgs(
            subjectId: 5, subjectName: "Subject", periodKey: "2026/2027:1", url: "https://example.com/s", step: .total,
            linkId: nil
        )
        return [
            (AppRoutes.Auth.shared, .gate),
            (AppRoutes.Onboarding.shared, .gate),
            (AppRoutes.TabRoot(tab: .sport), .tab(.sport)),
            (AppRoutes.Settings(page: "ROOT"), .swiftUI),
            (AppRoutes.Diagnostics.shared, .swiftUI),
            (AppRoutes.DebugTools.shared, .notOnIOS),
            (AppRoutes.RecordbookSubject(args: subject, materials: false), .swiftUI),
            (AppRoutes.Friends.shared, .swiftUI),
            (AppRoutes.UserFriends(isu: 100_001, name: ""), .swiftUI),
            (AppRoutes.UserProfile(isu: 100_001), .swiftUI),
            (AppRoutes.UserSchedule(isu: 100_001, name: ""), .swiftUI),
            (AppRoutes.TeacherSchedule(isu: 100_001, name: ""), .swiftUI),
            (AppRoutes.UserSport(isu: 100_001, name: "", givenName: nil), .swiftUI),
            (AppRoutes.SportPoints.shared, .swiftUI),
            (AppRoutes.Bell.shared, .swiftUISheet),
            (AppRoutes.QrPass.shared, .swiftUISheet),
            (AppRoutes.ItmoWeb(url: "https://my.itmo.ru/"), .swiftUI),
            (AppRoutes.ItmoServices.shared, .swiftUI),
            (AppRoutes.FriendSelector(selectedIsu: 0), .swiftUISheet),
            (AppRoutes.ScheduleMonth(date: "2026-10-06", userIsu: -1), .swiftUISheet),
            (AppRoutes.SheetScores(args: scores), .swiftUISheet),
            (AppRoutes.Pairing(link: nil, appLink: false), .swiftUISheet),
            (AppRoutes.Devices.shared, .swiftUI),
            (AppRoutes.Connection(id: "0190f1a2-3b4c-7d5e-8f60-718293a4b5c6"), .swiftUI),
            (AppRoutes.AccountDeletion.shared, .swiftUI),
            (AppRoutes.ReviewEditor(args: teacher), .swiftUISheet),
            (AppRoutes.SubjectLinks(args: links), .swiftUISheet),
            (AppRoutes.LinkEditor(args: links, linkId: nil), .swiftUISheet),
            (AppRoutes.IcsExport.shared, .notOnIOS),
            (AppRoutes.LinkActions(args: links, linkId: "link-1"), .swiftUISheet),
            (AppRoutes.LessonDetails(args: lesson), .swiftUISheet),
            (AppRoutes.PendingSportDetails(args: pendingSport), .swiftUISheet),
            (AppRoutes.CampusMap(args: CampusMapArgs(lesson: lesson, route: true)), .fullScreen),
            (
                AppRoutes.RoomBookingForm(
                    args: RoomBookingFormArgs(isuRoomId: 262, title: "1419", building: "Building", level: 3, date: "2026-12-16", seat: nil)
                ),
                .swiftUISheet
            ),
            (AppRoutes.Dormitory.shared, .swiftUI),
            (AppRoutes.Tuition.shared, .swiftUI),
            (AppRoutes.Scholarship.shared, .swiftUI),
            (AppRoutes.RoomBookings.shared, .swiftUI),
            (AppRoutes.Requests.shared, .swiftUI),
            (AppRoutes.RequestDetails(requestId: 1004), .swiftUISheet),
            (AppRoutes.RequestCatalog.shared, .swiftUI),
            (AppRoutes.RequestForm(templateId: 2706), .swiftUI),
            (AppRoutes.Isu.shared, .swiftUI),
            (AppRoutes.IsuMessages.shared, .swiftUI),
            (AppRoutes.ReportReview(args: teacher, reviewId: "review-1"), .swiftUISheet),
            // The link report is a form sheet over the actions sheet that asks for it.
            (AppRoutes.ReportLink(args: links, linkId: "link-1"), .notOnIOS),
            (AppRoutes.LinkUnavailable.shared, .sheet(.linkUnavailable)),
            (AppRoutes.CancelBookingConfirm(lessonId: 42), .notOnIOS),
            (AppRoutes.Wifi.shared, .swiftUISheet),
            (AppRoutes.SeAccount.shared, .swiftUISheet),
            (AppRoutes.MyContacts.shared, .swiftUI),
            (AppRoutes.MyContactEditor(id: nil), .swiftUISheet),
            (AppRoutes.MyContactEditor(id: "1001"), .swiftUISheet),
            (RecapRoutes.Recap.shared, .cover),
        ]
    }
}
