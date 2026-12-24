import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The recap's card on Today, standing still and half gathered, and the states over its page, which are dark in both
/// appearances. Drawn without the ViewModels and without a web view, 375 pt wide.
@MainActor
final class RecapSnapshotTests: XCTestCase {
    func testCard() {
        assertCard(seconds: Double(RecapParticles.companion.SECONDS), named: "still", appearances: .themedLargeText)
    }

    func testCardGathering() {
        assertCard(seconds: 0.9, named: "gathering")
    }

    func testLoading() {
        assertScreen(.loading, named: "loading")
    }

    func testSlow() {
        assertScreen(.slow, named: "slow")
    }

    func testOffline() {
        assertScreen(.offline, named: "offline")
    }

    func testFailed() {
        assertScreen(.failed, named: "failed")
    }

    private func assertCard(
        seconds: Double, named name: String, appearances: [SnapshotAppearance] = .standard, testName: String = #function
    ) {
        let card = RecapCard(seconds: seconds).padding(ItmoSpacing.screenMargin)
        assertAppearances(of: card, named: name, appearances: appearances, testName: testName)
    }

    private func assertScreen(_ phase: RecapPhase, named name: String, testName: String = #function) {
        let screen = RecapContent(state: RecapUiState(phase: phase, load: nil)) { EmptyView() }
        assertScreenAppearances(of: screen, named: name, appearances: [.dark], settle: 1, testName: testName)
    }
}
