import SnapshotTesting
import SwiftUI
import UIKit
import XCTest

/// One rendering condition of the snapshot matrix: colour scheme and Dynamic Type size.
struct SnapshotAppearance {
    let name: String
    let colorScheme: ColorScheme
    let dynamicTypeSize: DynamicTypeSize

    static let light = SnapshotAppearance(name: "light", colorScheme: .light, dynamicTypeSize: .large)
    static let dark = SnapshotAppearance(name: "dark", colorScheme: .dark, dynamicTypeSize: .large)
    static let lightAX1 = SnapshotAppearance(name: "light-ax1", colorScheme: .light, dynamicTypeSize: .accessibility1)
    static let darkAX1 = SnapshotAppearance(name: "dark-ax1", colorScheme: .dark, dynamicTypeSize: .accessibility1)

    var traits: UITraitCollection {
        UITraitCollection(mutations: { traits in
            traits.userInterfaceStyle = colorScheme == .dark ? .dark : .light
            traits.preferredContentSizeCategory = UIContentSizeCategory(dynamicTypeSize)
            traits.displayScale = SnapshotMatrix.displayScale
        })
    }
}

/// The appearance lists a test passes as `appearances:`. A snapshot records light only unless its test opts in to more
/// with one of the others (docs/testing.md, iOS snapshot appearances).
extension [SnapshotAppearance] {
    /// Light at Dynamic Type L (the system default): the default of `assertAppearances` and `assertScreenAppearances`.
    static var standard: [SnapshotAppearance] { [.light] }
    /// Light and dark: an anchor screen that shows the theme's colours, or a screen whose point is colour.
    static var themed: [SnapshotAppearance] { [.light, .dark] }
    /// Light at L and AX1: a layout that wraps, stacks or truncates at a large text size (rows, forms, long names).
    static var largeText: [SnapshotAppearance] { [.light, .lightAX1] }
    /// Both of the above: an anchor whose layout also reacts to the text size.
    static var themedLargeText: [SnapshotAppearance] { [.light, .dark, .lightAX1] }
    /// The whole matrix, AX1 in dark too: only the widgets' anchors and the harness proof (`SampleSnapshotTests`).
    static var all: [SnapshotAppearance] { [.light, .dark, .lightAX1, .darkAX1] }
}

/// The settings every snapshot shares, set once here and never per test.
enum SnapshotMatrix {
    /// The narrowest iPhone iOS 26 runs on (iPhone SE, 375 pt), so a layout that fits here fits everywhere.
    static let width: CGFloat = 375
    /// Fixed instead of the simulator's, so a reference does not depend on the device that recorded it.
    static let displayScale: CGFloat = 2
    /// Every pixel must match; a pixel matches within a CIE Delta E of 2 (98 %), which absorbs GPU rounding but
    /// not a changed colour.
    static let precision: Float = 1
    static let perceptualPrecision: Float = 0.98

    /// The view as the matrix renders it: the appearance in the SwiftUI environment and the UIKit traits, over the
    /// system background, `width` points wide and as tall as its content unless `height` is given.
    static func prepare<V: View>(_ view: V, _ appearance: SnapshotAppearance, width: CGFloat, height: CGFloat?)
        -> (view: AnyView, strategy: Snapshotting<AnyView, UIImage>) {
        let themed = view
            .environment(\.colorScheme, appearance.colorScheme)
            .environment(\.dynamicTypeSize, appearance.dynamicTypeSize)
            .environment(\.locale, Locale(identifier: "ru_RU"))
            .progressViewStyle(StillSpinnerStyle())
        let framed: AnyView
        let layout: SwiftUISnapshotLayout
        if let height {
            framed = AnyView(themed.frame(width: width, height: height).background(Color(uiColor: .systemBackground)))
            layout = .fixed(width: width, height: height)
        } else {
            framed = AnyView(
                themed
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(width: width)
                    .background(Color(uiColor: .systemBackground))
            )
            layout = .sizeThatFits
        }
        let strategy = Snapshotting<AnyView, UIImage>.image(
            precision: precision,
            perceptualPrecision: perceptualPrecision,
            layout: layout,
            traits: appearance.traits
        )
        return (framed, strategy)
    }
}

