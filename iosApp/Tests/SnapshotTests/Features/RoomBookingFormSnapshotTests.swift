import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The booking form's sheet in the states of the shared `RoomBookingFormSamples`, as the Compose previews: the form,
/// its errors after `map_book_next`, a group that needs approval, the confirmation and its sending, a booking agreed,
/// sent for approval, refused by MyITMO and one whose answer was lost, and a room booked on my.itmo.ru only.
@MainActor
final class RoomBookingFormSnapshotTests: XCTestCase {
    private let samples = RoomBookingFormSamples.shared
    /// Tall enough for every field of the form and its errors.
    private let longHeight: CGFloat = 1500

    func testEdit() { assertForm(samples.Edit, named: "edit", appearances: SnapshotAppearance.all, height: longHeight) }

    func testErrors() { assertForm(samples.Errors, named: "errors", height: longHeight) }

    func testApproval() { assertForm(samples.Approval, named: "approval", height: longHeight) }

    func testConfirm() { assertForm(samples.Confirm, named: "confirm", appearances: SnapshotAppearance.all) }

    func testSending() { assertForm(samples.Sending, named: "sending", appearances: [.light]) }

    func testBooked() { assertForm(samples.Booked, named: "booked") }

    func testSent() { assertForm(samples.Sent, named: "sent") }

    func testRefused() { assertForm(samples.Refused, named: "refused") }

    func testUnconfirmed() { assertForm(samples.Unconfirmed, named: "unconfirmed", appearances: SnapshotAppearance.all) }

    func testOnSite() { assertForm(samples.OnSite, named: "on-site", appearances: [.light]) }

    private func assertForm(
        _ state: RoomBookingFormUiState,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        height: CGFloat = SnapshotMatrix.screenHeight,
        testName: String = #function
    ) {
        let edit = state.content as? RoomBookingFormContentEdit
        let sheet = NavigationStack {
            RoomBookingFormContentView(
                state: state,
                name: .constant(edit?.name ?? ""),
                participants: .constant(edit?.participants ?? ""),
                phone: .constant(edit?.phone ?? "")
            )
            .roomBookingFormChrome(state: state)
        }
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) { sheet }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, height: height, settle: 2, testName: testName)
    }
}
