import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The scholarship screen under the native bar on the shared states of `ScholarshipSamples`: the assigned scholarship
/// with this year's payouts and one unfolded, payouts alone with past years unfolded, an assigned scholarship before
/// its first payout, the stored answer offline, nothing at all and a failure. Drawn without the ViewModel, 375 pt
/// wide.
@MainActor
final class ScholarshipSnapshotTests: XCTestCase {
    private let samples = ScholarshipSamples.shared

    func testShown() {
        assertScreen(samples.shown, named: "shown")
    }

    func testPastYears() {
        assertScreen(samples.pastYears, named: "past-years")
    }

    func testAssignedOnly() {
        assertScreen(samples.assignedOnly, named: "assigned-only")
    }

    func testOffline() {
        assertScreen(samples.offline, named: "offline")
    }

    func testNone() {
        assertScreen(samples.none, named: "none")
    }

    func testFailed() {
        assertScreen(samples.failed, named: "failed")
    }

    private func assertScreen(_ state: ScholarshipUiState, named name: String, testName: String = #function) {
        let screen = NavigationStack {
            ScholarshipContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("scholarship_title"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: name, settle: 1, testName: testName)
    }
}
