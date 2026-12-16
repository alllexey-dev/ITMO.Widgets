import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The notifications page at the design lab's axes, as Android's `NotificationSettingsScreen` references: allowed,
/// denied by the system with the gate, and not connected with Background App Refresh off. `NotificationSettingsContent`
/// is rendered from `NotificationSettingsSamples` under the pushed header, without the push types iOS does not list
/// (`PlatformCapabilities.pushSwitches`).
@MainActor
final class NotificationSettingsSnapshotTests: XCTestCase {
    private let samples = NotificationSettingsSamples.shared

    func testAllowed() {
        assertPushed(samples.state(state: "on", pushSwitches: false), named: "on", appearances: .largeText)
    }

    func testDeniedInTheSystem() {
        assertPushed(samples.state(state: "off", pushSwitches: false), named: "off", appearances: .largeText)
    }

    func testNotConnectedWithBackgroundRefreshOff() {
        assertPushed(samples.state(state: "offline", pushSwitches: false), named: "offline")
    }

    private func assertPushed(
        _ state: NotificationSettingsUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            NotificationSettingsContent(state: state)
                .itmoDetailHeader(title: AppStrings.string("notifications_title"), subtitle: state.subtitle?.resolved)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