/// The system spinner starts on a frame picked by the time it appears, so two renders of one screen differ in its
/// pixels. Layer and window renders draw this still one instead: eight spokes of the tint, fading clockwise from the
/// leading one. A determinate progress view stays the system's linear bar. A sheet's content does not inherit the
/// style from its presenter, so a window test of a sheet sets it inside the sheet.
struct StillSpinnerStyle: ProgressViewStyle {
    @Environment(\.controlSize) private var controlSize

    func makeBody(configuration: Configuration) -> some View {
        if configuration.fractionCompleted != nil {
            ProgressView(configuration).progressViewStyle(.linear)
        } else {
            let side: CGFloat = controlSize == .large ? 37 : 20
            ZStack {
                ForEach(0..<8, id: \.self) { spoke in
                    Capsule()
                        .fill(.tint)
                        .opacity(1 - Double(spoke) * 0.1)
                        .frame(width: side * 0.09, height: side * 0.28)
                        .offset(y: -side * 0.32)
                        .rotationEffect(.degrees(Double(spoke) * 45 - 90))
                }
            }
            .frame(width: side, height: side)
        }
    }
}

extension XCTestCase {
    /// Snapshots `view` once per appearance in `appearances` (light only by default, `.standard`)
    /// into `__Snapshots__/<test file>/<test>.<name>-<appearance>.png` beside the calling test file.
    ///
    /// Recording follows `SNAPSHOT_TESTING_RECORD` (scripts/ios/test.sh sets `all` with `--record`, `never` with
    /// `--ci`); a missing reference is recorded and fails the test.
    func assertAppearances<V: View>(
        of view: V,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        width: CGFloat = SnapshotMatrix.width,
        height: CGFloat? = nil,
        fileID: StaticString = #fileID,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line,
        column: UInt = #column
    ) {
        for appearance in appearances {
            let prepared = SnapshotMatrix.prepare(view, appearance, width: width, height: height)
            assertSnapshot(
                of: prepared.view,
                as: prepared.strategy,
                named: "\(name)-\(appearance.name)",
                fileID: fileID,
                file: file,
                testName: testName,
                line: line,
                column: column
            )
        }
    }
}

extension XCTestCase {
    /// Snapshots `view` in a window of its own, once per appearance (light only by default), into the same
    /// `__Snapshots__` files as `assertAppearances`. A layer render misses system chrome and materials (the glass tab bar and buttons, the
    /// navigation bar, the system's unavailable view, sheets with their dimming); the window draws them as the screen
    /// shows them. Without a `height` the window is as tall as the content (no scroll view at the root then).
    /// UIKit animations are off while the window is up. With `waitForSheet`, `settle` starts once the
    /// presented controller is in the window, not while SwiftUI is still creating its contents.
    @MainActor
    func assertScreenAppearances<V: View>(
        of view: V,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        width: CGFloat = SnapshotMatrix.width,
        height: CGFloat? = SnapshotMatrix.screenHeight,
        settle: TimeInterval = 1,
        waitForSheet: Bool = false,
        fileID: StaticString = #fileID,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line,
        column: UInt = #column
    ) {
        for appearance in appearances {
            guard let scene = SnapshotMatrix.hostScene() else {
                XCTFail("No window scene connected to the snapshot host", file: file, line: line)
                return
            }
            let image = SnapshotMatrix.renderInWindow(
                view, appearance, scene: scene, width: width, height: height, settle: settle, waitForSheet: waitForSheet
            )
            assertSnapshot(
                of: image,
                as: .image(
                    precision: SnapshotMatrix.windowPrecision, perceptualPrecision: SnapshotMatrix.perceptualPrecision
                ),
                named: "\(name)-\(appearance.name)",
                fileID: fileID,
                file: file,
                testName: testName,
                line: line,
                column: column
            )
        }
    }
}

