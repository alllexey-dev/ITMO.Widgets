import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The spoiler's crop sheet on a synthetic landscape: the photo fitted to the square at first, and after a turn with
/// a zoom and a move. Dark in every appearance, as the system's photo editors are; drawn in a window for the toolbar.
@MainActor
final class SpoilerCropSnapshotTests: XCTestCase {
    func testCrop() {
        let view = SpoilerCropScreen(source: SpoilerFixtures.landscape(), onCancel: {}, onDone: { _ in }, onFailed: {})
        assertScreenAppearances(of: view, named: "crop", appearances: [.dark, .lightAX1])
    }

    func testCropTurnedAndZoomed() {
        let crop = SpoilerCrop(quarterTurns: 1, zoom: 1.6, offset: CGSize(width: 0.2, height: -0.3))
        let view = SpoilerCropScreen(
            source: SpoilerFixtures.landscape(), initialCrop: crop, onCancel: {}, onDone: { _ in }, onFailed: {}
        )
        assertScreenAppearances(of: view, named: "turned", appearances: [.dark])
    }
}
