@testable import ITMOWidgets
import WidgetKit
import XCTest

/// The QR widget's states from its App Group files: signed out, no pass yet, spoiler, revealed until the reveal ends,
/// a pass of any age, and the demo pass.
final class QrWidgetTimelineTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_788_250_000)
    private let session = SessionFile(isu: 123_456, demo: false, alertsAllowed: false)
    private let matrix = [[true, false], [false, true]]

    func testWithoutASessionTheWidgetIsSignedOut() {
        let entries = QrWidgetTimeline.entries(now: now, session: nil, pass: pass(expiresIn: 600), reveal: nil)
        XCTAssertEqual(entries, [QrWidgetEntry(date: now, content: .signedOut)])
    }

    func testWithoutAPassTheWidgetOpensTheApp() {
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: nil, reveal: nil),
            [QrWidgetEntry(date: now, content: .noPass)]
        )
    }

    func testAPassShowsTheSpoilerWithoutADeadline() {
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: pass(expiresIn: 600), reveal: nil),
            [QrWidgetEntry(date: now, content: .spoiler)]
        )
    }

    /// Android draws the last pass at any age; so does the widget, with no caption.
    func testAPassOlderThanAnHourIsShownLikeAFreshOne() {
        var stale = pass(expiresIn: -2 * 3600)
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: stale, reveal: nil),
            [QrWidgetEntry(date: now, content: .spoiler)]
        )
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: stale, reveal: .startingAt(now)).first,
            QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: false))
        )
        stale.appearance.spoiler = false
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: stale, reveal: nil),
            [QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: false), appearance: stale.appearance)]
        )
    }

    func testARevealShowsTheCodeUntilItEnds() {
        let reveal = QrWidgetReveal.startingAt(now.addingTimeInterval(-10))
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: pass(expiresIn: 600), reveal: reveal),
            [
                QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: false)),
                QrWidgetEntry(date: reveal.revealedUntil, content: .spoiler),
            ]
        )
    }

    func testARevealPastTheStaleHintStillEndsWithTheSpoiler() {
        let reveal = QrWidgetReveal.startingAt(now)
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: pass(expiresIn: 10), reveal: reveal),
            [
                QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: false)),
                QrWidgetEntry(date: reveal.revealedUntil, content: .spoiler),
            ]
        )
    }

    func testAnEndedRevealShowsTheSpoiler() {
        let entries = QrWidgetTimeline.entries(
            now: now, session: session, pass: pass(expiresIn: 600), reveal: .startingAt(now.addingTimeInterval(-60))
        )
        XCTAssertEqual(entries, [QrWidgetEntry(date: now, content: .spoiler)])
    }

    func testWithTheSpoilerOffTheCodeShowsAtOnce() {
        var pass = pass(expiresIn: 600)
        pass.appearance.spoiler = false
        XCTAssertEqual(
            QrWidgetTimeline.entries(now: now, session: session, pass: pass, reveal: nil),
            [QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: false), appearance: pass.appearance)]
        )
    }

    func testEveryEntryOfAPassCarriesItsWidgetOptions() {
        var pass = pass(expiresIn: 600)
        pass.appearance = QrWidgetAppearance(spoiler: true, dynamicColors: false, animation: .none)
        let entries = QrWidgetTimeline.entries(
            now: now, session: session, pass: pass, reveal: .startingAt(now.addingTimeInterval(-10))
        )
        XCTAssertEqual(entries.count, 2)
        XCTAssertTrue(entries.allSatisfy { $0.appearance == pass.appearance })
    }

    func testTheDemoPassIsMarked() {
        let demoSession = SessionFile(isu: nil, demo: true, alertsAllowed: false)
        let entries = QrWidgetTimeline.entries(
            now: now, session: demoSession, pass: pass(expiresIn: 600, demo: true), reveal: .startingAt(now)
        )
        XCTAssertEqual(entries.first, QrWidgetEntry(date: now, content: .revealed(matrix: matrix, demo: true)))
    }

    func testTheTimelineAsksAgainWithinAnHour() {
        let timeline = QrWidgetTimeline.timeline(now: now, session: session, pass: pass(expiresIn: 600), reveal: nil)
        XCTAssertEqual(timeline.policy, .after(now.addingTimeInterval(3600)))
    }

    /// A pass whose one-hour stale hint is `seconds` from now: negative for a pass older than an hour.
    private func pass(expiresIn seconds: TimeInterval, demo: Bool = false) -> QrPassSnapshot {
        QrPassSnapshot(
            generatedAt: now.addingTimeInterval(-30),
            expiresAt: now.addingTimeInterval(seconds),
            demo: demo,
            matrix: matrix,
            savedAt: now.addingTimeInterval(seconds - 3600)
        )
    }
}
