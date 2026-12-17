import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// Сегодня in the shell (the root header with the bell and its badge, the glass tab bar with the pass accessory) on
/// the shared `TodayUiState` that the real presenter builds from the synthetic Monday of `TodaySamples` at the design
/// lab's moments, and its states. Drawn in a window, 375 pt wide.
@MainActor
final class TodaySnapshotTests: XCTestCase {
    private let samples = TodaySamples.shared

    func testNow() {
        assertToday(at("12:22"), named: "now", appearances: .themedLargeText)
    }

    /// The first lesson within half an hour: "in 15 min" and the way to its room as its button.
    func testMorning() {
        assertToday(at("08:05"), named: "morning", appearances: .themedLargeText)
    }

    /// Eight minutes into a lesson in a room: the way there stays for the ones who are late.
    func testLate() {
        assertToday(at("11:48"), named: "late", appearances: .themedLargeText)
    }

    /// The window before the online lesson says how long is left; the lesson has no countdown of its own.
    func testGap() {
        assertToday(at("13:40"), named: "gap", appearances: .themedLargeText)
    }

    /// The online lesson that runs: a filled "join", no "online" pill.
    func testOnline() {
        assertToday(at("15:30"), named: "online", appearances: .themedLargeText)
    }

    /// The online lesson within half an hour, at the end of a window: a tonal "join".
    func testOnlineSoon() {
        assertToday(at("15:05"), named: "online-soon", appearances: .themedLargeText)
    }

    /// A long room in the place button: one line, an ellipsis at AX1.
    func testLongRoom() {
        assertToday(samples.LongRoom, named: "long-room", appearances: .themedLargeText)
    }

    /// Today over in one line each, then tomorrow's lessons and the BARS sign-in; scrolled to the end, where it sits.
    func testEveningWithAThingToDo() {
        let state = at("19:40", todos: [samples.BarsTodo])
        assertToday(state, named: "evening", scrolled: true, appearances: .themedLargeText)
    }

    /// The sport debt in "To do" after the day, scrolled to the end.
    func testSportDebt() {
        let state = at("19:40", todos: [samples.SportDebtTodo])
        assertToday(state, named: "sport-debt", scrolled: true, appearances: .themed)
    }

    /// The whole feed under a lesson that runs: the end of it, with the thing to do and the birthdays.
    func testFeed() {
        assertToday(samples.Feed, named: "feed", scrolled: true, appearances: .themed)
    }

    /// Five birthdays this week: two rows and "3 more this week".
    func testBirthdays() {
        assertToday(samples.ManyBirthdays, named: "birthdays", scrolled: true)
    }

    /// No lessons today, tomorrow's under "No classes today".
    func testFreeToday() {
        assertToday(samples.FreeToday, named: "free-today", appearances: .themed)
    }

    /// A day without lessons keeps the thing to do and the birthdays under its words.
    func testFreeFeed() {
        assertToday(samples.FreeFeed, named: "free-feed", appearances: .themed)
    }

    func testStale() {
        let state = at("10:30", refresh: TodayRefreshFailed(error: AppErrorNetwork.shared))
        assertToday(state, named: "stale", appearances: .themed)
    }

    func testEmpty() {
        assertToday(samples.Empty, named: "empty", appearances: .themed)
    }

    /// Own room bookings among the lessons: the hero is the lesson after the agreed booking, the evening one waits for
    /// approval.
    func testBookings() {
        assertToday(samples.Bookings, named: "bookings", appearances: .themed)
    }

    func testFailed() {
        assertToday(samples.Failed, named: "failed", appearances: .themed)
    }

    private func at(_ time: String, todos: [TodayTodo] = [], refresh: TodayRefresh = TodayRefreshDone.shared) -> TodayUiState {
        samples.at(time: time, todos: todos, refresh: refresh, friends: [])
    }

    private func assertToday(
        _ state: TodayUiState,
        named name: String,
        scrolled: Bool = false,
        appearances: [SnapshotAppearance] = .standard,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let screen = ShellTabs(selection: .constant(.today), openPass: {}) { _ in
            NavigationStack {
                TodayContent(state: state)
                    .defaultScrollAnchor(scrolled ? .bottom : .top)
                    .itmoRootHeader(title: "Сегодня", subtitle: "понедельник, 7 сентября") {
                        ItmoBellButton(label: "Уведомления", badge: 3) {}
                    }
            }
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, settle: 1, file: file, testName: testName, line: line
        )
    }
}
