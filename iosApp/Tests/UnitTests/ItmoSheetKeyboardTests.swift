@testable import ITMOWidgets
import SwiftUI
import XCTest

/// The ITMO.ID page of pairing covers a `.content` sheet and raises the keyboard. The sheet once counted the keyboard
/// into its own height and re-laid out without end, and iOS killed the frozen app (#613). A freeze here never returns
/// to the test: it fails by the execution time allowance of `scripts/ios/test.sh`.
@MainActor
final class ItmoSheetKeyboardTests: XCTestCase {
    func testAKeyboardOverACoveredContentSheetSettles() async throws {
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let previousKeyWindow = scene.windows.first { $0.isKeyWindow }
        let window = UIWindow(windowScene: scene)
        let model = CoveredSheetModel()
        window.rootViewController = UIHostingController(rootView: CoveredSheetHost(model: model))
        window.makeKeyAndVisible()
        defer {
            window.endEditing(true)
            window.isHidden = true
            window.rootViewController = nil
            window.windowScene = nil
            previousKeyWindow?.makeKey()
        }
        await waitUntil(timeout: 10) { model.sheetAppeared }
        // The sheet reaches its content height before the page covers it.
        try await Task.sleep(for: .seconds(1))

        let keyboard = expectation(forNotification: UIResponder.keyboardDidShowNotification, object: nil)
        model.signingIn = true
        await waitUntil(timeout: 10) { model.pageAppeared }
        model.focused = true
        await fulfillment(of: [keyboard], timeout: 20)

        // The main thread still turns once the keyboard is up.
        try await Task.sleep(for: .seconds(1))
    }

    private func waitUntil(timeout: TimeInterval, _ condition: () -> Bool) async {
        let deadline = Date(timeIntervalSinceNow: timeout)
        while !condition(), Date() < deadline {
            try? await Task.sleep(for: .milliseconds(50))
        }
        XCTAssertTrue(condition(), "the condition did not hold within \(timeout) s")
    }
}

@MainActor
@Observable
private final class CoveredSheetModel {
    var sheetAppeared = false
    var pageAppeared = false
    var signingIn = false
    var focused = false
}

/// The pairing sheet in short: rows, then a spinner once the page covers it.
private struct CoveredSheetHost: View {
    @Bindable var model: CoveredSheetModel
    @State private var shown = true

    var body: some View {
        Color.clear.sheet(isPresented: $shown) {
            ItmoSheet(title: "Подключение", height: .content) {
                if model.signingIn {
                    ProgressView()
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 24)
                } else {
                    ForEach(0..<3, id: \.self) { row in
                        Text(verbatim: "Строка \(row)").frame(minHeight: 44)
                    }
                }
            }
            .onAppear { model.sheetAppeared = true }
            .fullScreenCover(isPresented: $model.signingIn) { CoveringPage(model: model) }
        }
    }
}

private struct CoveringPage: View {
    let model: CoveredSheetModel
    @FocusState private var focused: Bool
    @State private var text = ""

    var body: some View {
        NavigationStack {
            TextField(text: $text) { Text(verbatim: "E-mail") }
                .focused($focused)
                .navigationTitle(Text(verbatim: "Вход"))
                .navigationBarTitleDisplayMode(.inline)
        }
        .onAppear { model.pageAppeared = true }
        .onChange(of: model.focused) { _, value in focused = value }
    }
}
