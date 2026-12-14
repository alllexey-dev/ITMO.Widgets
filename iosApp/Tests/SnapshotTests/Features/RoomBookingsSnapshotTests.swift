import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The room bookings screen under the native bar on the shared states of `RoomBookingsSamples`: upcoming bookings
/// with the past folded, the past unfolded, a booking whose end is before its start, only past bookings, the stored
/// answer offline, no booking and a failure; the upcoming ones also at AX1. Drawn without the ViewModel, 375 pt wide;
/// the long states in a taller window.
@MainActor
final class RoomBookingsSnapshotTests: XCTestCase {
    private let samples = RoomBookingsSamples.shared
    /// Tall enough for every upcoming booking, the folding row and the unfolded past ones.
    private let longHeight: CGFloat = 1700

    func testUpcoming() {
        assertScreen(samples.upcoming, named: "upcoming", height: longHeight)
    }

    /// The largest text a booking row has to wrap at: Dynamic Type AX1.
    func testUpcomingLargeText() {
        assertScreen(samples.upcoming, named: "upcoming", appearances: [.lightAX1], height: longHeight)
    }

    func testPastUnfolded() {
        assertScreen(samples.pastUnfolded, named: "past", height: longHeight)
    }

    func testEndBeforeStart() {
        assertScreen(samples.endBeforeStart, named: "end-before-start")
    }

    func testPastOnly() {
        assertScreen(samples.pastOnly, named: "past-only")
    }

    func testOffline() {
        assertScreen(samples.offline, named: "offline")
    }

    func testNoBookings() {
        assertScreen(samples.none, named: "none")
    }

    func testFailed() {
        assertScreen(samples.failed, named: "failed")
    }

    private func assertScreen(
        _ state: RoomBookingsUiState,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RoomBookingsContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("booking_title"), subtitle: nil)
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: appearances, height: height, settle: 1, testName: testName
        )
    }
}
