import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The requests screen under the native bar on the shared states of `RequestsSamples`: the list with two requests in
/// work and a long office comment (also at an accessibility text size), the stored answer offline, no request and a
/// failure. Drawn without the ViewModel, 375 pt wide. A request's sheet at its tall height on the states of
/// `RequestSheetSamples`: every field type with a long comment and two files, a download in progress next to a failed
/// one, a request in work whose file opens only on my.itmo (with `requests_cancel`), the fields loading and failed; a
/// cancel My ITMO refused, a request withdrawn after a lost answer, and a lost answer the list could not tell about.
@MainActor
final class RequestsSnapshotTests: XCTestCase {
    private let samples = RequestsSamples.shared

    func testList() {
        assertScreen(samples.list, named: "list", appearances: .largeText)
    }

    func testOffline() {
        assertScreen(samples.offline, named: "offline")
    }

    func testEmpty() {
        assertScreen(samples.empty, named: "empty")
    }

    func testFailed() {
        assertScreen(samples.failed, named: "failed")
    }

    private let sheets = RequestSheetSamples.shared

    func testSheet() {
        assertSheet(sheets.shown, named: "sheet")
        assertSheetContent(sheets.shown, named: "sheet-content", appearances: .largeText)
    }

    func testSheetDownloading() {
        assertSheetContent(sheets.downloading, named: "sheet-downloading")
    }

    func testSheetInWork() {
        assertSheetContent(sheets.inWorkFailedFile, named: "sheet-in-work")
    }

    func testSheetCancelRefused() {
        assertSheetContent(sheets.cancelRefused, named: "sheet-cancel-refused")
    }

    func testSheetCancelled() {
        assertSheetContent(sheets.cancelled, named: "sheet-cancelled")
    }

    func testSheetCancelUnknown() {
        assertSheetContent(sheets.cancelUnknown, named: "sheet-cancel-unknown")
    }

    /// An attached file that opens, one my.itmo names only, and the numbered blocks of a `multiple_field`.
    func testSheetFileAndBlocks() {
        assertSheetContent(sheets.withFileAndBlocks, named: "sheet-file-and-blocks", appearances: .largeText)
    }

    func testSheetLoading() {
        assertSheetContent(sheets.loading, named: "sheet-loading")
    }

    func testSheetFailed() {
        assertSheetContent(sheets.failed, named: "sheet-failed")
    }

    /// The sheet as presented: the title, the close button and the top of the content at the tall height.
    private func assertSheet(_ state: RequestSheetUiState, named name: String, testName: String = #function) {
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) {
            ItmoSheet(title: AppStrings.string("requests_sheet_title"), height: .tall) {
                RequestSheetContentView(state: state)
            }
        }
        assertScreenAppearances(of: screen, named: name, settle: 2.5, testName: testName)
    }

    /// The whole content at the sheet's margins, as tall as it is, so the files and the fields are in the picture.
    private func assertSheetContent(
        _ state: RequestSheetUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let content = VStack(alignment: .leading, spacing: ItmoSpacing.content) {
            RequestSheetContentView(state: state)
        }
        .padding(.horizontal, ItmoKit.margin)
        .padding(.vertical, ItmoSpacing.group)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.systemGroupedBackground))
        .environment(\.itmoOnSheet, true)
        // In a window, as tall as the content: a layer render draws no system unavailable view (the error state).
        assertScreenAppearances(of: content, named: name, appearances: appearances, height: nil, testName: testName)
    }

    private func assertScreen(
        _ state: RequestsUiState,
        named name: String,
        appearances: [SnapshotAppearance] = .standard,
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestsContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("requests_title"), subtitle: state.open?.resolved)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
