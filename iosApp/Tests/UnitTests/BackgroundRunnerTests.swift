@testable import ITMOWidgets
import Shared
import UIKit
import XCTest

/// The app refresh task on the app's graph, the mark check included. The system's scheduler cannot be forced
/// from a test, so these run the entry point the task runs and the Debug trigger's fixture posts; the runner's rules
/// (order, deadline, period, retries) are `BackgroundRunnerTest` in `shared/ios`, the mark step's `MarksRefreshTest`.
final class BackgroundRunnerTests: XCTestCase {

    func testTheTaskIsPermittedAndBackgroundFetchIsOn() throws {
        let info = try XCTUnwrap(Bundle.main.infoDictionary)
        XCTAssertEqual(info["BGTaskSchedulerPermittedIdentifiers"] as? [String], [BackgroundRefresh.taskIdentifier])
        XCTAssertEqual(info["UIBackgroundModes"] as? [String], ["fetch", "remote-notification"])
    }

    func testSilentAPNsUsesReceiptOnlyIfNoSendTimeIsPresent() throws {
        let time = Date(timeIntervalSince1970: 1_800_000_000)
        var info: [AnyHashable: Any] = [
            "aps": ["content-available": 1], "recipient_isu": "100001",
            "data": #"{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":["qr"]}}"#
        ]
        let untimed = try XCTUnwrap(BackgroundCheckPush(info, at: time))
        XCTAssertEqual(untimed.owner, 100_001)
        XCTAssertEqual(untimed.sent, untimed.received)
        info["google.sent_time"] = "1799999999000"
        XCTAssertEqual(BackgroundCheckPush(info, at: time)?.sent, untimed.received - 1000)
        for invalid in ["", "not-a-number", "-1", "0", "1800000000001"] {
            info["google.sent_time"] = invalid
            XCTAssertNil(BackgroundCheckPush(info, at: time))
        }
        info["google.sent_time"] = nil
        info["aps"] = ["content-available": 1, "alert": "alert"] as [String: Any]
        XCTAssertNil(BackgroundCheckPush(info, at: time))
        info["aps"] = ["content-available": true]
        XCTAssertNil(BackgroundCheckPush(info, at: time))
        info["aps"] = ["content-available": 1]
        info["recipient_isu"] = "0"
        XCTAssertNil(BackgroundCheckPush(info, at: time))
    }

    @MainActor
    func testTheSilentCallbackFinishesOnceEvenIfCancelledWorkReturnsLate() async {
        let finished = expectation(description: "completion")
        let cancelled = expectation(description: "fetch cancelled")
        var results: [UIBackgroundFetchResult] = []
        BackgroundCheckFetch.start(timeout: .milliseconds(10), completion: {
            results.append($0)
            finished.fulfill()
        }) {
            do { try await Task.sleep(for: .seconds(30)) } catch { cancelled.fulfill() }
            return .newData
        }
        await fulfillment(of: [finished, cancelled], timeout: 2)
        XCTAssertEqual(results, [.failed])
    }

    @MainActor
    func testTheSilentCallbackIgnoresAlertsAndAnUnknownKind() async {
        let delegate = ITMOWidgetsAppDelegate()
        let finished = expectation(description: "completions")
        finished.expectedFulfillmentCount = 2
        for aps in [["content-available": 1], ["mutable-content": 1]] {
            let info: [AnyHashable: Any] = [
                "aps": aps, "recipient_isu": "100001",
                "data": #"{"type":"CHECK_REQUEST_PAYLOAD","payload":{"kinds":["unknown"]}}"#
            ]
            delegate.application(.shared, didReceiveRemoteNotification: info) { result in
                XCTAssertEqual(result, .noData)
                finished.fulfill()
            }
        }
        await fulfillment(of: [finished], timeout: 2)
    }

    func testTheEntryPointRunsTheWidgetsThenScheduleChangesThenMarksThenDormitoryPaymentsThenTheCalendarSync() async throws {
        let finished = await BackgroundRefresh.run()
        let report = try XCTUnwrap(finished)

        XCTAssertEqual(
            report.steps.map(\.key),
            [
                "widget-snapshots", "sport-widget", "qr-pass", "schedule-changes", "marks", "dormitory-payments",
                "calendar-sync"
            ]
        )
        XCTAssertEqual(report.resultOf(key: "widget-snapshots"), .done)
        // The hosted tests' session has no ITMO.ID token, so the checks skip without a request.
        XCTAssertEqual(report.resultOf(key: "schedule-changes"), .skipped)
        XCTAssertEqual(report.resultOf(key: "marks"), .skipped)
        XCTAssertEqual(report.resultOf(key: "dormitory-payments"), .skipped)
        XCTAssertEqual(report.resultOf(key: "calendar-sync"), .skipped)
    }

    func testTheDebugTriggerPostsTheFixtureChangeByCatalogKey() async throws {
        let center = RecordingNotificationCenter()

        try await postFixtureScheduleChange(center: center)

        let request = try XCTUnwrap(center.added.single)
        XCTAssertEqual(request.identifier, "schedule_changes-1")
        XCTAssertEqual(request.threadIdentifier, AppNotificationChannels.shared.SCHEDULE_CHANGES)
        XCTAssertEqual(request.title, "Расписание изменилось: 1 пара")
        XCTAssertTrue(request.body.hasPrefix("Математический анализ — отменена: "), request.body)
        XCTAssertFalse(request.silent, "a change of tomorrow makes a sound")
        XCTAssertNil(request.deliverAt)
        XCTAssertEqual(
            request.userInfo["action"] as? String,
            AppEntryIntents.shared.ACTION_OPEN_SCHEDULE_CHANGES
        )
    }

    /// "Новые оценки" with the subject names only, never the marks; three named, the rest counted.
    func testTheDebugTriggerPostsTheFixtureMarkDigestByCatalogKey() async throws {
        let center = RecordingNotificationCenter()

        try await postFixtureMarkDigest(center: center)

        let request = try XCTUnwrap(center.added.single)
        XCTAssertEqual(request.identifier, "marks-1")
        XCTAssertEqual(request.threadIdentifier, AppNotificationChannels.shared.MARKS)
        XCTAssertEqual(request.title, "Новые оценки")
        XCTAssertEqual(request.body, "Базы данных, Дискретная математика, Математический анализ и ещё\u{00A0}1")
        XCTAssertFalse(request.silent)
        XCTAssertNil(request.deliverAt)
        XCTAssertEqual(request.userInfo["action"] as? String, AppEntryIntents.shared.ACTION_OPEN_RECORDBOOK)
    }

    func testTheDebugTriggerRunsOnlyOnItsArgument() {
        XCTAssertEqual(BackgroundRefresh.runArgument, "-itmoRunRefresh")
    }
}

/// The notifications the fixture post hands to the system, kept instead of posted.
private final class RecordingNotificationCenter: NSObject, LocalNotificationCenter, @unchecked Sendable {
    private let lock = NSLock()
    private var requests: [LocalNotificationRequest] = []

    var added: [LocalNotificationRequest] {
        lock.withLock { requests }
    }

    func add(request: LocalNotificationRequest) {
        lock.withLock { requests.append(request) }
    }

    func remove(identifier: String) {}

    func removeAll() {}
}

private extension Array {
    var single: Element? { count == 1 ? first : nil }
}
