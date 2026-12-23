import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The campus map under the native bar on the shared `CampusMapSamples`, the GL view replaced by `MapPlaceholder`
/// (MapLibre draws nothing in a snapshot): the room, a near match, the route on a floor and the city step, picking
/// where a route goes, another building loading, search across buildings, a room missing from the plan, a building
/// without a plan and the error; a bookable room's panel pulled up with today, a free and a full day, its busy time loading and
/// failed, the student's own bookings of the room with the cancel button, a classroom and an assembly hall, and the
/// rooms that can be booked.
@MainActor
final class CampusMapSnapshotTests: XCTestCase {
    private let samples = CampusMapSamples.shared

    func testRoom() { assertMap(samples.Room, named: "room", appearances: .largeText) }

    func testApproximate() { assertMap(samples.Approximate, named: "approximate") }

    func testRoute() { assertMap(samples.Route, named: "route") }

    func testCity() { assertMap(samples.City, named: "city") }

    func testPick() { assertMap(samples.Pick, named: "pick") }

    func testSwitching() { assertMap(samples.Switching, named: "switching") }

    func testSearch() { assertMap(samples.Search, named: "search") }

    func testMissing() { assertMap(samples.Missing, named: "missing") }

    func testNoPlan() { assertMap(samples.NoPlan, named: "no-plan") }

    func testBookingToday() { assertMap(samples.BookingToday, named: "booking-today", appearances: .largeText, isPulledUp: true) }

    func testBookingFree() { assertMap(samples.BookingFree, named: "booking-free", isPulledUp: true) }

    func testBookingFull() { assertMap(samples.BookingFull, named: "booking-full", isPulledUp: true) }

    func testBookingLoading() { assertMap(samples.BookingLoading, named: "booking-loading", isPulledUp: true) }

    func testBookingError() { assertMap(samples.BookingFailed, named: "booking-error", isPulledUp: true) }

    func testBookingOwn() { assertMap(samples.BookingOwn, named: "booking-own", isPulledUp: true) }

    func testBookingClassroom() { assertMap(samples.BookingClassroom, named: "booking-classroom", isPulledUp: true) }

    func testBookingHall() { assertMap(samples.BookingHall, named: "booking-hall", isPulledUp: true) }

    func testBookablePlace() { assertMap(samples.BookablePlace, named: "bookable-place") }

    func testError() { assertMap(samples.Failed, named: "error") }

    private func assertMap(
        _ state: CampusMapUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        isPulledUp: Bool = false,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            CampusMapContent(state: state, isPulledUp: isPulledUp) { _, _ in MapPlaceholder() }
                .campusMapChrome()
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
