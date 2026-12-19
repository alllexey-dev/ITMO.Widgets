import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The connection page at the design lab's axes, as Android's `ConnectionScreen` references: connected with the
/// audiences, not connected, Backend failing the audiences, and the consent and stored data sheets.
/// `ConnectionDataContent` is rendered from `ConnectionSamples` under the pushed header, in a window.
@MainActor
final class ConnectionSnapshotTests: XCTestCase {
    private let samples = ConnectionSamples.shared

    func testConnected() {
        assertPushed(ConnectionDataContent(state: samples.state(state: "on")), named: "on", appearances: .largeText)
    }

    func testSheetSync() {
        let screen = NavigationStack {
            ConnectionDataContent(state: samples.state(state: "sheet-sync"))
                .itmoDetailHeader(title: AppStrings.string("connection_title"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: "sheet-sync", height: 1100)
    }

    func testNotConnected() {
        assertPushed(ConnectionDataContent(state: samples.state(state: "off")), named: "off", appearances: .largeText)
    }

    func testAudiencesFailed() {
        assertPushed(
            ConnectionDataContent(state: samples.state(state: "failed")),
            named: "failed"
        )
    }

    func testConsent() {
        let screen = NavigationStack {
            ConnectionDataContent(state: samples.state(state: "off"))
                .itmoDetailHeader(title: AppStrings.string("connection_title"), subtitle: nil)
        }
        .sheet(isPresented: .constant(true)) { ServicesConsentSheet(connect: {}) }
        assertScreenAppearances(of: screen, named: "consent", settle: 1.5)
    }

    func testStoredData() {
        let screen = NavigationStack {
            ConnectionDataContent(state: samples.state(state: "on"))
                .itmoDetailHeader(title: AppStrings.string("connection_title"), subtitle: nil)
        }
        .sheet(isPresented: .constant(true)) { StoredDataSheet(connected: true) {} }
        assertScreenAppearances(of: screen, named: "stored", settle: 1.5)
    }

    private func assertPushed<Content: View>(
        _ content: Content,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            content.itmoDetailHeader(title: AppStrings.string("connection_title"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
