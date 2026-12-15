import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// `requests_new` and a native request form under the native bar on the shared states of `RequestFormSamples`: the
/// catalog (shown, empty, failed); the fields of every kind (also at an accessibility text size) and with problems
/// (a required field, a refusal without a field, options that failed, an update running); the confirmation, sending
/// and refused; the results (filed, filed after a lost answer, not in the list, nobody can tell); a template that
/// does not take requests now and one that is filed only on my.itmo. Drawn without the ViewModel, 375 pt wide.
@MainActor
final class RequestFormSnapshotTests: XCTestCase {
    private let samples = RequestFormSamples.shared

    func testCatalog() {
        assertCatalog(samples.catalog, named: "catalog", appearances: [.light, .dark, .lightAX1])
    }

    func testCatalogEmpty() {
        assertCatalog(samples.catalogEmpty, named: "catalog-empty")
    }

    func testCatalogFailed() {
        assertCatalog(samples.catalogFailed, named: "catalog-failed")
    }

    func testEditing() {
        assertForm(samples.editing, named: "editing", appearances: [.light, .dark, .lightAX1])
    }

    func testProblems() {
        assertForm(samples.editingProblems, named: "problems")
    }

    func testConfirming() {
        assertForm(samples.confirming, named: "confirming")
    }

    func testSending() {
        assertForm(samples.sending, named: "sending", appearances: [.light])
    }

    func testRefused() {
        assertForm(samples.refused, named: "refused")
    }

    func testFiled() {
        assertForm(samples.filed, named: "filed")
    }

    func testFiledAfterLostAnswer() {
        assertForm(samples.filedAfterLostAnswer, named: "filed-lost", appearances: [.light])
    }

    func testNotInList() {
        assertForm(samples.notInList, named: "not-in-list")
    }

    func testUnknown() {
        assertForm(samples.unknown, named: "unknown")
    }

    func testClosed() {
        assertForm(samples.closed, named: "closed")
    }

    func testOnWebsite() {
        assertForm(samples.onWebsite, named: "website")
    }

    private func assertCatalog(
        _ state: RequestCatalogUiState,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestCatalogContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }

    private func assertForm(
        _ state: RequestFormUiState,
        named name: String,
        appearances: [SnapshotAppearance] = [.light, .dark],
        testName: String = #function
    ) {
        let screen = NavigationStack {
            RequestFormContentView(state: state)
                .itmoDetailHeader(title: AppStrings.string("requests_new"), subtitle: nil)
        }
        assertScreenAppearances(of: screen, named: name, appearances: appearances, settle: 1, testName: testName)
    }
}
