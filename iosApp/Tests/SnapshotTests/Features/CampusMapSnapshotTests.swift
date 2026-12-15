import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The campus map under the native bar on the shared `CampusMapSamples`, the GL view replaced by `MapPlaceholder`
/// (MapLibre draws nothing in a snapshot): the room, a near match, the route on a floor and the city step, picking
/// where a route goes, another building loading, search across buildings, a room missing from the plan, a building
/// without a plan and the error; a bookable room's card with today, a free and a full day, its busy time loading and
/// failed, the student's own bookings of the room with the cancel button, a room booked on my.itmo.ru only, and the
/// rooms that can be booked.
@MainActor
final class CampusMapSnapshotTests: XCTestCase {
    private let samples = CampusMapSamples.shared

    func testRoom() { assertMap(samples.Room, named: "room") }

    func testApproximate() { assertMap(samples.Approximate, named: "approximate", appearances: [.light, .dark]) }

    func testRoute() { assertMap(samples.Route, named: "route") }

    func testCity() { assertMap(samples.City, named: "city", appearances: [.light, .dark]) }

    func testPick() { assertMap(samples.Pick, named: "pick", appearances: [.light, .dark]) }

    func testSwitching() { assertMap(samples.Switching, named: "switching") }

    func testSearch() { assertMap(samples.Search, named: "search", appearances: [.light, .dark]) }

    func testMissing() { assertMap(samples.Missing, named: "missing", appearances: [.light, .dark]) }

    func testNoPlan() { assertMap(samples.NoPlan, named: "no-plan", appearances: [.light, .dark]) }

    func testBookingToday() { assertMap(samples.BookingToday, named: "booking-today") }

    func testBookingFree() { assertMap(samples.BookingFree, named: "booking-free", appearances: [.light, .dark]) }

    func testBookingFull() { assertMap(samples.BookingFull, named: "booking-full", appearances: [.light, .dark]) }

    func testBookingLoading() { assertMap(samples.BookingLoading, named: "booking-loading", appearances: [.light, .dark]) }

    func testBookingError() { assertMap(samples.BookingFailed, named: "booking-error") }

    func testBookingOwn() { assertMap(samples.BookingOwn, named: "booking-own") }

    func testBookingOnSite() { assertMap(samples.BookingOnSite, named: "booking-on-site", appearances: [.light, .dark]) }

    func testBookablePlace() { assertMap(samples.BookablePlace, named: "bookable-place", appearances: [.light, .dark]) }

    func testError() { assertMap(samples.Failed, named: "error", appearances: [.light, .dark]) }

    private func assertMap(
        _ state: CampusMapUiState,
        named name: String,
        appearances: [SnapshotAppearance] = SnapshotAppearance.all,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            CampusMapContent(state: state) { _ in MapPlaceholder() }
                .campusMapChrome()
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
