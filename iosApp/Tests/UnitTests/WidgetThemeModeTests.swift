@testable import ITMOWidgets
import Foundation
import XCTest

final class WidgetThemeModeTests: XCTestCase {
    func testStoredModeChangesFromDarkToLightAndBackToSystem() throws {
        let container = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: container, withIntermediateDirectories: false)
        defer { try? FileManager.default.removeItem(at: container) }

        XCTAssertEqual(WidgetThemeMode.read(fromContainer: container), .system)
        XCTAssertFalse(try WidgetThemeMode.system.writeIfChanged(in: container))

        for mode in [WidgetThemeMode.dark, .light, .system] {
            XCTAssertTrue(try mode.writeIfChanged(in: container))
            XCTAssertEqual(WidgetThemeMode.read(fromContainer: container), mode)
            XCTAssertFalse(try mode.writeIfChanged(in: container))
        }
    }
}
