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
        assertToday(at("12:22"), named: "now")
    }

    func testMorning() {
        assertToday(at("08:05"), named: "morning")
    }

    /// The room is MyITMO's "дистант" placeholder: no place line. At AX1 "join" goes under "online".
    func testOnline() {
        assertToday(at("15:30"), named: "online")
    }

    /// The big room never clips: at AX1 the address goes under it.
    func testLongRoom() {
        assertToday(samples.LongRoom, named: "long-room")
    }

    /// Tomorrow in the evening, with the BARS sign-in under it; scrolled to the end, where it sits.
    func testEveningWithAThingToDo() {
        assertToday(at("19:40", todos: [samples.BarsTodo]), named: "evening", scrolled: true)
    }

    /// The whole feed under a lesson that runs: the end of it, with the thing to do, the birthdays and tomorrow.
    func testFeed() {
        assertToday(samples.Feed, named: "feed", scrolled: true, appearances: [.light, .dark])
    }

    /// A day without lessons keeps the thing to do and the birthdays under the quiet card.
    func testFreeFeed() {
        assertToday(samples.FreeFeed, named: "free-feed", appearances: [.light, .dark])
    }

    func testStale() {
        let state = at("10:30", refresh: TodayRefreshFailed(error: AppErrorNetwork.shared))
        assertToday(state, named: "stale", appearances: [.light, .dark])
    }

    func testEmpty() {
        assertToday(samples.Empty, named: "empty", appearances: [.light, .dark])
    }

    func testFailed() {
        assertToday(samples.Failed, named: "failed", appearances: [.light, .dark])
    }

    private func at(_ time: String, todos: [TodayTodo] = [], refresh: TodayRefresh = TodayRefreshDone.shared) -> TodayUiState {
        samples.at(time: time, todos: todos, refresh: refresh, friends: [])
    }

    private func assertToday(
        _ state: TodayUiState,
        named name: String,
        scrolled: Bool = false,
        appearances: [SnapshotAppearance] = SnapshotAppearance.all,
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
