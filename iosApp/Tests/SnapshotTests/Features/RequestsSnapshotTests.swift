import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The requests screen under the native bar on the shared states of `RequestsSamples`: the list with two requests in
/// work and a long office comment (also at an accessibility text size), the stored answer offline, no request and a
/// failure. Drawn without the ViewModel, 375 pt wide.
@MainActor
final class RequestsSnapshotTests: XCTestCase {
    private let samples = RequestsSamples.shared

    func testList() {
        assertScreen(samples.list, named: "list", appearances: [.light, .dark, .lightAX1])
    }

    func testOffline() {
        assertScreen(samples.offline, named: "offline")
    }

    func testEmpty() {
        assertScreen(samples.empty, named: "empty")
    }

    func testFailed() {
        assertScreen(samples.failed, named: "failed")
    }

    private func assertScreen(
        _ state: RequestsUiState,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestsContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("requests_title"), subtitle: state.open?.resolved)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