extension SnapshotMatrix {
    /// A whole screen of that iPhone.
    static let screenHeight: CGFloat = 667
    /// Liquid Glass samples what lies under it, and some pixels on its rim come out a shade apart between two renders
    /// of the same window (up to 0.03 % on the CI runner); 0.1 % of the pixels may differ, less than a short label.
    static let windowPrecision: Float = 0.999

    // On a cold launch XCTest can run the first test before UIKit connects the host scene.
    @MainActor
    static func hostScene() -> UIWindowScene? {
        let deadline = Date(timeIntervalSinceNow: 5)
        repeat {
            if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
                return scene
            }
            RunLoop.main.run(until: Date(timeIntervalSinceNow: 0.02))
        } while deadline.timeIntervalSinceNow > 0
        return nil
    }

    /// `view` in a window above the host app, in `appearance`, drawn with its system chrome.
    @MainActor
    static func renderInWindow<V: View>(
        _ view: V, _ appearance: SnapshotAppearance, scene: UIWindowScene, width: CGFloat, height: CGFloat?,
        settle: TimeInterval, waitForSheet: Bool
    ) -> UIImage {
        let themed = view
            .environment(\.locale, Locale(identifier: "ru_RU"))
            .environment(\.dynamicTypeSize, appearance.dynamicTypeSize)
            .progressViewStyle(StillSpinnerStyle())
            .background(Color(uiColor: .systemBackground))
        // Presentations and sheet detents apply at once: animated, a sheet ended a fraction of a point off, with the
        // glass under the dimming still lit, when the slow CI runner had not finished the transition within `settle`.
        UIView.setAnimationsEnabled(false)
        defer { UIView.setAnimationsEnabled(true) }
        let host = UIHostingController(rootView: themed)
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .alert + 1
        window.overrideUserInterfaceStyle = appearance.colorScheme == .dark ? .dark : .light
        window.traitOverrides.preferredContentSizeCategory = UIContentSizeCategory(appearance.dynamicTypeSize)
        window.frame = CGRect(x: 0, y: 0, width: width, height: height ?? screenHeight)
        window.rootViewController = host
        // A snapshot needs to be visible, not the keyboard or scene focus. Leave the host key.
        window.isHidden = false
        defer {
            // Takes the window and its presentations down before the next test, so nothing outlives the test.
            host.dismiss(animated: false)
            window.isHidden = true
            window.rootViewController = nil
            window.windowScene = nil
            RunLoop.main.run(until: Date(timeIntervalSinceNow: 0.2))
        }
        if height == nil {
            // A component, not a screen: no status bar or home indicator inset around it.
            host.safeAreaRegions = []
            let fitted = host.sizeThatFits(in: CGSize(width: width, height: .greatestFiniteMagnitude))
            window.frame.size.height = ceil(fitted.height)
        }
        if waitForSheet {
            // A cold presentation can spend the entire settle interval on its first run-loop turn.
            // Let SwiftUI attach the sheet before timing its measured detent and system controls.
            let deadline = Date(timeIntervalSinceNow: 8)
            while host.presentedViewController?.viewIfLoaded?.window == nil && Date() < deadline {
                RunLoop.main.run(until: Date(timeIntervalSinceNow: 0.02))
            }
            XCTAssertNotNil(host.presentedViewController?.viewIfLoaded?.window, "Timed out presenting the snapshot sheet")
        }
        RunLoop.main.run(until: Date(timeIntervalSinceNow: settle))
        let format = UIGraphicsImageRendererFormat()
        format.scale = displayScale
        // 8-bit sRGB like the layer renders: the simulator's wide-colour default keeps sub-pixel noise of the glass.
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(size: window.bounds.size, format: format).image { _ in
            window.drawHierarchy(in: window.bounds, afterScreenUpdates: true)
        }
    }
}
