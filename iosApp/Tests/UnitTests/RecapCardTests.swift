import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The live animation of the recap's card: the snapshots draw only frozen moments of it (`RecapSnapshotTests`).
@MainActor
final class RecapCardTests: XCTestCase {
    func testTheDigitsMoveBeforeTheyStandStill() async throws {
        try XCTSkipIf(UIAccessibility.isReduceMotionEnabled, "The digits stand still with Reduce Motion on")
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let previousKeyWindow = scene.windows.first { $0.isKeyWindow }
        var played = false
        let window = UIWindow(windowScene: scene)
        window.frame = CGRect(x: 0, y: 0, width: 343, height: 200)
        window.rootViewController = UIHostingController(rootView: RecapCard(onPlayed: { played = true }))
        window.windowLevel = .alert + 1
        window.makeKeyAndVisible()
        defer {
            window.isHidden = true
            window.rootViewController = nil
            window.windowScene = nil
            previousKeyWindow?.makeKey()
        }

        var pictures = Set<Data>()
        let deadline = Date.now.addingTimeInterval(20)
        while !played, Date.now < deadline {
            try await Task.sleep(for: .milliseconds(150))
            let picture = try draw(window)
            if !played { pictures.insert(picture) }
        }

        XCTAssertTrue(played, "The animation did not end")
        // The empty card before the first light is one picture.
        XCTAssertGreaterThan(pictures.count, 2, "The card stood still until the end of its animation")
    }

    private func draw(_ window: UIWindow) throws -> Data {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.preferredRange = .standard
        let image = UIGraphicsImageRenderer(size: window.bounds.size, format: format).image { _ in
            window.drawHierarchy(in: window.bounds, afterScreenUpdates: false)
        }
        return try XCTUnwrap(image.pngData())
    }
}
